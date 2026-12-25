package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.sqrt

private const val TAG = "LiveMeetingRecorder"

data class UtteranceCapture(
    val text: String,
    val avgRmsDb: Float,
    val peakRmsDb: Float
)

/**
 * Manages real-time Android SpeechRecognizer continuous dictation (with offline-first flag)
 * and falls back gracefully to encrypted local PCM AudioRecord capture when SpeechRecognizer
 * is unavailable or audio-only offline capture is active.
 */
class LiveMeetingRecorder(
    private val context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalUtterance: (UtteranceCapture) -> Unit,
    private val onAmplitudeChanged: (Float) -> Unit,
    private val onEngineStatus: (String) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var isPaused = false
    private var preferOffline = true
    private var localeTag = "ko-KR"

    private var rmsSum = 0f
    private var rmsCount = 0
    private var rmsPeak = 0f

    // Fallback offline PCM recorder when RecognitionService is absent or errors out
    @Volatile
    private var pcmRecordingActive = false
    private var pcmBuffer = ByteArrayOutputStream()
    private var pcmThread: Thread? = null

    fun start(preferOfflineMode: Boolean, languageTag: String = "ko-KR") {
        this.preferOffline = preferOfflineMode
        this.localeTag = languageTag
        this.isListening = true
        this.isPaused = false
        this.pcmBuffer = ByteArrayOutputStream()

        mainHandler.post {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                initAndListenSpeechRecognizer()
                onEngineStatus(
                    if (preferOfflineMode) "온디바이스 우선 실시간 음성 인식 활성"
                    else "실시간 음성 인식 활성"
                )
            } else {
                onEngineStatus("오프라인 오디오 암호화 녹음 모드 (음성 인식 서비스 미지원 기기)")
                startOfflinePcmCapture()
            }
        }
    }

    fun pause() {
        isPaused = true
        mainHandler.post {
            runCatching { speechRecognizer?.cancel() }
        }
        stopOfflinePcmCapture()
        onAmplitudeChanged(0f)
        onEngineStatus("녹음 일시정지됨")
    }

    fun resume() {
        if (!isListening) return
        isPaused = false
        mainHandler.post {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                startListeningCycle()
                onEngineStatus("실시간 음성 인식 재개")
            } else {
                startOfflinePcmCapture()
                onEngineStatus("오프라인 오디오 녹음 재개")
            }
        }
    }

    fun stopAndExtractPcmBytes(): ByteArray {
        isListening = false
        isPaused = false
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.destroy()
                speechRecognizer = null
            }
        }
        stopOfflinePcmCapture()
        onAmplitudeChanged(0f)
        return pcmBuffer.toByteArray()
    }

    private fun initAndListenSpeechRecognizer() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    rmsSum = 0f
                    rmsCount = 0
                    rmsPeak = 0f
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    if (!isListening || isPaused) return
                    rmsSum += rmsdB
                    rmsCount++
                    if (rmsdB > rmsPeak) rmsPeak = rmsdB
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                    onAmplitudeChanged(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) {
                    if (buffer != null && buffer.isNotEmpty()) {
                        synchronized(pcmBuffer) {
                            if (pcmBuffer.size() < 4 * 1024 * 1024) {
                                pcmBuffer.write(buffer)
                            }
                        }
                    }
                }

                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (!isListening || isPaused) return
                    Log.w(TAG, "SpeechRecognizer error code=$error")
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> scheduleRestart(250L)
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            onEngineStatus("네트워크 없음 · 오프라인 음성 녹음 모드로 전환")
                            startOfflinePcmCapture()
                        }
                        SpeechRecognizer.ERROR_AUDIO,
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            onEngineStatus("마이크 접근을 확인해 주세요 (코드 $error)")
                            scheduleRestart(1200L)
                        }
                        else -> scheduleRestart(600L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        val avgRms = if (rmsCount > 0) rmsSum / rmsCount else 2f
                        onFinalUtterance(
                            UtteranceCapture(
                                text = text,
                                avgRmsDb = avgRms,
                                peakRmsDb = rmsPeak
                            )
                        )
                    }
                    onPartialResult("")
                    if (isListening && !isPaused) {
                        scheduleRestart(180L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        onPartialResult(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        startListeningCycle()
    }

    private fun startListeningCycle() {
        if (!isListening || isPaused) return
        val recognizer = speechRecognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        runCatching { recognizer.startListening(intent) }
            .onFailure { err ->
                Log.e(TAG, "Failed to start listening", err)
                startOfflinePcmCapture()
            }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.postDelayed({
            if (isListening && !isPaused) {
                startListeningCycle()
            }
        }, delayMs)
    }

    @SuppressLint("MissingPermission")
    private fun startOfflinePcmCapture() {
        if (pcmRecordingActive) return
        val sampleRate = AcousticVoiceProfileEngine.SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 4096)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Offline PCM AudioRecord failed", e)
            return
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return
        }

        pcmRecordingActive = true
        pcmThread = thread(name = "SorokOfflineAudio") {
            val shortBuf = ShortArray(1024)
            val byteBuf = ByteBuffer.allocate(shortBuf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            try {
                recorder.startRecording()
                while (pcmRecordingActive && isListening && !isPaused) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        byteBuf.clear()
                        for (i in 0 until read) {
                            val s = shortBuf[i]
                            byteBuf.putShort(s)
                            val n = s / 32768.0
                            sumSq += n * n
                        }
                        synchronized(pcmBuffer) {
                            if (pcmBuffer.size() < 4 * 1024 * 1024) {
                                pcmBuffer.write(byteBuf.array(), 0, read * 2)
                            }
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        val level = (rms * 5f).coerceIn(0.05f, 1f)
                        mainHandler.post { onAmplitudeChanged(level) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Offline PCM capture loop error", e)
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                pcmRecordingActive = false
            }
        }
    }

    private fun stopOfflinePcmCapture() {
        pcmRecordingActive = false
        pcmThread?.interrupt()
        pcmThread = null
    }
}
