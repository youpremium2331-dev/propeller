package com.hayeon.wakemission.mission

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.ui.Ui

/**
 * 그림 그리기 미션 화면. 정답 윤곽은 보여주지 않고 이름만 크게 보여 준다.
 * 되돌리기/전체 지우기 제공, 판정은 [ShapeMatch] (순수 계산).
 */
class DrawingMissionView(
    context: Context,
    private val difficulty: Difficulty,
    private val shapeKey: String,
    private val reason: String? = null,
    private val onPassed: (Double) -> Unit
) : LinearLayout(context) {

    private val canvasView = StrokeCanvas(context)
    private val feedback: TextView
    private var passed = false

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(context, 16f), Ui.dp(context, 8f), Ui.dp(context, 16f), Ui.dp(context, 16f))
        setBackgroundColor(Color.TRANSPARENT)

        if (reason != null) {
            addView(
                Ui.text(context, "⚠ $reason", 13f, Ui.ACCENT).apply {
                    setPadding(0, 0, 0, Ui.dp(context, 6f))
                }
            )
        }

        addView(
            Ui.text(context, "이 모양을 손가락으로 그려 주세요", 15f, Ui.MUTED)
        )
        val template = ShapeTemplates.byKey(shapeKey)
        addView(
            Ui.text(context, template.label, 36f, Ui.TEXT, bold = true, gravity = Gravity.CENTER).apply {
                setPadding(0, Ui.dp(context, 2f), 0, Ui.dp(context, 10f))
            }.also {
                it.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 68f)
                )
            }
        )

        canvasView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { topMargin = Ui.dp(context, 4f); bottomMargin = Ui.dp(context, 10f) }
        addView(canvasView)

        feedback = Ui.text(context, "획이 끊겨도 괜찮아요. 크게 그려 보세요", 13f, Ui.MUTED)
        addView(feedback)

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.dp(context, 10f) }

        val undo = Ui.actionButton(context, "되돌리기", filled = false, sizeSp = 14f, paddingH = 8f) {
            canvasView.undo()
            feedback.text = "마지막 획을 지웠어요"
        }
        val clear = Ui.actionButton(context, "모두 지우기", filled = false, sizeSp = 14f, paddingH = 8f) {
            canvasView.clear()
            feedback.text = "다시 그려 보세요"
        }
        val confirm = Ui.actionButton(context, "확인", filled = true, sizeSp = 15f, paddingH = 8f) { judge() }

        listOf(undo, clear, confirm).forEachIndexed { index, v ->
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (index > 0) lp.leftMargin = Ui.dp(context, 8f)
            v.layoutParams = lp
            row.addView(v)
        }
        addView(row)
    }

    private fun judge() {
        if (passed) return
        val strokes = canvasView.pointsSnapshot()
        val threshold = difficulty.iouThreshold
        if (ShapeMatch.isTooSmall(strokes, canvasView.width.toFloat(), canvasView.height.toFloat())) {
            feedback.text = "그림이 너무 작아요. 화면 가득 크게 그려 주세요"
            feedback.setTextColor(Ui.DANGER)
            return
        }
        val score = ShapeMatch.score(strokes, ShapeTemplates.byKey(shapeKey))
        if (score >= threshold) {
            passed = true
            feedback.setTextColor(Ui.OK)
            feedback.text = ShapeMatch.feedback(score, threshold)
            canvasView.isEnabled = false
            onPassed(score)
        } else {
            feedback.setTextColor(Ui.DANGER)
            feedback.text = ShapeMatch.feedback(score, threshold)
            canvasView.invalidate()
        }
    }

    /** 손그림 캔버스. 점을 그대로 모아 두었다가 판정에 넘긴다. */
    private class StrokeCanvas(context: Context) : View(context) {

        private val strokes = mutableListOf<MutableList<Pt>>()
        private var current: MutableList<Pt>? = null

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = Ui.dp(context, 5f).toFloat()
            color = 0xFF10151F.toInt()
        }
        private val grid = Paint().apply {
            color = 0xFFE3E7EF.toInt()
            strokeWidth = 1f
        }
        private val bg = Paint().apply { color = 0xFFFFFFFF.toInt() }
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.dp(context, 2f).toFloat()
            color = 0xFF3A4558.toInt()
        }

        init {
            setBackgroundColor(Color.TRANSPARENT)
        }

        fun pointsSnapshot(): List<List<Pt>> = strokes.filter { it.isNotEmpty() }.map { it.toList() }

        fun undo() {
            if (strokes.isNotEmpty()) strokes.removeAt(strokes.size - 1)
            invalidate()
        }

        fun clear() {
            strokes.clear()
            current = null
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 24f, 24f, bg)
            val step = width / 6f
            var x = step
            while (x < width) {
                canvas.drawLine(x, 0f, x, height.toFloat(), grid)
                x += step
            }
            var y = step
            while (y < height) {
                canvas.drawLine(0f, y, width.toFloat(), y, grid)
                y += step
            }
            canvas.drawRoundRect(1f, 1f, width - 1f, height - 1f, 24f, 24f, border)

            for (stroke in strokes) {
                if (stroke.size == 1) {
                    canvas.drawCircle(stroke[0].x, stroke[0].y, paint.strokeWidth / 2f, paint)
                    continue
                }
                val path = Path()
                path.moveTo(stroke[0].x, stroke[0].y)
                for (i in 1 until stroke.size) path.lineTo(stroke[i].x, stroke[i].y)
                canvas.drawPath(path, paint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!isEnabled) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    current = mutableListOf<Pt>().also { it.add(Pt(event.x, event.y)); strokes.add(it) }
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val stroke = current ?: return true
                    // 너무 촘촘한 점은 버려 계산을 가볍게 유지한다.
                    val last = stroke.lastOrNull()
                    if (last == null || Math.hypot((event.x - last.x).toDouble(), (event.y - last.y).toDouble()) > 2.0) {
                        stroke.add(Pt(event.x, event.y))
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    current = null
                    invalidate()
                    return true
                }
            }
            return true
        }

        @Suppress("unused")
        private fun boldTypeface(): Typeface = Typeface.DEFAULT_BOLD
    }
}
