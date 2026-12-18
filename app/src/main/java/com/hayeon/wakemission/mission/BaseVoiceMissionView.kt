package com.hayeon.wakemission.mission

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.hayeon.wakemission.alarm.AlarmAudioHolder
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.speech.TtsSpeaker
import com.hayeon.wakemission.speech.VoiceListener
import com.hayeon.wakemission.ui.Ui
import java.util.Locale

/**
 * 음성 미션(국기·수도 퀴즈, 영어 말하기)의 공통 뼈대.
 *
 * 흐름: 알람음 줄이기(ducking) → TTS 로 읽기 → 음성 인식 → 판정.
 * 오답·시간 초과·인식 실패 때는 곧바로 알람음을 되돌린다.
 * 인식이 3번 연속 실패하면(권한·엔진·마이크 문제) 화면 4지선다 터치 문제로 넘겨 알람이 먹통이 되지 않게 한다.
 * 사용자가 직접 [4지선다로 풀기]를 누를 수도 있다.
 */
abstract class BaseVoiceMissionView(
    context: Context,
    title: String,
    protected val difficulty: Difficulty,
    reason: String?,
    private val onPassed: (Double) -> Unit,
    private val onFallback: (String) -> Unit
) : ScrollView(context) {

    protected val body = LinearLayout(context)
    protected val speaker = TtsSpeaker(context)
    protected val listener = VoiceListener(context)
    protected val uiHandler = Handler(Looper.getMainLooper())
    protected lateinit var statusText: TextView
    protected var finished = false
    protected var failures = 0
    private var ducked = false

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isFillViewport = true
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(
            Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 16f)
        )
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        body.addView(Ui.text(context, title, 22f, Ui.ACCENT, bold = true))
        body.addView(
            Ui.text(
                context,
                "말로 답해야 알람이 꺼져요. 알람 소리는 답을 듣는 동안만 줄어들어요.",
                12f,
                Ui.MUTED
            ).apply { setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 10f)) }
        )
        if (reason != null) {
            body.addView(
                Ui.text(context, "⚠ $reason", 12f, Ui.ACCENT)
                    .apply { setPadding(0, 0, 0, Ui.dp(context, 6f)) }
            )
        }
    }

    /** 상태 한 줄을 body 에 붙인다. 서브클래스가 원하는 위치에서 부른다. */
    protected fun addStatusLine() {
        statusText = Ui.text(context, "", 16f, Ui.TEXT, gravity = Gravity.CENTER).apply {
            setPadding(0, Ui.dp(context, 10f), 0, Ui.dp(context, 6f))
        }
        body.addView(statusText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** 안전장치: 언제든 4지선다 터치 문제로 넘어갈 수 있는 버튼. */
    protected fun addFallbackButton(label: String = "4지선다로 풀기") {
        val btn = Ui.actionButton(context, label, filled = false, sizeSp = 14f) {
            switchToFallback("직접 요청해서 4지선다로 바꿨어요")
        }
        body.addView(
            btn,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                .apply { topMargin = Ui.dp(context, 10f) }
        )
    }

    // ------------------------------------------------------------ 소리 제어
    protected fun duckAlarm() {
        if (ducked) return
        ducked = true
        AlarmAudioHolder.duck()
    }

    protected fun restoreAlarm() {
        if (!ducked) return
        ducked = false
        AlarmAudioHolder.unduck()
    }

    // ------------------------------------------------------------ 진행 동작
    /** 알람음을 줄이고 TTS 로 읽은 뒤 [onDone]. TTS 를 못 쓰면 바로 [onDone]. */
    protected fun say(text: String, locale: Locale, rate: Float = 0.95f, onDone: () -> Unit) {
        duckAlarm()
        speaker.speak(text, locale, rate) {
            if (finished) return@speak
            if (!speaker.languageSupported) {
                statusText.text = "이 기기에서 음성을 읽을 수 없어 글자로만 보여 줄게요"
            }
            onDone()
        }
    }

    /** 알람음을 줄인 채로 음성을 듣는다. */
    protected fun startListening(languageTag: String, onTranscripts: (List<String>) -> Unit) {
        duckAlarm()
        listener.listen(languageTag, onResult = { texts ->
            if (!finished) onTranscripts(texts)
        }, onError = { error ->
            if (!finished) onRecognitionError(error)
        })
    }

    /** 인식 오류 처리. 서브클래스가 자기 흐름에 맞게 부른다. */
    protected abstract fun onRecognitionError(error: Int)

    /** 오답 뒤 다시 시도(같은 문제로 다시 듣기/다시 말하기). */
    protected abstract fun onRetry()

    /** 오답: 알람음을 즉시 되돌리고 잠깐 뒤 다시 시도한다. */
    protected fun failRound(message: String) {
        restoreAlarm()
        statusText.setTextColor(Ui.DANGER)
        statusText.text = message
        uiHandler.postDelayed({
            if (!finished) onRetry()
        }, RETRY_DELAY_MS)
    }

    /**
     * 인식 자체가 실패한 경우. 소리를 되돌리고, 3번 연속이면 4지선다로 바꾼다.
     * [treatAsRetry] 가 참이면 아직 여유가 있을 때 같은 문제로 다시 듣는다.
     */
    protected fun failRecognition(error: Int, message: String, treatAsRetry: Boolean = true) {
        restoreAlarm()
        failures++
        if (failures >= MAX_FAILURES) {
            switchToFallback(fallbackReason(error))
            return
        }
        statusText.setTextColor(Ui.DANGER)
        statusText.text = message
        statusText.append(" (${failures}/${MAX_FAILURES})")
        if (treatAsRetry) {
            uiHandler.postDelayed({
                if (!finished) onRetry()
            }, RETRY_DELAY_MS)
        }
    }

    private fun fallbackReason(error: Int): String = when {
        !com.hayeon.wakemission.speech.VoiceSupport.hasMicPermission(context) ->
            "마이크 권한이 없어 4지선다로 바꿨어요"
        !com.hayeon.wakemission.speech.VoiceSupport.recognitionAvailable(context) ->
            "음성 인식을 쓸 수 없어 4지선다로 바꿨어요"
        error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "마이크 권한이 없어 4지선다로 바꿨어요"
        else ->
            "음성 인식이 ${failures}번 연속 실패해서 4지선다로 바꿨어요"
    }

    /** 정답/통과. 알람음을 되돌리고 콜백을 부른다(콜백이 알람을 끈다). */
    protected fun passMission(score: Double, message: String) {
        if (finished) return
        finished = true
        restoreAlarm()
        speaker.stop()
        listener.cancel()
        uiHandler.removeCallbacksAndMessages(null)
        statusText.setTextColor(Ui.OK)
        statusText.text = message
        onPassed(score)
    }

    /** 안전장치: 4지선다 터치 문제로 전환. 알람음을 되돌리고 화면을 넘긴다. */
    protected fun switchToFallback(reason: String) {
        if (finished) return
        finished = true
        restoreAlarm()
        speaker.shutdown()
        listener.cancel()
        uiHandler.removeCallbacksAndMessages(null)
        onFallback(reason)
    }

    override fun onDetachedFromWindow() {
        finished = true
        restoreAlarm()
        speaker.shutdown()
        listener.cancel()
        uiHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    /**
     * 화면을 벗어나면(다른 앱으로 이동 등) 듣기를 멈추고 알람 소리를 되돌린다.
     * 알람 화면으로 돌아오면 [다시 듣기]·[말하기 시작]을 다시 누르면 된다.
     */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE || finished) return
        listener.cancel()
        restoreAlarm()
        if (::statusText.isInitialized) {
            statusText.setTextColor(Ui.MUTED)
            statusText.text = "잠시 멈췄어요. 다시 시작해 주세요"
        }
    }

    companion object {
        const val MAX_FAILURES = 3
        private const val RETRY_DELAY_MS = 1_400L
    }
}
