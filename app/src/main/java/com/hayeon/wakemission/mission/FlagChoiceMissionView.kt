package com.hayeon.wakemission.mission

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.ui.Ui
import kotlin.random.Random

/**
 * 국기 & 수도 퀴즈의 안전장치 폴백 — 화면 4지선다 터치 고르기(v0.4.0).
 *
 * 마이크 권한이 없거나 음성 인식 서비스가 없거나, 음성 인식이 3번 연속 실패하면
 * 현재 출제 모드에 맞는 4지선다 화면으로 넘어온다.
 * - [QuizMode.FLAG]: 국기를 크게 보여 주고 나라 이름 4개 → 수도 이름 4개 중 고르기
 * - [QuizMode.SPOKEN_COUNTRY]: 국기 없이 나라 이름만 보여 주고 수도 이름 4개 중 고르기
 */
class FlagChoiceMissionView(
    context: Context,
    @Suppress("UNUSED_PARAMETER") difficulty: Difficulty,
    flagCode: String? = null,
    quizMode: QuizMode = QuizMode.FLAG,
    reason: String? = null,
    private val onPassed: (Double) -> Unit,
    private val random: Random = Random(System.currentTimeMillis())
) : ScrollView(context) {

    enum class Phase { COUNTRY, CAPITAL }

    private val mode: QuizMode = quizMode
    private val question: FlagQuestion =
        FlagQuizBank.question(flagCode) ?: FlagQuizBank.random(random)

    // 나라 이름 듣고 수도 맞히기 모드의 폴백은 바로 수도 4지선다다.
    private var phase = if (mode == QuizMode.SPOKEN_COUNTRY) Phase.CAPITAL else Phase.COUNTRY
    private var currentOptions: List<String> = emptyList()
    private var passed = false

    private val promptText: TextView
    private val feedback: TextView
    private val optionGrid: LinearLayout

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isFillViewport = true

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 16f)
            )
        }
        addView(body, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val spoken = mode == QuizMode.SPOKEN_COUNTRY
        body.addView(
            Ui.text(
                context,
                if (spoken) "🎙️ 나라 이름 듣고 수도 맞히기 (4지선다)"
                else "🚩 국기·수도 퀴즈 (4지선다)",
                22f,
                Ui.ACCENT,
                bold = true
            )
        )
        body.addView(
            Ui.text(
                context,
                if (spoken) "음성 대신 화면에서 수도 보기를 눌러 골라 보세요. 정답을 고르면 알람이 꺼져요."
                else "음성 대신 화면에서 눌러서 골라 보세요. 정답을 고르면 알람이 꺼져요.",
                12f,
                Ui.MUTED
            ).apply { setPadding(0, Ui.dp(context, 4f), 0, Ui.dp(context, 8f)) }
        )
        if (reason != null) {
            body.addView(
                Ui.text(context, "⚠ $reason", 12f, Ui.ACCENT)
                    .apply { setPadding(0, 0, 0, Ui.dp(context, 6f)) }
            )
        }

        if (spoken) {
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
                    "국기 없이 나라 이름만 보고\n수도를 골라 보세요",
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
            24f,
            Ui.TEXT,
            bold = true,
            gravity = Gravity.CENTER
        )
            .apply {
                setPadding(0, Ui.dp(context, 12f), 0, Ui.dp(context, 8f))
                minHeight = Ui.dp(context, 48f)
            }
        body.addView(
            promptText,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        feedback = Ui.text(
            context,
            if (spoken) "수도 보기 4개 중 하나를 눌러 주세요" else "보기 4개 중 하나를 눌러 주세요",
            14f,
            Ui.MUTED,
            gravity = Gravity.CENTER
        )
            .apply { setPadding(0, 0, 0, Ui.dp(context, 8f)) }
        body.addView(
            feedback,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        optionGrid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        body.addView(
            optionGrid,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        showOptions()
    }

    /** 테스트·진단용 현재 상태. */
    fun currentPhase(): Phase = phase

    fun currentMode(): QuizMode = mode

    fun currentOptions(): List<String> = currentOptions

    fun currentQuestion(): FlagQuestion = question

    private fun showOptions() {
        currentOptions = FlagQuizBank.choices(question, capital = phase == Phase.CAPITAL, random = random)
        optionGrid.removeAllViews()
        val options = currentOptions
        for (rowIndex in 0 until 2) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, Ui.dp(context, 10f))
            }
            for (col in 0 until 2) {
                val index = rowIndex * 2 + col
                val label = options[index]
                val button = Ui.actionButton(context, label, filled = false, sizeSp = 18f) {
                    choose(label)
                }
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                if (col > 0) lp.leftMargin = Ui.dp(context, 10f)
                row.addView(button, lp)
            }
            optionGrid.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun choose(label: String) {
        if (passed) return
        when (phase) {
            Phase.COUNTRY -> {
                if (label == question.country) {
                    phase = Phase.CAPITAL
                    promptText.text = question.capitalPrompt
                    feedback.setTextColor(Ui.OK)
                    feedback.text = "정답! ${question.country} — 이제 수도를 골라 보세요"
                    showOptions()
                } else {
                    feedback.setTextColor(Ui.DANGER)
                    feedback.text = "아쉬워요. 다시 골라 보세요"
                }
            }
            Phase.CAPITAL -> {
                if (label == question.capital) {
                    passed = true
                    feedback.setTextColor(Ui.OK)
                    feedback.text = "정답! ${question.country} · ${question.capital}"
                    promptText.text = "정답! ${question.country} · ${question.capital}"
                    disableOptions()
                    onPassed(1.0)
                } else {
                    feedback.setTextColor(Ui.DANGER)
                    feedback.text = "아쉬워요. 다시 골라 보세요"
                }
            }
        }
    }

    private fun disableOptions() {
        for (r in 0 until optionGrid.childCount) {
            val row = optionGrid.getChildAt(r) as? LinearLayout ?: continue
            for (c in 0 until row.childCount) {
                row.getChildAt(c).isEnabled = false
            }
        }
    }
}
