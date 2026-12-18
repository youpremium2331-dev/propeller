package com.hayeon.wakemission

import com.hayeon.wakemission.mission.Pt
import com.hayeon.wakemission.mission.ShapeMatch
import com.hayeon.wakemission.mission.ShapeTemplate
import com.hayeon.wakemission.mission.ShapeTemplates
import org.junit.Test
import kotlin.random.Random

/**
 * 판정 점수를 눈으로 확인하기 위한 진단 테스트(항상 통과).
 * 실기기 손그림 대신 합성한 획으로 점수 경향을 확인한다.
 */
class ShapeScoreDiagnosticsTest {

    private fun draw(template: ShapeTemplate, size: Float, jitter: Float, seed: Int): List<List<Pt>> {
        val rnd = Random(seed)
        return template.polylines.map { line ->
            line.map { p ->
                Pt(
                    p.x * size + (rnd.nextFloat() - 0.5f) * jitter,
                    p.y * size + (rnd.nextFloat() - 0.5f) * jitter
                )
            }
        }
    }

    private fun row(label: String, score: Double) {
        println(String.format("%-34s %.3f", label, score))
    }

    @Test
    fun printScores() {
        val star = ShapeTemplates.byKey("star")
        for (t in ShapeTemplates.all) {
            row("${t.label} 정확히", ShapeMatch.score(draw(t, 400f, 0f, 1), t))
            row("${t.label} 흔들림 6px/240", ShapeMatch.score(draw(t, 240f, 6f, 5), t))
            row("${t.label} 흔들림 14px/240", ShapeMatch.score(draw(t, 240f, 14f, 9), t))
        }

        val horizontal = (0..6).map { i -> listOf(Pt(0f, i * 24f), Pt(320f, i * 24f)) }
        row("가로줄 낙서 vs 별", ShapeMatch.score(horizontal, star))
        val zig = listOf(
            (0..12).map { i -> Pt(if (i % 2 == 0) 10f else 300f, i * 20f) }
        )
        row("지그재그 낙서 vs 별", ShapeMatch.score(zig, star))
        val circleScribble = (0..3).map { i ->
            (0..30).map { k ->
                val a = 2 * Math.PI * k / 30.0 + i
                Pt((150 + 120 * Math.cos(a)).toFloat(), (150 + 120 * Math.sin(a)).toFloat())
            }
        }
        row("동심원 낙서 vs 별", ShapeMatch.score(circleScribble, star))
        row("동심원 낙서 vs 원", ShapeMatch.score(circleScribble, ShapeTemplates.byKey("circle")))
        row("별 vs 하트", ShapeMatch.score(draw(star, 300f, 0f, 2), ShapeTemplates.byKey("heart")))
        row("별 vs 화살표", ShapeMatch.score(draw(star, 300f, 0f, 2), ShapeTemplates.byKey("arrow")))

        // 사람이 그리듯: 별을 5개 선으로 따로, 살짝 기울여, 크기 제각각
        val starPoints = draw(star, 300f, 3f, 4).first()
        val separateStrokes = (0 until starPoints.size - 1).map {
            listOf(starPoints[it], starPoints[(it + 1) % starPoints.size])
        }
        row("별 5선 따로 vs 별", ShapeMatch.score(separateStrokes, star))
        val tilted = draw(star, 300f, 3f, 6).map { line ->
            line.map { p ->
                val a = Math.toRadians(14.0)
                Pt(
                    (p.x * Math.cos(a) - p.y * Math.sin(a)).toFloat(),
                    (p.x * Math.sin(a) + p.y * Math.cos(a)).toFloat()
                )
            }
        }
        row("별 14도 기울여 vs 별", ShapeMatch.score(tilted, star))

        val square = ShapeTemplates.byKey("square")
        val sq = draw(square, 300f, 3f, 8).first()
        val fourLines = (0 until 4).map { listOf(sq[it], sq[it + 1]) }
        row("네모 4선 따로 vs 네모", ShapeMatch.score(fourLines, square))
        row("네모 4선 따로 vs 세모", ShapeMatch.score(fourLines, ShapeTemplates.byKey("triangle")))

        val circle = ShapeTemplates.byKey("circle")
        val ellipseLines = listOf(
            (0..40).map { k ->
                val a = 2 * Math.PI * k / 40.0
                Pt((150 + 140 * Math.cos(a)).toFloat(), (150 + 95 * Math.sin(a)).toFloat())
            }
        )
        row("타원 vs 원", ShapeMatch.score(ellipseLines, circle))
    }
}
