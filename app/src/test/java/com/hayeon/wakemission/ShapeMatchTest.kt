package com.hayeon.wakemission

import com.hayeon.wakemission.mission.Pt
import com.hayeon.wakemission.mission.ShapeMatch
import com.hayeon.wakemission.mission.ShapeTemplate
import com.hayeon.wakemission.mission.ShapeTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 그림 판정(IoU) 단위 테스트.
 * 샌드박스에 손가락도 카메라도 없으므로, 템플릿을 그대로 그린 획 + 흔들림/크기 변화로 검증한다.
 */
class ShapeMatchTest {

    private fun draw(
        template: ShapeTemplate,
        size: Float = 400f,
        jitter: Float = 2.5f,
        seed: Int = 7,
        grounded: Boolean = false
    ): List<List<Pt>> {
        val rnd = Random(seed)
        return template.polylines.map { line ->
            line.map { p ->
                val jx = if (grounded) 0f else (rnd.nextFloat() - 0.5f) * jitter
                val jy = if (grounded) 0f else (rnd.nextFloat() - 0.5f) * jitter
                Pt(p.x * size + jx, p.y * size + jy)
            }
        }
    }

    @Test
    fun `템플릿을 그대로 그리면 거의 완벽한 점수`() {
        for (template in ShapeTemplates.all) {
            val score = ShapeMatch.score(draw(template, grounded = true), template)
            assertEquals("${template.label} 자기 일치", 1.0, score, 0.08)
        }
    }

    @Test
    fun `손떨림과 크기가 달라도 통과 기준을 넘는다`() {
        for (template in ShapeTemplates.all) {
            val score = ShapeMatch.score(draw(template, size = 240f, jitter = 6f, seed = 11), template)
            assertTrue("${template.label} 점수=${score}", score >= 0.60)
        }
    }

    @Test
    fun `빈 캔버스는 0점`() {
        assertEquals(0.0, ShapeMatch.score(emptyList(), ShapeTemplates.byKey("star")), 0.0001)
        assertEquals(0.0, ShapeMatch.score(listOf(listOf(Pt(10f, 10f))), ShapeTemplates.byKey("star")), 0.0001)
    }

    @Test
    fun `가로줄·지그재그 낙서는 확실히 기준에서 탈락한다`() {
        val scribble = (0..6).map { i ->
            listOf(Pt(0f, i * 24f), Pt(320f, i * 24f))
        }
        val zigzag = listOf((0..12).map { i -> Pt(if (i % 2 == 0) 10f else 300f, i * 20f) })
        val starScore = ShapeMatch.score(scribble, ShapeTemplates.byKey("star"))
        val zigScore = ShapeMatch.score(zigzag, ShapeTemplates.byKey("star"))
        // 알려진 한계: 촘촘히 채운 낙서는 쉬움(0.40) 기준을 넘길 수 있다.
        assertTrue("가로줄=$starScore", starScore < 0.60)
        assertTrue("지그재그=$zigScore", zigScore < 0.60)
    }

    @Test
    fun `살짝 기울여 그린 별도 인정된다`() {
        val star = ShapeTemplates.byKey("star")
        val tilted = ShapeMatch.rotate(draw(star, 300f, 2f, 6), 14.0)
        assertTrue(ShapeMatch.score(tilted, star) >= 0.60)
    }

    @Test
    fun `획을 따로따로 그려도 인정된다`() {
        val star = ShapeTemplates.byKey("star")
        val points = draw(star, 300f, 0f, 4).first()
        val separate = (0 until points.size - 1).map {
            listOf(points[it], points[(it + 1) % points.size])
        }
        assertTrue(ShapeMatch.score(separate, star) >= 0.60)
    }

    @Test
    fun `세모와 네모는 서로 구분된다`() {
        val triangle = ShapeTemplates.byKey("triangle")
        val square = ShapeTemplates.byKey("square")
        val triangleScore = ShapeMatch.score(draw(triangle), square)
        assertTrue("세모 획 vs 네모 템플릿=$triangleScore", triangleScore < 0.60)
    }

    @Test
    fun `난이도별 기준값은 계획서와 같다`() {
        assertEquals(0.40, com.hayeon.wakemission.model.Difficulty.EASY.iouThreshold, 1e-9)
        assertEquals(0.50, com.hayeon.wakemission.model.Difficulty.NORMAL.iouThreshold, 1e-9)
        assertEquals(0.60, com.hayeon.wakemission.model.Difficulty.HARD.iouThreshold, 1e-9)
    }

    @Test
    fun `아주 작은 그림은 판정 전에 걸러진다`() {
        val tiny = listOf(listOf(Pt(100f, 100f), Pt(110f, 112f)))
        assertTrue(ShapeMatch.isTooSmall(tiny, 1000f, 1000f))
        val normal = listOf(listOf(Pt(100f, 100f), Pt(600f, 600f)))
        assertTrue(!ShapeMatch.isTooSmall(normal, 1000f, 1000f))
    }
}
