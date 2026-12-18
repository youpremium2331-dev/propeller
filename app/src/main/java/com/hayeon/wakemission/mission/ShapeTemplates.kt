package com.hayeon.wakemission.mission

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 정규화 좌표(0..1) 위의 한 점. y 는 아래로 증가. */
data class Pt(val x: Float, val y: Float)

/** 그림 미션의 정답 템플릿. 여러 개의 폴리라인으로 이뤄진다. */
data class ShapeTemplate(
    val key: String,
    val label: String,
    val polylines: List<List<Pt>>
)

/**
 * v0.1.0 손그림 판정용 임시 템플릿 8종.
 * 모두 앱 안에 하드코딩된 손으로 만든 자산이다(외부 데이터 아님).
 */
object ShapeTemplates {

    private fun polygon(points: List<Pt>): List<Pt> = points + points.first()

    private fun circle(cx: Float, cy: Float, r: Float, steps: Int = 40): List<Pt> =
        polygon((0 until steps).map { i ->
            val a = 2.0 * PI * i / steps
            Pt((cx + r * cos(a)).toFloat(), (cy + r * sin(a)).toFloat())
        })

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, steps: Int = 44): List<Pt> =
        polygon((0 until steps).map { i ->
            val a = 2.0 * PI * i / steps
            Pt((cx + rx * cos(a)).toFloat(), (cy + ry * sin(a)).toFloat())
        })

    private fun star(): List<Pt> =
        polygon((0 until 10).map { i ->
            val r = if (i % 2 == 0) 0.48f else 0.20f
            val a = -PI / 2 + i * PI / 5.0
            Pt((0.5 + r * cos(a)).toFloat(), (0.5 + r * sin(a)).toFloat())
        })

    /** 하트 곡선(파라메트릭)을 0..1 상자에 맞춘다. */
    private fun heart(): List<Pt> {
        val raw = (0..60).map { i ->
            val t = 2.0 * PI * i / 60.0
            val x = 16.0 * sin(t) * sin(t) * sin(t)
            val y = -(13.0 * cos(t) - 5.0 * cos(2 * t) - 2.0 * cos(3 * t) - cos(4 * t))
            Pt(x.toFloat(), y.toFloat())
        }
        val minX = raw.minOf { it.x }
        val maxX = raw.maxOf { it.x }
        val minY = raw.minOf { it.y }
        val maxY = raw.maxOf { it.y }
        val w = (maxX - minX).coerceAtLeast(1e-4f)
        val h = (maxY - minY).coerceAtLeast(1e-4f)
        return raw.map { Pt((it.x - minX) / w, (it.y - minY) / h) }
    }

    private val allTemplates: List<ShapeTemplate> by lazy {
        listOf(
            ShapeTemplate("star", "별", listOf(star())),
            ShapeTemplate("heart", "하트", listOf(heart())),
            ShapeTemplate("circle", "원", listOf(circle(0.5f, 0.5f, 0.46f))),
            ShapeTemplate(
                "triangle", "세모",
                listOf(polygon(listOf(Pt(0.5f, 0.06f), Pt(0.94f, 0.92f), Pt(0.06f, 0.92f))))
            ),
            ShapeTemplate(
                "square", "네모",
                listOf(
                    polygon(
                        listOf(Pt(0.08f, 0.08f), Pt(0.92f, 0.08f), Pt(0.92f, 0.92f), Pt(0.08f, 0.92f))
                    )
                )
            ),
            ShapeTemplate(
                "arrow", "화살표",
                listOf(
                    polygon(
                        listOf(
                            Pt(0.42f, 0.95f), Pt(0.58f, 0.95f), Pt(0.58f, 0.45f),
                            Pt(0.82f, 0.45f), Pt(0.5f, 0.06f), Pt(0.18f, 0.45f),
                            Pt(0.42f, 0.45f)
                        )
                    )
                )
            ),
            ShapeTemplate(
                "house", "집",
                listOf(
                    polygon(
                        listOf(
                            Pt(0.5f, 0.05f), Pt(0.95f, 0.4f), Pt(0.95f, 0.95f),
                            Pt(0.05f, 0.95f), Pt(0.05f, 0.4f)
                        )
                    ),
                    polygon(
                        listOf(Pt(0.38f, 0.95f), Pt(0.38f, 0.64f), Pt(0.62f, 0.64f), Pt(0.62f, 0.95f))
                    )
                )
            ),
            ShapeTemplate(
                "duck", "오리",
                listOf(
                    ellipse(0.44f, 0.62f, 0.36f, 0.22f),
                    circle(0.76f, 0.28f, 0.15f),
                    polygon(listOf(Pt(0.89f, 0.26f), Pt(0.99f, 0.31f), Pt(0.89f, 0.36f))),
                    polygon(listOf(Pt(0.09f, 0.6f), Pt(0.01f, 0.42f), Pt(0.16f, 0.5f)))
                )
            )
        )
    }

    /**
     * 템플릿도 자기 외곽 상자를 0..1 로 꽉 채우게 맞춘다.
     * 사용자 그림을 외곽 상자 기준으로 정규화하는 것과 같은 기준을 쓰기 위함이다.
     */
    private fun normalize(template: ShapeTemplate): ShapeTemplate {
        val points = template.polylines.flatten()
        if (points.isEmpty()) return template
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        val w = (maxX - minX).coerceAtLeast(1e-4f)
        val h = (maxY - minY).coerceAtLeast(1e-4f)
        return template.copy(
            polylines = template.polylines.map { line ->
                line.map { Pt((it.x - minX) / w, (it.y - minY) / h) }
            }
        )
    }

    val all: List<ShapeTemplate> by lazy { allTemplates.map { normalize(it) } }

    fun byKey(key: String?): ShapeTemplate =
        all.firstOrNull { it.key == key } ?: all.first()

    fun random(random: kotlin.random.Random, avoidKey: String? = null): ShapeTemplate {
        val pool = all.filter { it.key != avoidKey }.ifEmpty { all }
        return pool.random(random)
    }
}
