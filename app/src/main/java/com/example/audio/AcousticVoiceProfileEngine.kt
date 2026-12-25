package com.example.audio

import com.example.data.model.SpeakerProfile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

data class SpeakerMatchResult(
    val speakerId: Long?,
    val speakerName: String,
    val confidence: Float
)

/**
 * Pure on-device acoustic voice feature extractor and speaker matcher.
 * Computes a 12-dimensional normalized acoustic signature (fundamental pitch estimate,
 * zero-crossing rate, RMS energy dynamics, spectral centroid proxy, and 8 Goertzel log-energy bands)
 * from 16kHz 16-bit PCM audio frames without sending any biometric voice data off-device.
 */
object AcousticVoiceProfileEngine {

    const val SAMPLE_RATE = 16_000
    private val BAND_FREQUENCIES = floatArrayOf(
        160f, 320f, 520f, 820f, 1250f, 1900f, 2800f, 4000f
    )

    fun extractFeatureVector(pcmSamples: ShortArray): List<Float> {
        if (pcmSamples.size < 512) return emptyList()

        // Normalize PCM samples to [-1.0, 1.0] and trim silent padding
        val floats = FloatArray(pcmSamples.size) { pcmSamples[it] / 32768f }
        var sumSq = 0.0
        var zeroCrossings = 0
        for (i in floats.indices) {
            val v = floats[i]
            sumSq += v * v
            if (i > 0 && ((floats[i - 1] >= 0f && v < 0f) || (floats[i - 1] < 0f && v >= 0f))) {
                zeroCrossings++
            }
        }
        val rms = sqrt(sumSq / floats.size).toFloat()
        if (rms < 0.005f) return emptyList()

        val zcr = zeroCrossings.toFloat() / floats.size

        // Estimate fundamental pitch (80Hz - 360Hz) via normalized autocorrelation on active window
        val windowSize = minOf(2048, floats.size)
        val startOffset = maxOf(0, (floats.size - windowSize) / 2)
        val minLag = SAMPLE_RATE / 360
        val maxLag = minOf(SAMPLE_RATE / 80, windowSize / 2)
        var bestLag = minLag
        var bestCorr = -1.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            for (i in 0 until (windowSize - lag)) {
                corr += floats[startOffset + i] * floats[startOffset + i + lag]
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        val estimatedPitchHz = if (bestLag > 0) SAMPLE_RATE.toFloat() / bestLag else 150f
        val normalizedPitch = ((estimatedPitchHz - 80f) / 280f).coerceIn(0f, 1f)

        // Compute 8 Goertzel log-band energies across vocal formant spectrum
        val bandEnergies = FloatArray(BAND_FREQUENCIES.size)
        var weightedFreqSum = 0f
        var energySum = 0.0001f
        BAND_FREQUENCIES.forEachIndexed { idx, freq ->
            val mag = goertzelMagnitude(floats, startOffset, windowSize, freq, SAMPLE_RATE)
            val logEnergy = ln(1f + mag * 100f)
            bandEnergies[idx] = logEnergy
            weightedFreqSum += freq * logEnergy
            energySum += logEnergy
        }
        val spectralCentroidNorm = ((weightedFreqSum / energySum) / 4000f).coerceIn(0f, 1f)

        val rawVector = mutableListOf(
            normalizedPitch * 2.2f,
            (zcr * 4f).coerceIn(0f, 2f),
            (rms * 3f).coerceIn(0f, 2f),
            spectralCentroidNorm * 2.0f
        )
        bandEnergies.forEach { rawVector.add(it) }

        return normalizeVector(rawVector)
    }

    fun mergeVectors(existing: List<Float>, existingCount: Int, incoming: List<Float>): List<Float> {
        if (existing.isEmpty() || existing.size != incoming.size || existingCount <= 0) {
            return normalizeVector(incoming)
        }
        val total = (existingCount + 1).toFloat()
        val merged = List(incoming.size) { i ->
            (existing[i] * existingCount + incoming[i]) / total
        }
        return normalizeVector(merged)
    }

    fun matchSpeaker(
        sampleVector: List<Float>,
        registeredSpeakers: List<SpeakerProfile>,
        threshold: Float = 0.72f
    ): SpeakerMatchResult {
        val trained = registeredSpeakers.filter { it.voiceVector.isNotEmpty() }
        if (sampleVector.isEmpty() || trained.isEmpty()) {
            val fallback = registeredSpeakers.firstOrNull()
            return if (fallback != null && registeredSpeakers.size == 1) {
                SpeakerMatchResult(fallback.id, fallback.name, 0.65f)
            } else {
                SpeakerMatchResult(null, "미지정 화자", 0f)
            }
        }

        var bestSpeaker: SpeakerProfile? = null
        var bestScore = -1f
        for (speaker in trained) {
            val score = cosineSimilarity(sampleVector, speaker.voiceVector)
            if (score > bestScore) {
                bestScore = score
                bestSpeaker = speaker
            }
        }

        return if (bestSpeaker != null && bestScore >= threshold) {
            SpeakerMatchResult(bestSpeaker.id, bestSpeaker.name, bestScore.coerceIn(0f, 1f))
        } else if (bestSpeaker != null && bestScore >= 0.55f) {
            SpeakerMatchResult(bestSpeaker.id, "${bestSpeaker.name} (추정)", bestScore.coerceIn(0f, 1f))
        } else {
            SpeakerMatchResult(null, "화자 미식별", bestScore.coerceIn(0f, 1f))
        }
    }

    fun matchSpeakerByRmsCadence(
        avgRmsDb: Float,
        peakRmsDb: Float,
        registeredSpeakers: List<SpeakerProfile>,
        activeSpeakerId: Long?
    ): SpeakerMatchResult {
        if (registeredSpeakers.isEmpty()) {
            return SpeakerMatchResult(null, "참석자", 0f)
        }
        if (activeSpeakerId != null) {
            val pinned = registeredSpeakers.firstOrNull { it.id == activeSpeakerId }
            if (pinned != null) {
                return SpeakerMatchResult(pinned.id, pinned.name, 0.95f)
            }
        }
        val trained = registeredSpeakers.filter { it.voiceVector.isNotEmpty() }
        if (trained.isEmpty()) {
            val first = registeredSpeakers.first()
            return SpeakerMatchResult(first.id, first.name, 0.60f)
        }
        // Lightweight energy-profile proximity fallback when SpeechRecognizer holds exclusive mic access
        val normalizedEnergy = ((avgRmsDb + 2f) / 14f).coerceIn(0f, 1f)
        val normalizedDynamic = ((peakRmsDb - avgRmsDb) / 10f).coerceIn(0f, 1f)
        val closest = trained.minByOrNull { profile ->
            val vecEnergy = profile.voiceVector.getOrElse(2) { 0.5f }
            val vecPitch = profile.voiceVector.getOrElse(0) { 0.5f }
            abs(vecEnergy - normalizedEnergy) + abs(vecPitch - normalizedDynamic) * 0.5f
        } ?: trained.first()
        return SpeakerMatchResult(closest.id, closest.name, 0.78f)
    }

    private fun goertzelMagnitude(
        samples: FloatArray,
        offset: Int,
        length: Int,
        targetFreq: Float,
        sampleRate: Int
    ): Float {
        val omega = (2.0 * PI * targetFreq / sampleRate)
        val coeff = 2.0 * cos(omega)
        var sPrev = 0.0
        var sPrev2 = 0.0
        for (i in 0 until length) {
            val s = samples[offset + i] + coeff * sPrev - sPrev2
            sPrev2 = sPrev
            sPrev = s
        }
        val power = sPrev2 * sPrev2 + sPrev * sPrev - coeff * sPrev * sPrev2
        return sqrt(maxOf(0.0, power)).toFloat() / length
    }

    private fun normalizeVector(vector: List<Float>): List<Float> {
        val norm = sqrt(vector.fold(0.0) { acc, v -> acc + v * v }).toFloat()
        if (norm < 1e-6f) return vector
        return vector.map { it / norm }
    }

    fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-6f) (dot / denom).coerceIn(-1f, 1f) else 0f
    }
}
