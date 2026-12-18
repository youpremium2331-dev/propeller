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
 * 음성 퀴즈 미션(나라 수도 + 암산).
 *
 * 앱이 문제를 한국어 TTS 로 읽어 주고 화면에도 보여 준다. [다시 듣기]로 언제든 다시 읽는다.
 * 문제를 다 읽으면 알람음을 줄이고 ko-KR 음성 인식으로 답을 받는다.
 * 오답·시간 초과·인식 실패면 곧바로 알람음을 되돌린다.
 */
class VoiceQuizMissionView(
    context: Context,
    difficulty: Difficulty,
    reason: String? = null,
    onPassed: (Double) -> Unit,
    onFallback: (String) -> Unit
) : BaseVoiceMissionView(context, "🎙️ 음성 퀴즈", difficulty, reason, onPassed, onFallback) {

    private val random = Random(System.currentTimeMillis())
    private var quiz: Quiz = QuizBank.next(difficulty, random)
    private val kindText: TextView
    private val questionText: TextView

    init {
        kindText = Ui.text(context, quizKindLabel(), 13f, Ui.MUTED, gravity = Gravity.CENTER).apply {
            setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 2f))
        }
        body.addView(kindText)

        questionText = Ui.text(context, quiz.prompt, 26f, Ui.TEXT, bold = true, gravity = Gravity.CENTER).apply {
            setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 6f))
            minHeight = Ui.dp(context, 76f)
        }
        body.addView(questionText)

        val listenAgain = Ui.actionButton(context, "🔊 다시 듣기", filled = false, sizeSp = 15f) {
            readQuestion()
        }
        listenAgain.contentDescription = "문제를 다시 읽어 줍니다"
        body.addView(
            listenAgain,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        addStatusLine()
        statusText.text = "문제를 읽어 드릴게요…"
        addFallbackButton()

        readQuestion()
    }

    private fun quizKindLabel(): String = when (quiz.kind) {
        QuizKind.CAPITAL -> "수도 퀴즈 · 나라의 수도를 말해 주세요"
        QuizKind.ARITHMETIC -> "암산 · 숫자로 답해 주세요"
    }

    private fun readQuestion() {
        if (finished) return
        if (!VoiceSupport.canRunVoiceMission(context)) {
            switchToDrawing("음성 인식을 쓸 수 없어 그림 미션으로 바꿨어요")
            return
        }
        statusText.setTextColor(Ui.TEXT)
        statusText.text = "문제를 읽어 드릴게요…"
        say(quiz.prompt, Locale.KOREAN, rate = 0.95f) {
            if (finished) return@say
            beginListening()
        }
    }

    private fun beginListening() {
        if (finished) return
        statusText.setTextColor(Ui.MUTED)
        statusText.text = "듣는 중이에요… 정답을 말해 주세요"
        startListening("ko-KR") { texts -> judge(texts) }
    }

    private fun judge(texts: List<String>) {
        if (QuizBank.isCorrect(quiz, texts)) {
            passMission(1.0, "정답! 「${quiz.answerText}」 알람음을 되돌릴게요")
        } else {
            failRound("아쉬워요. 다시 한 번 말해 보세요")
        }
    }

    override fun onRetry() {
        if (finished) return
        readQuestion()
    }

    override fun onRecognitionError(error: Int) {
        val message = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "못 들었어요. 정답을 또박또박 말해 주세요"
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "음성 인식 서버에 연결하지 못했어요"
            SpeechRecognizer.ERROR_AUDIO -> "마이크를 열지 못했어요"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "다른 앱이 마이크를 쓰고 있어요"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "마이크 권한이 없어요"
            else -> "음성을 알아듣지 못했어요"
        }
        failRecognition(error, message)
    }

    /** 같은 문제를 새로 만들지 않고 다시 읽어 준다(문제가 바뀌면 더 억울하니까). */
    fun currentQuiz(): Quiz = quiz
}
