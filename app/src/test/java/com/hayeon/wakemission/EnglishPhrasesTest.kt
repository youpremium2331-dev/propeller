package com.hayeon.wakemission

import com.hayeon.wakemission.mission.EnglishPhrases
import com.hayeon.wakemission.model.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 영어 문장 말하기 미션의 문장 목록·유사도 채점 테스트(순수 JVM).
 * v0.2.0 은 짧고 쉬운 혀꼬임 문장 6개만 쓴다.
 */
class EnglishPhrasesTest {

    private val required = listOf(
        "Toy boat",
        "Red lorry, yellow lorry",
        "Fresh fried fish",
        "Black bug's blood",
        "Fuzzy Wuzzy was a bear",
        "Six sticky skeletons"
    )

    @Test
    fun `쉬운 문장 6개만 쓴다`() {
        assertEquals(required.toSet(), EnglishPhrases.easy.toSet())
        assertEquals(6, EnglishPhrases.easy.size)
        for (difficulty in Difficulty.entries) {
            assertEquals("난이도와 상관없이 같은 문장 목록", required.toSet(), EnglishPhrases.pool(difficulty).toSet())
        }
    }

    @Test
    fun `모든 문장은 짧다`() {
        for (phrase in EnglishPhrases.easy) {
            assertTrue("문장이 길지 않아야 한다: $phrase", phrase.length <= 30)
            assertTrue("낱말 수 5개 이하: $phrase", phrase.split(' ').size <= 5)
        }
    }

    @Test
    fun `문장마다 한국어 뜻이 있다`() {
        for (phrase in EnglishPhrases.easy) {
            assertTrue("뜻: $phrase", !EnglishPhrases.hints[phrase].isNullOrBlank())
        }
    }

    @Test
    fun `난이도가 올라가면 통과 기준도 올라간다`() {
        assertTrue(EnglishPhrases.threshold(Difficulty.EASY) < EnglishPhrases.threshold(Difficulty.NORMAL))
        assertTrue(EnglishPhrases.threshold(Difficulty.NORMAL) < EnglishPhrases.threshold(Difficulty.HARD))
    }

    @Test
    fun `똑같이 읽으면 만점`() {
        for (phrase in EnglishPhrases.easy) {
            assertEquals("$phrase", 1.0, EnglishPhrases.score(phrase, phrase), 0.0001)
            assertEquals("$phrase 소문자", 1.0, EnglishPhrases.score(phrase, phrase.lowercase()), 0.0001)
            assertTrue("$phrase 통과", EnglishPhrases.passes(phrase, listOf(phrase), Difficulty.HARD))
        }
    }

    @Test
    fun `구두점과 아포스트로피는 무시한다`() {
        assertEquals("black bugs blood", EnglishPhrases.normalize("Black bug's blood"))
        assertEquals(1.0, EnglishPhrases.score("Black bug's blood", "black bugs blood"), 0.0001)
        assertEquals(1.0, EnglishPhrases.score("Toy boat", "Toy boat!"), 0.0001)
        assertEquals(1.0, EnglishPhrases.score("Red lorry, yellow lorry", "red lorry yellow lorry"), 0.0001)
    }

    @Test
    fun `조금 틀려도 통과한다`() {
        val score = EnglishPhrases.score("Toy boat", "toy bot")
        assertTrue("한 글자 오차는 높은 점수: $score", score >= 0.85)
        assertTrue(EnglishPhrases.passes("Toy boat", listOf("toy bot"), Difficulty.EASY))

        val fuzzy = EnglishPhrases.score("Fuzzy Wuzzy was a bear", "fuzzy wuzzy was a bear")
        assertEquals(1.0, fuzzy, 0.0001)
    }

    @Test
    fun `전혀 다른 말은 통과하지 못한다`() {
        val score = EnglishPhrases.score("Toy boat", "hello there")
        assertTrue("다른 문장은 낮은 점수: $score", score < 0.35)
        assertFalse(EnglishPhrases.passes("Toy boat", listOf("hello there"), Difficulty.EASY))
        assertFalse(EnglishPhrases.passes("Six sticky skeletons", listOf("good morning"), Difficulty.EASY))
    }

    @Test
    fun `후보 중 가장 좋은 점수를 쓴다`() {
        val candidates = listOf("good morning", "six sticky skeleton", "thank you")
        val best = EnglishPhrases.bestScore("Six sticky skeletons", candidates)
        assertTrue("best=$best", best >= EnglishPhrases.threshold(Difficulty.NORMAL))
        assertTrue(EnglishPhrases.passes("Six sticky skeletons", candidates, Difficulty.NORMAL))
    }

    @Test
    fun `퍼센트 표시`() {
        assertEquals(100, EnglishPhrases.percent(1.0))
        assertEquals(87, EnglishPhrases.percent(0.876))
        assertEquals(0, EnglishPhrases.percent(0.0))
        assertEquals(100, EnglishPhrases.percent(1.4))
    }

    @Test
    fun `다른 문장 고르기는 지금 문장과 다르다`() {
        val random = Random(20261218)
        var current = "Toy boat"
        repeat(20) {
            val next = EnglishPhrases.nextDifferent(current, Difficulty.EASY, random)
            assertTrue("같은 문장이 반복되지 않는다", next != current)
            assertTrue("목록 안 문장", next in EnglishPhrases.easy)
            current = next
        }
    }

    @Test
    fun `빈 입력은 0점`() {
        assertEquals(0.0, EnglishPhrases.score("Toy boat", ""), 0.0001)
        assertEquals(0.0, EnglishPhrases.score("", "toy boat"), 0.0001)
        assertEquals(0.0, EnglishPhrases.bestScore("Toy boat", emptyList()), 0.0001)
    }
}
