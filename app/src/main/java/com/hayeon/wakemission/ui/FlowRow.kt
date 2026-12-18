package com.hayeon.wakemission.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import kotlin.math.max

/**
 * 자식 뷰를 줄바꿈해 배치하는 아주 작은 레이아웃.
 * 요일·간격·난이도 칩이 좁은 화면에서 잘리지 않게 쓰려고 직접 만들었다(외부 의존성 없음).
 */
class FlowRow(context: Context) : ViewGroup(context) {

    private val hGap = Ui.dp(context, 5f)
    private val vGap = Ui.dp(context, 8f)

    init {
        setPadding(0, 0, 0, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthSize = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(1)
        var lineWidth = 0
        var lineHeight = 0
        var total = 0

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue
            measureChild(
                child,
                MeasureSpec.makeMeasureSpec(widthSize, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            val cw = child.measuredWidth
            val ch = child.measuredHeight
            if (lineWidth > 0 && lineWidth + hGap + cw > widthSize) {
                total += lineHeight + vGap
                lineWidth = 0
                lineHeight = 0
            }
            lineWidth += (if (lineWidth > 0) hGap else 0) + cw
            lineHeight = max(lineHeight, ch)
        }
        total += lineHeight
        setMeasuredDimension(
            widthSize,
            total + paddingTop + paddingBottom
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val widthSize = width
        var x = paddingLeft
        var y = paddingTop
        var lineHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue
            val cw = child.measuredWidth
            val ch = child.measuredHeight
            if (x > paddingLeft && x + cw > widthSize - paddingRight) {
                x = paddingLeft
                y += lineHeight + vGap
                lineHeight = 0
            }
            child.layout(x, y, x + cw, y + ch)
            x += cw + hGap
            lineHeight = max(lineHeight, ch)
        }
    }
}
