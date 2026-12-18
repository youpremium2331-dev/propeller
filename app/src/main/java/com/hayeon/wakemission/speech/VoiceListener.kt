package com.hayeon.wakemission.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * 음성 인식 도우미.
 *
 * 1순위: 온디바이스 인식(API 31+, 기기에 언어 팩이 있을 때) — 인터넷 없이 동작
 * 2순위: 일반 인식(온라인 폴백) — 온디바이스가 없거나 실패하면 자동 전환
 *
 * 인식 한 번마다 SpeechRecognizer 를 새로 만들고 끝나면 반드시 버린다.
 * (재사용하면 이전 오류 상태가 남아 다음 인식이 바로 실패하는 기기가 있다.)
 */
class VoiceListener(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var onResult: ((List<String>) -> Unit)? = null
    private var onError: ((Int) -> Unit)? = null
    private var languageTag: String = "ko-KR"
    private var active = false

    /** 온디바이스 인식을 실제로 썼는지(안내 문구용). */
    var lastUsedOnDevice = false
        private set

    fun listen(
        languageTag: String,
        onResult: (List<String>) -> Unit,
        onError: (Int) -> Unit
    ) {
        cancel()
        this.languageTag = languageTag
        this.onResult = onResult
        this.onError = onError
        start(preferOnDevice = VoiceSupport.onDeviceAvailable(context), allowFallback = true)
    }

    private fun start(preferOnDevice: Boolean, allowFallback: Boolean) {
        val sr = try {
            if (preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                lastUsedOnDevice = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                lastUsedOnDevice = false
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (e: Exception) {
            Log.w(TAG, "온디바이스 인식 생성 실패: ${e.message}")
            if (preferOnDevice && allowFallback) {
                start(preferOnDevice = false, allowFallback = false)
                return
            }
            finishError(SpeechRecognizer.ERROR_CLIENT)
            return
        }

        recognizer = sr
        active = true
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (needsOnlineFallback(error) && allowFallback) {
                    Log.i(TAG, "온디바이스 인식 오류($error) → 온라인 인식으로 전환")
                    release()
                    start(preferOnDevice = false, allowFallback = false)
                    return
                }
                finishError(error)
            }

            override fun onResults(results: Bundle?) {
                val texts = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()
                finishResult(texts)
            }

            override fun onPartialResults(partialResults: Bundle?) {}

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        try {
            sr.startListening(intent())
        } catch (e: Exception) {
            Log.w(TAG, "startListening 실패: ${e.message}")
            finishError(SpeechRecognizer.ERROR_CLIENT)
            return
        }

        val watchdog = Runnable {
            if (!active) return@Runnable
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
            finishError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        }
        handler.postDelayed(watchdog, LISTEN_TIMEOUT_MS)
    }

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 6)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_200L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 700L)
        if (lastUsedOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
    }

    private fun needsOnlineFallback(error: Int): Boolean = when (error) {
        SpeechRecognizer.ERROR_CLIENT,
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> true
        else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT
            )
    }

    private fun finishResult(texts: List<String>) {
        val cb = onResult
        release()
        cb?.invoke(texts)
    }

    private fun finishError(error: Int) {
        val cb = onError
        release()
        cb?.invoke(error)
    }

    fun cancel() {
        release()
    }

    private fun release() {
        active = false
        handler.removeCallbacksAndMessages(null)
        val sr = recognizer
        recognizer = null
        if (sr != null) {
            try {
                sr.cancel()
            } catch (_: Exception) {
            }
            try {
                sr.destroy()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val TAG = "VoiceListener"
        private const val LISTEN_TIMEOUT_MS = 8_000L
    }
}
