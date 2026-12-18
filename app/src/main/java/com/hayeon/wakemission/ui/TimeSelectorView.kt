package com.hayeon.wakemission.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 시/분을 고르는 작은 시계 선택기.
 * 기본 TimePicker 의 시계판은 화면을 너무 많이 차지해서 직접 만들었다.
 * 숫자 ±1, 분은 길게 누르면 ±5.
 */
class TimeSelectorView(
    context: Context,
    initialHour: Int,
    initialMinute: Int
) : LinearLayout(context) {

    var hour: Int = initialHour.coerceIn(0, 23)
        private set
    var minute: Int = initialMinute.coerceIn(0, 59)
        private set

    private val hourText = numberText(context, pad(hour))
    private val minuteText = numberText(context, pad(minute))

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 6f))
        background = Ui.rounded(Ui.CARD, 18f, context)

        addView(
            column(
                context, "시", hourText,
                onUp = { shiftHour(1) }, onDown = { shiftHour(-1) },
                onUpLong = { shiftHour(1) }, onDownLong = { shiftHour(-1) }
            )
        )
        addView(
            Ui.text(context, ":", 40f, Ui.MUTED, bold = true, gravity = Gravity.CENTER).apply {
                setPadding(Ui.dp(context, 10f), 0, Ui.dp(context, 10f), Ui.dp(context, 18f))
            }
        )
        addView(
            column(
                context, "분", minuteText,
                onUp = { shiftMinute(1) }, onDown = { shiftMinute(-1) },
                onUpLong = { shiftMinute(5) }, onDownLong = { shiftMinute(-5) }
            )
        )
    }

    private fun pad(value: Int): String = String.format("%02d", value)

    private fun shiftHour(delta: Int) {
        hour = ((hour + delta) % 24 + 24) % 24
        hourText.text = pad(hour)
    }

    private fun shiftMinute(delta: Int) {
        minute = ((minute + delta) % 60 + 60) % 60
        minuteText.text = pad(minute)
    }

    private fun numberText(context: Context, value: String): TextView =
        Ui.text(context, value, 46f, Ui.TEXT, bold = true, gravity = Gravity.CENTER).apply {
            setPadding(0, Ui.dp(context, 2f), 0, Ui.dp(context, 2f))
            minWidth = Ui.dp(context, 92f)
        }

    private fun column(
        context: Context,
        label: String,
        number: TextView,
        onUp: () -> Unit,
        onDown: () -> Unit,
        onUpLong: (() -> Unit)? = null,
        onDownLong: (() -> Unit)? = null
    ): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(context, 10f), Ui.dp(context, 6f), Ui.dp(context, 10f), Ui.dp(context, 6f))
        }
        col.addView(step(context, "▲", onUp, onUpLong))
        col.addView(number)
        col.addView(step(context, "▼", onDown, onDownLong))
        col.addView(
            Ui.text(context, label, 12f, Ui.MUTED, gravity = Gravity.CENTER)
                .apply { setPadding(0, Ui.dp(context, 2f), 0, 0) }
        )
        return col
    }

    private fun step(context: Context, symbol: String, onClick: () -> Unit, onLongClick: (() -> Unit)?): View =
        Ui.text(context, symbol, 22f, Ui.ACCENT, bold = true, gravity = Gravity.CENTER).apply {
            setPadding(Ui.dp(context, 18f), Ui.dp(context, 6f), Ui.dp(context, 18f), Ui.dp(context, 6f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            if (onLongClick != null) {
                setOnLongClickListener {
                    onLongClick()
                    true
                }
            }
        }
}
