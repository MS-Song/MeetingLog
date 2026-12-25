package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

private const val TAG = "SpeakerEnrollment"

/**
 * Captures a short 16kHz mono PCM voice sample on-device and extracts an acoustic speaker signature.
 */
class SpeakerEnrollmentRecorder {

    @SuppressLint("MissingPermission")
    suspend fun recordVoiceSample(
        durationMillis: Long = 3_500L,
        onProgress: (progress: Float, level: Float) -> Unit
    ): Result<List<Float>> = withContext(Dispatchers.IO) {
        val sampleRate = AcousticVoiceProfileEngine.SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            return@withContext Result.failure(IllegalStateException("오디오 녹음 버퍼를 초기화할 수 없습니다."))
        }

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 4096)
            )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord creation failed", e)
            return@withContext Result.failure(e)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext Result.failure(IllegalStateException("마이크 장치를 초기화하지 못했습니다."))
        }

        val targetSamples = ((sampleRate * durationMillis) / 1000L).toInt()
        val collected = ShortArray(targetSamples)
        var offset = 0
        val chunk = ShortArray(1024)

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive && offset < targetSamples) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, targetSamples - offset))
                if (read > 0) {
                    System.arraycopy(chunk, 0, collected, offset, read)
                    offset += read
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val norm = chunk[i] / 32768.0
                        sumSq += norm * norm
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val level = (rms * 5f).coerceIn(0f, 1f)
                    val progress = (offset.toFloat() / targetSamples).coerceIn(0f, 1f)
                    onProgress(progress, level)
                } else {
                    break
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error capturing voice sample", e)
            return@withContext Result.failure(e)
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }

        val captured = if (offset < targetSamples) collected.copyOf(offset) else collected
        val vector = AcousticVoiceProfileEngine.extractFeatureVector(captured)
        if (vector.isEmpty()) {
            Result.failure(IllegalStateException("음성 크기가 너무 작습니다. 마이크 가까이에서 또렷하게 말씀해 주세요."))
        } else {
            Result.success(vector)
        }
    }
}
