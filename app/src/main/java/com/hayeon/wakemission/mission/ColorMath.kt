package com.hayeon.wakemission.mission

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 색 판정 계산. 순수 Kotlin 이라 JVM 단위 테스트로 검증한다.
 * sRGB -> 선형 RGB -> CIE XYZ(D65) -> CIE Lab 변환 후 ΔE(CIE76) 로 비교한다.
 */
object ColorMath {

    const val L_MIN = 15.0
    const val L_MAX = 95.0
    const val MIN_CHROMA = 18.0

    fun srgbToLinear(channel: Double): Double {
        val c = channel.coerceIn(0.0, 1.0)
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun labFromHex(hex: String): DoubleArray {
        val clean = hex.removePrefix("#")
        val r = clean.substring(0, 2).toInt(16) / 255.0
        val g = clean.substring(2, 4).toInt(16) / 255.0
        val b = clean.substring(4, 6).toInt(16) / 255.0
        return labFromSrgb(r, g, b)
    }

    fun labFromSrgb(r: Double, g: Double, b: Double): DoubleArray =
        labFromLinear(srgbToLinear(r), srgbToLinear(g), srgbToLinear(b))

    /** 선형 RGB(0..1) 평균값을 Lab 으로. 카메라 프레임 평균에 그대로 쓴다. */
    fun labFromLinear(r: Double, g: Double, b: Double): DoubleArray {
        val x = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b
        val xn = 0.95047
        val yn = 1.0
        val zn = 1.08883
        val fx = f(x / xn)
        val fy = f(y / yn)
        val fz = f(z / zn)
        return doubleArrayOf(
            116.0 * fy - 16.0,
            500.0 * (fx - fy),
            200.0 * (fy - fz)
        )
    }

    private fun f(t: Double): Double {
        val e = 216.0 / 24389.0
        return if (t > e) cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0
    }

    fun deltaE76(a: DoubleArray, b: DoubleArray): Double {
        val dl = a[0] - b[0]
        val da = a[1] - b[1]
        val db = a[2] - b[2]
        return sqrt(dl * dl + da * da + db * db)
    }

    fun chroma(lab: DoubleArray): Double = sqrt(lab[1] * lab[1] + lab[2] * lab[2])

    /** 화면 표시용 일치율(%). ΔE 0 이면 100, 45 이상이면 0. 표시 전용 값이다. */
    fun matchPercent(deltaE: Double): Int =
        (100.0 * (1.0 - deltaE / 45.0)).coerceIn(0.0, 100.0).toInt()

    /** 밝기가 너무 어둡거나 하얗게 날아간 경우 거부. */
    fun brightnessProblem(lab: DoubleArray): String? = when {
        lab[0] < L_MIN -> "너무 어두워요. 밝은 곳에서 다시 비춰 주세요"
        lab[0] > L_MAX -> "너무 하얘요. 조명을 조금 멀리하고 다시 비춰 주세요"
        else -> null
    }

    /**
     * 최종 판정. 통과 여부와 이유 문구를 돌려준다.
     */
    fun judge(
        measured: DoubleArray,
        target: DoubleArray,
        deltaEThreshold: Double,
        requireSaturation: Boolean
    ): Verdict {
        val brightness = brightnessProblem(measured)
        if (brightness != null) return Verdict(false, Double.MAX_VALUE, brightness)
        val de = deltaE76(measured, target)
        if (requireSaturation && chroma(measured) < MIN_CHROMA) {
            return Verdict(false, de, "색이 너무 흐려요. 더 진한 색을 비춰 주세요")
        }
        return if (de <= deltaEThreshold) {
            Verdict(true, de, "통과! 색차 ΔE ${"%.1f".format(de)}")
        } else {
            Verdict(false, de, "조금 더 비슷한 색이에요. 다시! (ΔE ${"%.1f".format(de)})")
        }
    }

    data class Verdict(val passed: Boolean, val deltaE: Double, val message: String)
}

/** 목표 색 후보 12색. 흰색·검정·회색은 제외한다(임시 팔레트). */
data class TargetColor(val name: String, val hex: String) {
    val lab: DoubleArray get() = ColorMath.labFromHex(hex)
}

object ColorPalette {

    val all: List<TargetColor> = listOf(
        TargetColor("빨강", "#E5484D"),
        TargetColor("주황", "#F76B15"),
        TargetColor("노랑", "#F5D90A"),
        TargetColor("연두", "#8FD14F"),
        TargetColor("초록", "#2E9E5B"),
        TargetColor("청록", "#12A5A0"),
        TargetColor("하늘", "#4CC3F0"),
        TargetColor("파랑", "#2F6FE0"),
        TargetColor("보라", "#7C5CE0"),
        TargetColor("자주", "#B03BC0"),
        TargetColor("분홍", "#F06292"),
        TargetColor("갈색", "#8B5A2B")
    )

    fun byHex(hex: String?): TargetColor =
        all.firstOrNull { it.hex.equals(hex, ignoreCase = true) } ?: all.first()
}
