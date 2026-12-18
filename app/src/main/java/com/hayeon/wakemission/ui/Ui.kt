package com.hayeon.wakemission.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** 화면을 코드로 그릴 때 쓰는 공통 스타일 도구. */
object Ui {

    const val BG = 0xFF0E1116.toInt()
    const val CARD = 0xFF1B2130.toInt()
    const val CARD2 = 0xFF232B3B.toInt()
    const val ACCENT = 0xFFFFC857.toInt()
    const val TEXT = 0xFFF2F4F8.toInt()
    const val MUTED = 0xFF9AA4B2.toInt()
    const val DANGER = 0xFFE5484D.toInt()
    const val OK = 0xFF3FBF7F.toInt()

    fun dp(context: Context, v: Float): Int =
        (v * context.resources.displayMetrics.density + 0.5f).toInt()

    fun rounded(color: Int, radiusDp: Float, context: Context, strokeColor: Int? = null, strokeDp: Float = 0f): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (strokeColor != null) setStroke(dp(context, strokeDp).coerceAtLeast(1), strokeColor)
        }

    fun text(
        context: Context,
        value: CharSequence,
        sizeSp: Float = 15f,
        color: Int = TEXT,
        bold: Boolean = false,
        gravity: Int = Gravity.START
    ): TextView = TextView(context).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        this.gravity = gravity
        setLineSpacing(0f, 1.15f)
    }

    fun chip(
        context: Context,
        label: String,
        selected: Boolean,
        sizeSp: Float = 14f,
        paddingH: Float = 10f,
        onClick: () -> Unit
    ): TextView = text(
        context,
        label,
        sizeSp = sizeSp,
        color = if (selected) Color.BLACK else TEXT,
        bold = selected
    ).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        setPadding(dp(context, paddingH), dp(context, 9f), dp(context, paddingH), dp(context, 9f))
        background = if (selected) {
            rounded(ACCENT, 20f, context)
        } else {
            rounded(CARD2, 20f, context, strokeColor = 0xFF323C4E.toInt(), strokeDp = 1f)
        }
        isClickable = true
        setOnClickListener { onClick() }
    }

    fun actionButton(
        context: Context,
        label: String,
        filled: Boolean = false,
        color: Int = ACCENT,
        textColor: Int = if (filled) Color.BLACK else TEXT,
        sizeSp: Float = 16f,
        paddingH: Float = 18f,
        paddingV: Float = 14f,
        onClick: () -> Unit
    ): TextView = text(context, label, sizeSp = sizeSp, color = textColor, bold = true).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        setPadding(dp(context, paddingH), dp(context, paddingV), dp(context, paddingH), dp(context, paddingV))
        background = if (filled) rounded(color, 14f, context) else
            rounded(Color.TRANSPARENT, 14f, context, strokeColor = 0xFF3A4558.toInt(), strokeDp = 1.5f)
        isClickable = true
        setOnClickListener { onClick() }
        isFocusable = true
    }

    fun card(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 16f), dp(context, 14f), dp(context, 16f), dp(context, 14f))
        background = rounded(CARD, 18f, context)
    }

    fun spacing(context: Context, dpValue: Float): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(context, dpValue))
    }

    fun horizontal(context: Context, gravity: Int = Gravity.CENTER_VERTICAL): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            this.gravity = gravity
        }
}
