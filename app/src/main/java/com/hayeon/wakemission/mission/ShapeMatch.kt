package com.hayeon.wakemission.mission

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 손그림 유사도 판정. Android 그래픽 클래스에 의존하지 않는 순수 계산이라
 * JVM 단위 테스트로 그대로 검증할 수 있다.
 *
 * 1) 사용자 획을 외곽 상자 기준으로 128x128 격자에 정규화해 굵기 3px 로 찍는다.
 * 2) 템플릿도 같은 방식으로 찍는다.
 * 3) 두 마스크의 거리 변환을 구해, 허용 거리(TOLERANCE) 안에 들어오는 픽셀을
 *    교집합으로 보고 IoU(교집합/합집합)를 계산한다.
 */
object ShapeMatch {

    const val GRID = 128
    private const val PAD = 5f
    private const val BRUSH_RADIUS = 2
    const val TOLERANCE = 4

    private val templateMaskCache = HashMap<String, BooleanArray>()

    /** 템플릿 마스크(캐시). */
    fun templateMask(template: ShapeTemplate): BooleanArray =
        templateMaskCache.getOrPut(template.key) {
            val mask = BooleanArray(GRID * GRID)
            for (line in template.polylines) {
                drawPolyline(mask, line.map { Pt(scaleX(it.x), scaleY(it.y)) })
            }
            mask
        }

    private fun scaleX(v: Float): Float = PAD + v.coerceIn(0f, 1f) * (GRID - 2 * PAD)

    private fun scaleY(v: Float): Float = PAD + v.coerceIn(0f, 1f) * (GRID - 2 * PAD)

    /** 사용자 획 목록을 정규화해 마스크로 만든다. 점이 없으면 빈 마스크. */
    fun userMask(strokes: List<List<Pt>>): BooleanArray {
        val mask = BooleanArray(GRID * GRID)
        val points = strokes.flatten()
        if (points.size < 2) return mask

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in points) {
            minX = min(minX, p.x)
            maxX = max(maxX, p.x)
            minY = min(minY, p.y)
            maxY = max(maxY, p.y)
        }
        val w = max(maxX - minX, 1e-3f)
        val h = max(maxY - minY, 1e-3f)
        // 가로·세로를 각각 0..1 로 늘려 템플릿(자기 외곽 상자를 꽉 채운 좌표)과 같은 기준을 쓴다.
        val nx = { x: Float -> (x - minX) / w }
        val ny = { y: Float -> (y - minY) / h }

        for (line in strokes) {
            if (line.size < 2) continue
            drawPolyline(mask, line.map { Pt(scaleX(nx(it.x)), scaleY(ny(it.y))) })
        }
        return mask
    }

    private fun drawPolyline(mask: BooleanArray, line: List<Pt>) {
        for (i in 0 until line.size - 1) {
            val a = line[i]
            val b = line[i + 1]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val dist = sqrt(dx * dx + dy * dy)
            val steps = max(1, (dist * 2).toInt())
            for (s in 0..steps) {
                val t = if (steps == 0) 0f else s.toFloat() / steps
                stamp(mask, a.x + dx * t, a.y + dy * t)
            }
        }
        // 점 하나뿐인 획도 찍어 준다.
        if (line.size == 1) stamp(mask, line[0].x, line[0].y)
    }

    private fun stamp(mask: BooleanArray, cx: Float, cy: Float) {
        val r = BRUSH_RADIUS
        val minX = max(0, (cx - r).toInt())
        val maxX = min(GRID - 1, (cx + r).toInt() + 1)
        val minY = max(0, (cy - r).toInt())
        val maxY = min(GRID - 1, (cy + r).toInt() + 1)
        for (y in minY..maxY) {
            for (x in minX..maxX) {
                val ddx = x - cx
                val ddy = y - cy
                if (ddx * ddx + ddy * ddy <= r * r) mask[y * GRID + x] = true
            }
        }
    }

    /** 이진 마스크의 근사 거리장(체임퍼 3x3). */
    fun distanceField(mask: BooleanArray): FloatArray {
        val d = FloatArray(mask.size) { if (mask[it]) 0f else 1e6f }
        val s = 1.41421356f
        for (y in 0 until GRID) {
            for (x in 0 until GRID) {
                val i = y * GRID + x
                var v = d[i]
                if (x > 0) v = min(v, d[i - 1] + 1f)
                if (y > 0) {
                    v = min(v, d[i - GRID] + 1f)
                    if (x > 0) v = min(v, d[i - GRID - 1] + s)
                    if (x < GRID - 1) v = min(v, d[i - GRID + 1] + s)
                }
                d[i] = v
            }
        }
        for (y in GRID - 1 downTo 0) {
            for (x in GRID - 1 downTo 0) {
                val i = y * GRID + x
                var v = d[i]
                if (x < GRID - 1) v = min(v, d[i + 1] + 1f)
                if (y < GRID - 1) {
                    v = min(v, d[i + GRID] + 1f)
                    if (x < GRID - 1) v = min(v, d[i + GRID + 1] + s)
                    if (x > 0) v = min(v, d[i + GRID - 1] + s)
                }
                d[i] = v
            }
        }
        return d
    }

    /** 사용자 그림과 템플릿의 유사도(0..1). 살짝 기울여 그린 경우도 인정한다. */
    fun score(
        strokes: List<List<Pt>>,
        template: ShapeTemplate,
        tolerance: Int = TOLERANCE,
        rotationSearch: Boolean = true
    ): Double {
        var best = scoreExact(strokes, template, tolerance)
        if (!rotationSearch) return best
        for (deg in ROTATIONS) {
            val s = scoreExact(rotate(strokes, deg), template, tolerance)
            if (s > best) best = s
        }
        return best
    }

    private val ROTATIONS = listOf(-24.0, -16.0, -8.0, 8.0, 16.0, 24.0)

    /** 중심을 기준으로 회전. 좌표계는 이후 정규화에서 다시 맞춰진다. */
    fun rotate(strokes: List<List<Pt>>, degrees: Double): List<List<Pt>> {
        val points = strokes.flatten()
        if (points.isEmpty()) return strokes
        val cx = points.sumOf { it.x.toDouble() } / points.size
        val cy = points.sumOf { it.y.toDouble() } / points.size
        val a = Math.toRadians(degrees)
        val cos = Math.cos(a)
        val sin = Math.sin(a)
        return strokes.map { line ->
            line.map { p ->
                val dx = p.x - cx
                val dy = p.y - cy
                Pt((cx + dx * cos - dy * sin).toFloat(), (cy + dx * sin + dy * cos).toFloat())
            }
        }
    }

    private fun scoreExact(strokes: List<List<Pt>>, template: ShapeTemplate, tolerance: Int): Double {
        val user = userMask(strokes)
        val userCount = user.count { it }
        if (userCount == 0) return 0.0
        val tmpl = templateMask(template)
        val tmplCount = tmpl.count { it }
        if (tmplCount == 0) return 0.0

        val distUser = distanceField(user)
        val distTmpl = distanceField(tmpl)
        val tol = tolerance.toFloat()

        var inter = 0.0
        for (i in user.indices) {
            if (user[i] && distTmpl[i] <= tol) inter += 1.0
        }
        for (i in tmpl.indices) {
            if (tmpl[i] && distUser[i] <= tol) inter += 1.0
        }
        val union = (userCount + tmplCount).toDouble()
        return (inter / union).coerceIn(0.0, 1.0)
    }

    /** 실패 시 한 줄 피드백. */
    fun feedback(score: Double, threshold: Double): String = when {
        score <= 0.0 -> "아직 아무것도 안 그려졌어요"
        score < 0.15 -> "그림이 잘 안 보여요. 화면 가득 크게 그려 주세요"
        score < threshold -> "조금 더 정확하게! (${(score * 100).toInt()}%)"
        else -> "통과! (${(score * 100).toInt()}%)"
    }

    /** 그림이 너무 작게 그려졌는지(외곽 상자가 화면의 12% 미만). */
    fun isTooSmall(strokes: List<List<Pt>>, canvasWidth: Float, canvasHeight: Float): Boolean {
        val points = strokes.flatten()
        if (points.isEmpty()) return true
        val w = abs(points.maxOf { it.x } - points.minOf { it.x })
        val h = abs(points.maxOf { it.y } - points.minOf { it.y })
        return w < canvasWidth * 0.12f && h < canvasHeight * 0.12f
    }
}
