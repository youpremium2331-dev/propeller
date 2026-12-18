package com.hayeon.wakemission.mission

import com.hayeon.wakemission.model.Difficulty
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * 영어 문장 말하기(English tongue twister) 미션의 문장 은행과 채점.
 *
 * v0.2.0 은 '처음엔 쉬운 단계부터' 라는 요청에 맞춰 짧고 쉬운 혀꼬임 문장 6개만 쓴다.
 * 어려운 긴 문장은 넣지 않았다. 난이도 설정은 문장 종류가 아니라 '통과 기준의 엄격함'만 바꾼다.
 */
object EnglishPhrases {

    /** 쉬운 혀꼬임 문장 6개. 모두 짧고 발음 연습용으로 널리 쓰이는 문장이다. */
    val easy: List<String> = listOf(
        "Toy boat",
        "Red lorry, yellow lorry",
        "Fresh fried fish",
        "Black bug's blood",
        "Fuzzy Wuzzy was a bear",
        "Six sticky skeletons"
    )

    /** 화면·발음 듣기에 쓰는 짧은 안내(문장별 한국어 뜻). */
    val hints: Map<String, String> = mapOf(
        "Toy boat" to "장난감 배",
        "Red lorry, yellow lorry" to "빨간 트럭, 노란 트럭",
        "Fresh fried fish" to "갓 튀긴 생선",
        "Black bug's blood" to "검은 벌레의 피",
        "Fuzzy Wuzzy was a bear" to "복슬복슬 퍼지 우지는 곰이었어요",
        "Six sticky skeletons" to "끈적한 해골 여섯 개"
    )

    /** 난이도별 통과 기준. 문장이 모두 쉬운 만큼 기준만 조금씩 올린다. */
    fun threshold(difficulty: Difficulty): Double = when (difficulty) {
        Difficulty.EASY -> 0.60
        Difficulty.NORMAL -> 0.68
        Difficulty.HARD -> 0.76
    }

    fun pool(difficulty: Difficulty): List<String> = easy

    fun next(difficulty: Difficulty, random: Random): String {
        val pool = pool(difficulty)
        return pool[random.nextInt(pool.size)]
    }

    /** 다음 문장(지금 문장과 다른 것). 문장이 6개뿐이라 순환한다. */
    fun nextDifferent(current: String, difficulty: Difficulty, random: Random): String {
        val pool = pool(difficulty)
        val others = pool.filter { it != current }
        return if (others.isEmpty()) current else others[random.nextInt(others.size)]
    }

    /** 소문자화, 아포스트로피 제거, 구두점 제거, 공백 정리. */
    fun normalize(text: String): String = text
        .lowercase(Locale.US)
        .replace(Regex("[’'`]"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /**
     * 발음 유사도 0.0~1.0.
     * 글자 편집 거리(35%) + 낱말 일치 F1(65%) 로 계산한다.
     * "She sells sea shells" 처럼 띄어쓰기가 달라도, "toy bot" 처럼 한 글자 틀려도 점수가 남는다.
     */
    fun score(expected: String, recognized: String): Double {
        val a = normalize(expected)
        val b = normalize(recognized)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val charSim = levenshteinRatio(a, b)
        val wordSim = wordF1(a.split(' '), b.split(' '))
        return (0.35 * charSim + 0.65 * wordSim).coerceIn(0.0, 1.0)
    }

    /** 인식 후보 중 가장 높은 점수. */
    fun bestScore(expected: String, candidates: List<String>): Double =
        candidates.maxOfOrNull { score(expected, it) } ?: 0.0

    fun passes(expected: String, candidates: List<String>, difficulty: Difficulty): Boolean =
        bestScore(expected, candidates) >= threshold(difficulty)

    /** 0~100 정수 퍼센트(표시용). */
    fun percent(score: Double): Int = (score * 100).toInt().coerceIn(0, 100)

    // ------------------------------------------------------------- 내부 계산

    private fun levenshteinRatio(a: String, b: String): Double {
        if (a == b) return 1.0
        val dist = levenshtein(a, b)
        val longest = max(a.length, b.length)
        if (longest == 0) return 1.0
        return (1.0 - dist.toDouble() / longest).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(
                    min(cur[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    /**
     * 낱말 단위 F1. 낱말 하나가 75% 이상 닮으면 같은 낱말로 센다.
     * 순서는 따지지 않는다(혀꼬임 문장은 같은 낱말이 반복되므로 순서 오차를 봐주는 편이 낫다).
     */
    private fun wordF1(expected: List<String>, recognized: List<String>): Double {
        if (expected.isEmpty() || recognized.isEmpty()) return 0.0
        val used = BooleanArray(recognized.size)
        var matched = 0
        for (word in expected) {
            var bestIdx = -1
            var bestSim = 0.0
            for (j in recognized.indices) {
                if (used[j]) continue
                val sim = levenshteinRatio(word, recognized[j])
                if (sim > bestSim) {
                    bestSim = sim
                    bestIdx = j
                }
            }
            if (bestIdx >= 0 && bestSim >= 0.75) {
                used[bestIdx] = true
                matched++
            }
        }
        if (matched == 0) return 0.0
        val precision = matched.toDouble() / recognized.size
        val recall = matched.toDouble() / expected.size
        return 2 * precision * recall / (precision + recall)
    }
}
