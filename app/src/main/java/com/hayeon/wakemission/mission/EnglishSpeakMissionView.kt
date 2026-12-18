package com.hayeon.wakemission.mission

import android.content.Context
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.speech.VoiceSupport
import com.hayeon.wakemission.ui.Ui
import java.util.Locale
import kotlin.random.Random

/**
 * 영어 문장 말하기 미션(English tongue twister).
 *
 * 화면에 영어 문장을 띄우고 [발음 듣기]로 영어 TTS 를 들려준다.
 * [말하기 시작]을 누르면 알람음을 줄이고 en-US 음성 인식으로 받아 유사도로 판정한다.
 * v0.2.0 은 짧고 쉬운 문장 6개만 쓴다.
 */
class EnglishSpeakMissionView(
    context: Context,
    difficulty: Difficulty,
    reason: String? = null,
    onPassed: (Double) -> Unit,
    onFallback: (String) -> Unit
) : BaseVoiceMissionView(context, "🗣️ 영어 문장 말하기", difficulty, reason, onPassed, onFallback) {

    private val random = Random(System.currentTimeMillis())
    private var sentence: String = EnglishPhrases.next(difficulty, random)
    private val stageText: TextView
    private val sentenceText: TextView
    private val hintText: TextView
    private var listening = false

    init {
        stageText = Ui.text(context, stageLabel(), 13f, Ui.MUTED, gravity = Gravity.CENTER).apply {
            setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 4f))
        }
        body.addView(stageText)

        sentenceText = Ui.text(context, sentence, 26f, Ui.TEXT, bold = true, gravity = Gravity.CENTER).apply {
            setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 4f))
            minHeight = Ui.dp(context, 80f)
        }
        body.addView(sentenceText)

        hintText = Ui.text(context, EnglishPhrases.hints[sentence] ?: "", 13f, Ui.MUTED, gravity = Gravity.CENTER)
        body.addView(hintText)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(context, 12f), 0, 0)
        }
        val hear = Ui.actionButton(context, "🔊 발음 듣기", filled = false, sizeSp = 14f, paddingH = 10f) {
            playPronunciation()
        }
        val speak = Ui.actionButton(context, "🎤 말하기 시작", filled = true, sizeSp = 14f, paddingH = 10f) {
            beginListening()
        }
        listOf(hear, speak).forEachIndexed { index, view ->
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (index > 0) lp.leftMargin = Ui.dp(context, 8f)
            row.addView(view, lp)
        }
        body.addView(row)

        addStatusLine()
        statusText.text = "문장을 소리 내어 읽어 보세요"

        val another = Ui.actionButton(context, "다른 문장", filled = false, sizeSp = 13f, paddingV = 10f) {
            newSentence()
        }
        body.addView(
            another,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = Ui.dp(context, 8f) }
        )
        addFallbackButton()
    }

    private fun stageLabel(): String =
        "쉬운 문장 · 통과 기준 유사도 ${EnglishPhrases.percent(EnglishPhrases.threshold(difficulty))}%"

    private fun newSentence() {
        if (finished) return
        listening = false
        listener.cancel()
        restoreAlarm()
        sentence = EnglishPhrases.nextDifferent(sentence, difficulty, random)
        sentenceText.text = sentence
        hintText.text = EnglishPhrases.hints[sentence] ?: ""
        statusText.setTextColor(Ui.TEXT)
        statusText.text = "새 문장이에요. 소리 내어 읽어 보세요"
    }

    private fun playPronunciation() {
        if (finished) return
        if (!VoiceSupport.ttsAvailable(context)) {
            statusText.setTextColor(Ui.MUTED)
            statusText.text = "이 기기에는 영어 음성을 읽어 줄 엔진이 없어요. 화면 문장을 보고 따라 해 주세요"
            return
        }
        statusText.setTextColor(Ui.TEXT)
        statusText.text = "발음을 들려드릴게요…"
        say(sentence, Locale.US, rate = 0.85f) {
            if (finished) return@say
            restoreAlarm()
            statusText.text = "따라 읽을 준비가 되면 [말하기 시작]을 눌러 주세요"
        }
    }

    private fun beginListening() {
        if (finished) return
        if (listening) {
            listener.cancel()
            listening = false
        }
        if (!VoiceSupport.canRunVoiceMission(context)) {
            switchToDrawing("음성 인식을 쓸 수 없어 그림 미션으로 바꿨어요")
            return
        }
        listening = true
        statusText.setTextColor(Ui.MUTED)
        statusText.text = "듣는 중이에요… 문장을 읽어 주세요"
        startListening("en-US") { texts ->
            listening = false
            judge(texts)
        }
    }

    private fun judge(texts: List<String>) {
        val best = EnglishPhrases.bestScore(sentence, texts)
        val threshold = EnglishPhrases.threshold(difficulty)
        recordScore(best)
        if (best >= threshold) {
            passMission(best, "통과! 유사도 ${EnglishPhrases.percent(best)}% · 알람음을 되돌릴게요")
        } else {
            val heard = texts.firstOrNull()?.take(40)?.let { "「$it」" } ?: ""
            failRound("유사도 ${EnglishPhrases.percent(best)}%$heard · 조금 더 또렷하게 다시 읽어 보세요")
        }
    }

    /** 테스트·진단용 마지막 점수. */
    var lastScore: Double = 0.0
        private set

    private fun recordScore(value: Double) {
        lastScore = value
    }

    override fun onRetry() {
        if (finished) return
        beginListening()
    }

    override fun onRecognitionError(error: Int) {
        listening = false
        val message = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "못 들었어요. 문장을 조금 크게 읽어 주세요"
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "음성 인식 서버에 연결하지 못했어요"
            SpeechRecognizer.ERROR_AUDIO -> "마이크를 열지 못했어요"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "다른 앱이 마이크를 쓰고 있어요"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "마이크 권한이 없어요"
            else -> "음성을 알아듣지 못했어요"
        }
        failRecognition(error, message, treatAsRetry = false)
    }

    fun currentSentence(): String = sentence
}
