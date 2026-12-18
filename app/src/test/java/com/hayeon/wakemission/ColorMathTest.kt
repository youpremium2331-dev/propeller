package com.hayeon.wakemission

import com.hayeon.wakemission.mission.ColorMath
import com.hayeon.wakemission.mission.ColorPalette
import com.hayeon.wakemission.model.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 색 판정(Lab ΔE) 단위 테스트. */
class ColorMathTest {

    @Test
    fun `흰색과 검정의 Lab 값`() {
        val white = ColorMath.labFromSrgb(1.0, 1.0, 1.0)
        assertEquals(100.0, white[0], 0.2)
        assertEquals(0.0, white[1], 0.2)
        assertEquals(0.0, white[2], 0.2)

        val black = ColorMath.labFromSrgb(0.0, 0.0, 0.0)
        assertEquals(0.0, black[0], 0.2)
    }

    @Test
    fun `빨강의 Lab 값은 표준값과 가깝다`() {
        val red = ColorMath.labFromSrgb(1.0, 0.0, 0.0)
        assertEquals(53.24, red[0], 0.5)
        assertEquals(80.09, red[1], 0.8)
        assertEquals(67.20, red[2], 0.8)
    }

    @Test
    fun `같은 색의 색차는 0`() {
        val c = ColorPalette.all.first().lab
        assertEquals(0.0, ColorMath.deltaE76(c, c), 1e-9)
    }

    @Test
    fun `다른 색은 색차가 크다`() {
        val red = ColorMath.labFromSrgb(1.0, 0.0, 0.0)
        val blue = ColorMath.labFromSrgb(0.0, 0.0, 1.0)
        assertTrue(ColorMath.deltaE76(red, blue) > 50.0)
    }

    @Test
    fun `팔레트 12색은 서로 충분히 떨어져 있다`() {
        val colors = ColorPalette.all
        assertEquals(12, colors.size)
        for (i in colors.indices) {
            for (j in i + 1 until colors.size) {
                val de = ColorMath.deltaE76(colors[i].lab, colors[j].lab)
                assertTrue("${colors[i].name} vs ${colors[j].name} ΔE=$de", de > 15.0)
            }
        }
    }

    @Test
    fun `일치율 표시값 범위`() {
        assertEquals(100, ColorMath.matchPercent(0.0))
        assertEquals(0, ColorMath.matchPercent(60.0))
        val p1 = ColorMath.matchPercent(5.0)
        val p2 = ColorMath.matchPercent(20.0)
        assertTrue(p1 > p2)
    }

    @Test
    fun `같은 색을 비추면 통과`() {
        val target = ColorPalette.byHex("#E5484D").lab
        val verdict = ColorMath.judge(target, target, Difficulty.HARD.deltaEThreshold, true)
        assertTrue(verdict.passed)
        assertEquals(0.0, verdict.deltaE, 1e-6)
    }

    @Test
    fun `확실히 난이도는 조금만 달라도 통과하지 못한다`() {
        val target = ColorPalette.byHex("#E5484D").lab
        val close = doubleArrayOf(target[0], target[1] + 12.0, target[2])
        val hard = ColorMath.judge(close, target, Difficulty.HARD.deltaEThreshold, true)
        val easy = ColorMath.judge(close, target, Difficulty.EASY.deltaEThreshold, false)
        assertFalse(hard.passed)
        assertTrue(easy.passed)
    }

    @Test
    fun `너무 어두운 화면은 밝기 문제로 거부`() {
        val target = ColorPalette.byHex("#2F6FE0").lab
        val dark = ColorMath.labFromSrgb(0.02, 0.02, 0.02)
        val verdict = ColorMath.judge(dark, target, Difficulty.EASY.deltaEThreshold, false)
        assertFalse(verdict.passed)
        assertTrue(verdict.message.contains("어두"))
        assertNotNull(ColorMath.brightnessProblem(dark))
    }

    @Test
    fun `회색은 채도 조건에서 걸린다`() {
        val target = ColorPalette.byHex("#8FD14F").lab
        val gray = ColorMath.labFromSrgb(0.55, 0.55, 0.55)
        val verdict = ColorMath.judge(gray, target, Difficulty.EASY.deltaEThreshold, true)
        assertFalse(verdict.passed)
        assertTrue(verdict.message.contains("흐려"))
    }

    @Test
    fun `난이도별 색차 기준값`() {
        assertEquals(22.0, Difficulty.EASY.deltaEThreshold, 1e-9)
        assertEquals(14.0, Difficulty.NORMAL.deltaEThreshold, 1e-9)
        assertEquals(9.0, Difficulty.HARD.deltaEThreshold, 1e-9)
    }
}
