package com.hayeon.wakemission.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import kotlin.math.max

/**
 * 문제·문장을 소리 내어 읽어 주는 TTS 도우미.
 *
 * 알람이 울리는 중이라 USAGE_ALARM 으로 재생한다(무음·진동 모드에서도 들리도록).
 * 초기화 실패·언어 미지원이면 소리 없이 곧바로 onDone 을 불러 흐름이 멈추지 않게 한다.
 */
class TtsSpeaker(private val context: Context) {

    private data class Pending(
        val text: String,
        val locale: Locale,
        val rate: Float,
        val onDone: () -> Unit
    )

    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var initializing = false
    private var ready = false
    private var broken = false
    private var pending: Pending? = null
    private var generation = 0
    private var watchdog: Runnable? = null

    /** 마지막으로 요청한 언어를 엔진이 지원하는지. false 면 화면 글자로만 안내한다. */
    var languageSupported: Boolean = true
        private set

    /** 실제로 소리를 냈는지(점검·안내 문구용). */
    var spoken: Boolean = false
        private set

    fun speak(text: String, locale: Locale = Locale.KOREAN, rate: Float = 0.95f, onDone: () -> Unit) {
        cancelWatchdog()
        if (broken) {
            languageSupported = false
            onDone()
            return
        }
        if (!ready) {
            pending = Pending(text, locale, rate, onDone)
            ensureEngine()
            return
        }
        startUtterance(Pending(text, locale, rate, onDone))
    }

    private fun ensureEngine() {
        if (tts != null || initializing || broken) return
        initializing = true
        try {
            tts = TextToSpeech(context) { status ->
                initializing = false
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    try {
                        tts?.setAudioAttributes(alarmAttributes())
                    } catch (_: Exception) {
                    }
                    pending?.let { p ->
                        pending = null
                        startUtterance(p)
                    }
                } else {
                    Log.w(TAG, "TTS init failed: $status")
                    broken = true
                    languageSupported = false
                    val p = pending
                    pending = null
                    p?.onDone?.invoke()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TTS 생성 실패: ${e.message}")
            initializing = false
            broken = true
            languageSupported = false
            val p = pending
            pending = null
            p?.onDone?.invoke()
        }
    }

    private fun alarmAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private fun startUtterance(p: Pending) {
        val engine = tts
        if (engine == null) {
            languageSupported = false
            p.onDone()
            return
        }
        val langResult = try {
            engine.setLanguage(p.locale)
        } catch (_: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            languageSupported = false
            p.onDone()
            return
        }
        languageSupported = true
        generation++
        val id = "wake-tts-$generation"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                spoken = true
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != id) return
                handler.post {
                    cancelWatchdog()
                    p.onDone()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId != id) return
                handler.post {
                    cancelWatchdog()
                    p.onDone()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != id) return
                handler.post {
                    cancelWatchdog()
                    p.onDone()
                }
            }
        })
        try {
            engine.setSpeechRate(p.rate.coerceIn(0.5f, 2.0f))
            val queue = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                engine.speak(p.text, TextToSpeech.QUEUE_FLUSH, null, id)
            } else {
                @Suppress("DEPRECATION")
                engine.speak(p.text, TextToSpeech.QUEUE_FLUSH, null)
            }
            if (queue == TextToSpeech.ERROR) {
                cancelWatchdog()
                p.onDone()
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "speak 실패: ${e.message}")
            cancelWatchdog()
            p.onDone()
            return
        }
        // 콜백이 오지 않는 기기를 대비한 안전장치: 글자 수에 비례한 시간 뒤 강제 진행.
        val limit = max(4_000L, 1_200L + p.text.length * 180L)
        val runnable = Runnable {
            p.onDone()
        }
        watchdog = runnable
        handler.postDelayed(runnable, limit)
    }

    private fun cancelWatchdog() {
        watchdog?.let { handler.removeCallbacks(it) }
        watchdog = null
    }

    fun stop() {
        cancelWatchdog()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        cancelWatchdog()
        handler.removeCallbacksAndMessages(null)
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ready = false
        broken = true
        pending = null
    }

    companion object {
        private const val TAG = "TtsSpeaker"
    }
}
