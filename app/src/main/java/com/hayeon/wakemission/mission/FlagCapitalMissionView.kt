package com.hayeon.wakemission.mission

import android.content.Context
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.speech.VoiceSupport
import com.hayeon.wakemission.ui.Ui
import java.util.Locale
import kotlin.random.Random

/**
 * 국기·수도 음성 퀴즈 미션(v0.4.0).
 *
 * 두 가지 출제 방식 중 하나가 미션 시작 때 무작위로 정해진다.
 * 1) [QuizMode.FLAG] (v0.3.0 방식): 국기를 크게 띄우고 TTS 로 "이 국기는 어느 나라일까요?" 를 읽는다.
 *    마이크로 나라 이름을 말하면(한국어·영어 모두 인정) "정답! 수도는 어디일까요?" 를 묻고 수도 답을 듣는다.
 *    첫 답에서 "프랑스 파리" 처럼 나라와 수도를 한꺼번에 말해도 둘 다 통과한다.
 * 2) [QuizMode.SPOKEN_COUNTRY] (v0.4.0 신규): 국기는 보여 주지 않는다. TTS 가
 *    "프랑스의 수도는 어디일까요?" 처럼 나라 이름을 읽어 주면 사용자가 수도만 말한다(한국어·영어 모두 인정).
 *
 * 마이크/음성 인식을 쓸 수 없거나 3번 연속 실패하면 MissionHost 가 현재 모드에 맞는
 * 4지선다 터치 화면으로 바꾼다(국기 모드: 나라→수도, 나라 이름 모드: 수도 4지선다).
 */
class FlagCapitalMissionView(
    context: Context,
    difficulty: Difficulty,
    reason: String? = null,
    flagCode: String? = null,
    quizMode: QuizMode = QuizMode.FLAG,
    onPassed: (Double) -> Unit,
    onFallback: (String) -> Unit,
    private val autoStart: Boolean = true,
    voiceAvailableOverride: Boolean? = null
) : BaseVoiceMissionView(
    context,
    if (quizMode == QuizMode.SPOKEN_COUNTRY) "🎙️ 나라 이름 듣고 수도 맞히기" else "🚩 국기·수도 퀴즈",
    difficulty,
    reason,
    onPassed,
    onFallback
) {

    enum class Phase { COUNTRY, CAPITAL }

    private val mode: QuizMode = quizMode
    private val random = Random(System.currentTimeMillis())
    private val question: FlagQuestion =
        FlagQuizBank.question(flagCode) ?: FlagQuizBank.random(random)
    private val voiceAvailable: Boolean =
        voiceAvailableOverride ?: VoiceSupport.canRunVoiceMission(context)

    // 나라 이름 듣고 수도 맞히기 모드는 처음부터 수도만 묻는다.
    private var phase: Phase =
        if (mode == QuizMode.SPOKEN_COUNTRY) Phase.CAPITAL else Phase.COUNTRY

    private val kindText: TextView
    private val promptText: TextView

    init {
        val spoken = mode == QuizMode.SPOKEN_COUNTRY
        kindText = Ui.text(
            context,
            if (spoken) "음성 문제 · 나라 이름을 듣고 수도를 말해 주세요"
            else "국기 퀴즈 · 국기를 보고 나라와 수도를 말해 주세요",
            13f,
            Ui.MUTED,
            gravity = Gravity.CENTER
        ).apply { setPadding(0, Ui.dp(context, 2f), 0, Ui.dp(context, 6f)) }
        body.addView(kindText)

        if (spoken) {
            // 국기 대신 음성 문제 카드를 띄운다 — 정답 국기는 미리 보여 주지 않는다.
            val voiceBox = FrameLayout(context).apply {
                background = Ui.rounded(Ui.CARD, 12f, context, 0xFF3A4558.toInt(), 1.5f)
                setPadding(Ui.dp(context, 8f), Ui.dp(context, 8f), Ui.dp(context, 8f), Ui.dp(context, 8f))
            }
            val inner = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            inner.addView(
                Ui.text(context, "🎙️", 60f, Ui.ACCENT, gravity = Gravity.CENTER)
                    .apply { contentDescription = "음성 문제" }
            )
            inner.addView(
                Ui.text(context, "음성 문제", 20f, Ui.TEXT, bold = true, gravity = Gravity.CENTER)
                    .apply { setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 2f)) }
            )
            inner.addView(
                Ui.text(
                    context,
                    "국기 없이 나라 이름을 듣고\n수도를 맞혀 보세요",
                    13f,
                    Ui.MUTED,
                    gravity = Gravity.CENTER
                )
            )
            voiceBox.addView(inner)
            body.addView(
                voiceBox,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    Ui.dp(context, 196f)
                )
            )
        } else {
            val flagBox = FrameLayout(context).apply {
                background = Ui.rounded(Ui.CARD, 12f, context, 0xFF3A4558.toInt(), 1.5f)
                setPadding(Ui.dp(context, 8f), Ui.dp(context, 8f), Ui.dp(context, 8f), Ui.dp(context, 8f))
            }
            flagBox.addView(
                FlagImages.imageView(context, question.code),
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            body.addView(
                flagBox,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    Ui.dp(context, 196f)
                )
            )
        }

        promptText = Ui.text(
            context,
            if (spoken) question.spokenPrompt else question.countryPrompt,
            26f,
            Ui.TEXT,
            bold = true,
            gravity = Gravity.CENTER
        ).apply {
            setPadding(0, Ui.dp(context, 10f), 0, Ui.dp(context, 4f))
            minHeight = Ui.dp(context, 64f)
        }
        body.addView(promptText)

        val listenAgain = Ui.actionButton(context, "🔊 다시 듣기", filled = false, sizeSp = 15f) {
            readCurrentQuestion()
        }
        listenAgain.contentDescription = "문제를 다시 읽어 줍니다"
        body.addView(
            listenAgain,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        addStatusLine()
        statusText.text = "문제를 읽어 드릴게요…"
        addFallbackButton()

        if (autoStart) readCurrentQuestion()
    }

    /** 테스트·진단용. */
    fun currentQuestion(): FlagQuestion = question

    fun currentPhase(): Phase = phase

    fun currentMode(): QuizMode = mode

    /** 테스트·진단용: 음성 인식 결과 문장들을 직접 넣어 판정해 본다. */
    fun submitTranscripts(texts: List<String>) {
        judge(texts)
    }

    private fun readCurrentQuestion() {
        if (finished) return
        if (!voiceAvailable) {
            switchToFallback("음성 인식을 쓸 수 없어 4지선다로 바꿨어요")
            return
        }
        statusText.setTextColor(Ui.TEXT)
        statusText.text = "문제를 읽어 드릴게요…"
        val spoken = when {
            mode == QuizMode.SPOKEN_COUNTRY -> question.spokenPrompt
            phase == Phase.COUNTRY -> question.countryPrompt
            else -> question.capitalPrompt
        }
        say(spoken, Locale.KOREAN, rate = 0.95f) {
            if (finished) return@say
            beginListening()
        }
    }

    private fun beginListening() {
        if (finished) return
        statusText.setTextColor(Ui.MUTED)
        statusText.text = if (mode == QuizMode.SPOKEN_COUNTRY || phase == Phase.CAPITAL) {
            "듣는 중이에요… 수도 이름을 말해 주세요"
        } else {
            "듣는 중이에요… 나라 이름을 말해 주세요"
        }
        startListening("ko-KR") { texts -> judge(texts) }
    }

    private fun judge(texts: List<String>) {
        if (finished) return
        val match = FlagQuizBank.match(question, texts)
        if (mode == QuizMode.SPOKEN_COUNTRY) {
            if (match.capital) {
                passMission(1.0, "정답! 「${question.country} · ${question.capital}」 알람음을 되돌릴게요")
            } else {
                failRound("아쉬워요. 수도 이름을 다시 말해 보세요")
            }
            return
        }
        when (phase) {
            Phase.COUNTRY -> when {
                match.country && match.capital -> {
                    // "프랑스 파리" 처럼 나라와 수도를 한 번에 말한 경우
                    passMission(1.0, "정답! 「${question.country} · ${question.capital}」 알람음을 되돌릴게요")
                }
                match.country -> advanceToCapital()
                else -> failRound("아쉬워요. 나라 이름을 다시 말해 보세요")
            }
            Phase.CAPITAL -> {
                if (match.capital) {
                    passMission(1.0, "정답! 「${question.country} · ${question.capital}」 알람음을 되돌릴게요")
                } else {
                    failRound("아쉬워요. 수도 이름을 다시 말해 보세요")
                }
            }
        }
    }

    private fun advanceToCapital() {
        if (finished) return
        phase = Phase.CAPITAL
        promptText.text = question.capitalPrompt
        kindText.text = "국기 퀴즈 · 나라를 맞혔어요! 이제 수도를 말해 주세요"
        statusText.setTextColor(Ui.OK)
        statusText.text = "정답! 수도는 어디일까요?"
        say(question.capitalPrompt, Locale.KOREAN, rate = 0.95f) {
            if (finished) return@say
            beginListening()
        }
    }

    override fun onRetry() {
        if (finished) return
        readCurrentQuestion()
    }

    public override fun onRecognitionError(error: Int) {
        val message = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "못 들었어요. 답을 또박또박 말해 주세요"
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "음성 인식 서버에 연결하지 못했어요"
            SpeechRecognizer.ERROR_AUDIO -> "마이크를 열지 못했어요"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "다른 앱이 마이크를 쓰고 있어요"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "마이크 권한이 없어요"
            else -> "음성을 알아듣지 못했어요"
        }
        failRecognition(error, message)
    }
}
