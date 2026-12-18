package com.hayeon.wakemission

import com.hayeon.wakemission.mission.AnswerText
import com.hayeon.wakemission.mission.FlagQuestion
import com.hayeon.wakemission.mission.FlagQuizBank
import com.hayeon.wakemission.model.QuizMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 국기 & 수도 음성 퀴즈 문제 은행·정답 판정 테스트(순수 JVM).
 * - 30개국 목록이 요청한 나라와 정확히 같은지
 * - 나라 이름·수도 이름을 한국어/영어 모두 인정하는지
 * - "프랑스 파리" 한 번에 말해도 둘 다 통과하는지
 * - 짧은 영어 약어(US)가 다른 낱말(Russia) 안에서 우연히 맞지 않는지
 */
class FlagQuizBankTest {

    private val expectedCountries = setOf(
        // 아시아·중동 6
        "일본", "중국", "인도", "태국", "베트남", "터키",
        // 유럽 14
        "프랑스", "영국", "독일", "이탈리아", "스페인", "스위스", "러시아",
        "네덜란드", "벨기에", "그리스", "포르투갈", "오스트리아", "폴란드", "스웨덴",
        // 아메리카 6
        "미국", "캐나다", "멕시코", "브라질", "아르헨티나", "페루",
        // 오세아니아·아프리카 4
        "호주", "뉴질랜드", "이집트", "케냐"
    )

    private fun q(country: String): FlagQuestion =
        FlagQuizBank.questions.first { it.country == country }

    @Test
    fun `국기 퀴즈는 요청한 30개 나라만 쓴다`() {
        assertEquals("국기 문제는 30개", 30, FlagQuizBank.questions.size)
        assertEquals(
            "중복 없이 요청한 나라와 정확히 같다",
            expectedCountries,
            FlagQuizBank.questions.map { it.country }.toSet()
        )
        assertEquals("국가 코드가 모두 다르다", 30, FlagQuizBank.questions.map { it.code }.toSet().size)
        assertEquals("수도 이름도 중복이 없다", 30, FlagQuizBank.questions.map { it.capital }.toSet().size)
        assertTrue("모든 코드는 두 글자 소문자", FlagQuizBank.questions.all { Regex("[a-z]{2}").matches(it.code) })
        assertEquals("코드로 찾기", "프랑스", FlagQuizBank.question("fr")?.country)
    }

    @Test
    fun `30개 나라 모두 한국어 나라 이름을 정답으로 인정한다`() {
        for (question in FlagQuizBank.questions) {
            val match = FlagQuizBank.match(question, listOf(question.country))
            assertTrue("${question.country} 한국어", match.country)
            assertFalse("${question.country} 만으로는 수도를 말한 게 아니다", match.capital)
        }
    }

    @Test
    fun `30개 나라 모두 영어 나라 이름을 정답으로 인정한다`() {
        for (question in FlagQuizBank.questions) {
            val english = question.countryAliases.filter { alias ->
                alias.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' }
            }
            assertTrue("${question.country} 에 영어 표기가 있어야 한다", english.isNotEmpty())
            for (alias in english) {
                assertTrue(
                    "${question.country} 의 영어 답 '$alias' 이 정답이어야 한다",
                    FlagQuizBank.match(question, listOf(alias)).country
                )
                assertTrue(
                    "대문자로 말해도 정답: '${alias.uppercase()}'",
                    FlagQuizBank.match(question, listOf(alias.uppercase())).country
                )
            }
        }
    }

    @Test
    fun `나라 이름의 다른 표기와 영어 약어를 모두 인정한다`() {
        assertTrue("프랑스 / France", FlagQuizBank.match(q("프랑스"), listOf("France")).country)
        assertTrue("튀르키예", FlagQuizBank.match(q("터키"), listOf("튀르키예")).country)
        assertTrue("터키", FlagQuizBank.match(q("터키"), listOf("터키")).country)
        assertTrue("Turkey", FlagQuizBank.match(q("터키"), listOf("Turkey")).country)
        assertTrue("Türkiye", FlagQuizBank.match(q("터키"), listOf("Türkiye")).country)
        assertTrue("미국 / USA", FlagQuizBank.match(q("미국"), listOf("USA")).country)
        assertTrue("미국 / America", FlagQuizBank.match(q("미국"), listOf("America")).country)
        assertTrue("미국 / United States", FlagQuizBank.match(q("미국"), listOf("United States")).country)
        assertTrue("미국 / U.S.", FlagQuizBank.match(q("미국"), listOf("U.S.")).country)
        assertTrue("영국 / UK", FlagQuizBank.match(q("영국"), listOf("UK")).country)
        assertTrue("영국 / Britain", FlagQuizBank.match(q("영국"), listOf("Britain")).country)
        assertTrue("영국 / United Kingdom", FlagQuizBank.match(q("영국"), listOf("United Kingdom")).country)
        assertTrue("영국 / U.K.", FlagQuizBank.match(q("영국"), listOf("U.K.")).country)
    }

    @Test
    fun `30개 나라 모두 한국어와 영어 수도 이름을 정답으로 인정한다`() {
        for (question in FlagQuizBank.questions) {
            val korean = FlagQuizBank.match(question, listOf(question.capital))
            assertTrue("${question.capital} 한국어 수도", korean.capital)
            // '멕시코시티'·'브라질리아' 처럼 수도 이름이 나라 이름을 포함하면 수도만 말해도 나라가 함께 맞는다.
            if (!question.capital.contains(question.country)) {
                assertFalse("${question.capital} 만으로는 나라를 말한 게 아니다", korean.country)
            } else {
                assertTrue("${question.capital} 는 ${question.country} 를 포함한다", korean.both)
            }
            assertTrue(
                "문장 속 답: 정답은 ${question.capital}입니다",
                FlagQuizBank.match(question, listOf("정답은 ${question.capital}입니다")).capital
            )
            val english = question.capitalAliases.filter { alias ->
                alias.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' }
            }
            assertTrue("${question.country} 에 영어 수도 표기가 있어야 한다", english.isNotEmpty())
            for (alias in english) {
                assertTrue(
                    "${question.country} 의 영어 수도 '$alias' 이 정답이어야 한다",
                    FlagQuizBank.match(question, listOf(alias)).capital
                )
            }
        }
    }

    @Test
    fun `프랑스 파리처럼 나라와 수도를 한 번에 말하면 둘 다 통과한다`() {
        val france = q("프랑스")
        val korean = FlagQuizBank.match(france, listOf("프랑스 파리"))
        assertTrue("한국어 나라", korean.country)
        assertTrue("한국어 수도", korean.capital)
        assertTrue("둘 다", korean.both)

        val english = FlagQuizBank.match(france, listOf("France Paris"))
        assertTrue("영어 나라", english.country)
        assertTrue("영어 수도", english.capital)
        assertTrue("영어 둘 다", english.both)

        // 인식 후보가 여러 개여도 그중 하나에 둘 다 있으면 통과한다
        val multi = FlagQuizBank.match(france, listOf("프랑스", "프랑스 파리입니다"))
        assertTrue("후보 여러 개", multi.both)

        assertTrue("일본 도쿄", FlagQuizBank.match(q("일본"), listOf("일본 도쿄")).both)
        assertTrue("미국 워싱턴", FlagQuizBank.match(q("미국"), listOf("미국 워싱턴")).both)
        assertTrue("영국 런던", FlagQuizBank.match(q("영국"), listOf("영국 런던")).both)
    }

    @Test
    fun `한 번에 말해도 틀린 수도는 오답으로 남는다`() {
        val france = q("프랑스")
        val match = FlagQuizBank.match(france, listOf("프랑스 런던"))
        assertTrue("나라만 맞음", match.country)
        assertFalse("수도는 틀림", match.capital)
        assertFalse(match.both)

        val onlyWrong = FlagQuizBank.match(france, listOf("독일 베를린"))
        assertFalse(onlyWrong.country)
        assertFalse(onlyWrong.capital)
    }

    @Test
    fun `틀린 나라와 수도는 오답으로 본다`() {
        assertFalse("미국에 뉴욕", FlagQuizBank.match(q("미국"), listOf("뉴욕")).capital)
        assertFalse("미국에 New York", FlagQuizBank.match(q("미국"), listOf("New York")).capital)
        assertFalse("일본에 오사카", FlagQuizBank.match(q("일본"), listOf("오사카")).capital)
        assertFalse("프랑스에 런던", FlagQuizBank.match(q("프랑스"), listOf("런던")).capital)
        assertFalse("프랑스에 독일", FlagQuizBank.match(q("프랑스"), listOf("독일")).country)
        assertFalse("아무 말", FlagQuizBank.match(q("프랑스"), listOf("잘 모르겠어요")).any)
    }

    @Test
    fun `짧은 영어 약어가 다른 낱말 안에서 우연히 맞지 않는다`() {
        val usa = q("미국")
        assertFalse("US 는 Russia 안에서 맞지 않는다", FlagQuizBank.match(usa, listOf("Russia")).country)
        assertFalse("US 는 Russia 안에서 맞지 않는다(소문자)", FlagQuizBank.match(usa, listOf("russia")).country)
        assertFalse("US 는 because 안에서 맞지 않는다", FlagQuizBank.match(usa, listOf("because")).country)
        assertTrue("US 단독은 맞다", FlagQuizBank.match(usa, listOf("US")).country)
        assertTrue("Russia 는 러시아", FlagQuizBank.match(q("러시아"), listOf("Russia")).country)

        val uk = q("영국")
        assertFalse("UK 는 Ukraine 안에서 맞지 않는다", FlagQuizBank.match(uk, listOf("Ukraine")).country)
        assertTrue("UK 단독은 맞다", FlagQuizBank.match(uk, listOf("UK")).country)
    }

    @Test
    fun `한 글자 수도 빈은 낱말로 말할 때만 인정한다`() {
        val austria = q("오스트리아")
        assertTrue(FlagQuizBank.match(austria, listOf("빈")).capital)
        assertTrue(FlagQuizBank.match(austria, listOf("정답은 빈 입니다")).capital)
        assertTrue("조사가 붙어도", FlagQuizBank.match(austria, listOf("빈은")).capital)
        assertFalse("빈대", FlagQuizBank.match(austria, listOf("빈대")).capital)
        assertFalse("빈티지", FlagQuizBank.match(austria, listOf("빈티지")).capital)
        assertTrue("비엔나", FlagQuizBank.match(austria, listOf("비엔나")).capital)
        assertTrue("Vienna", FlagQuizBank.match(austria, listOf("Vienna")).capital)
    }

    @Test
    fun `정답 표기 비교는 대소문자와 문장 부호를 무시한다`() {
        assertTrue(AnswerText.matches("Washington D.C.", "washington dc"))
        assertTrue(AnswerText.matches("paris", "Paris"))
        assertTrue(AnswerText.matches("New Delhi", "newdelhi"))
        assertTrue(AnswerText.matches("파리", "정답은 파리입니다"))
        assertEquals("", AnswerText.normalize("  "))
    }

    @Test
    fun `4지선다 보기는 정답 하나와 서로 다른 오답 셋이다`() {
        val random = Random(20261218)
        for (question in FlagQuizBank.questions) {
            val countryChoices = FlagQuizBank.choices(question, capital = false, random = random)
            assertEquals("나라 보기 4개", 4, countryChoices.size)
            assertEquals("중복 없는 보기", 4, countryChoices.toSet().size)
            assertTrue("정답 포함", question.country in countryChoices)

            val capitalChoices = FlagQuizBank.choices(question, capital = true, random = random)
            assertEquals("수도 보기 4개", 4, capitalChoices.toSet().size)
            assertTrue("수도 정답 포함", question.capital in capitalChoices)
            assertFalse("다른 나라 정답이 섞이지 않는다", question.code in capitalChoices)
        }
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기 질문 문장은 모든 나라에서 만들어진다`() {
        for (question in FlagQuizBank.questions) {
            assertEquals(
                "${question.country}의 수도는 어디일까요?",
                question.spokenPrompt
            )
        }
        assertEquals("프랑스의 수도는 어디일까요?", q("프랑스").spokenPrompt)
        assertEquals("일본의 수도는 어디일까요?", q("일본").spokenPrompt)
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기 모드는 30개국 수도만 한국어와 영어로 정답 인정한다`() {
        for (question in FlagQuizBank.questions) {
            assertTrue(
                "${question.country} 한국어 수도",
                FlagQuizBank.matchesSpokenCapital(question, listOf(question.capital))
            )
            assertTrue(
                "${question.country} 문장 속 한국어 수도",
                FlagQuizBank.matchesSpokenCapital(question, listOf("정답은 ${question.capital}입니다"))
            )
            val english = question.capitalAliases.filter { alias ->
                alias.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' }
            }
            assertTrue("${question.country} 에 영어 수도 표기가 있어야 한다", english.isNotEmpty())
            for (alias in english) {
                assertTrue(
                    "${question.country} 의 영어 수도 '$alias' 이 정답이어야 한다",
                    FlagQuizBank.matchesSpokenCapital(question, listOf(alias))
                )
                assertTrue(
                    "대문자로 말해도 정답: '${alias.uppercase()}'",
                    FlagQuizBank.matchesSpokenCapital(question, listOf(alias.uppercase()))
                )
            }
        }

        val france = q("프랑스")
        assertTrue("프랑스 → Paris", FlagQuizBank.matchesSpokenCapital(france, listOf("Paris")))
        assertTrue("프랑스 → 파리", FlagQuizBank.matchesSpokenCapital(france, listOf("파리")))
        assertTrue("프랑스 파리 한 번에", FlagQuizBank.matchesSpokenCapital(france, listOf("프랑스 파리")))
        assertFalse("나라 이름만으로는 수도 정답이 아니다", FlagQuizBank.matchesSpokenCapital(france, listOf("프랑스")))
        assertFalse("틀린 수도", FlagQuizBank.matchesSpokenCapital(france, listOf("런던")))
        assertFalse("틀린 영어 수도", FlagQuizBank.matchesSpokenCapital(france, listOf("London")))
        assertFalse("아무 말", FlagQuizBank.matchesSpokenCapital(france, listOf("잘 모르겠어요")))
    }

    @Test
    fun `퀴즈 모드는 50대 50으로 무작위 선택되고 시드로 재현된다`() {
        val random = Random(20261218)
        val counts = mutableMapOf<QuizMode, Int>()
        repeat(2000) {
            val mode = FlagQuizBank.randomMode(random)
            counts[mode] = (counts[mode] ?: 0) + 1
        }
        val flag = counts[QuizMode.FLAG] ?: 0
        val spoken = counts[QuizMode.SPOKEN_COUNTRY] ?: 0
        assertEquals("두 모드만 나온다", 2000, flag + spoken)
        assertTrue("국기 모드가 한쪽으로 치우치지 않는다: $flag", flag in 850..1150)
        assertTrue("음성 나라 모드가 한쪽으로 치우치지 않는다: $spoken", spoken in 850..1150)

        val a = Random(42)
        val b = Random(42)
        repeat(100) {
            assertEquals("같은 시드는 같은 순서", FlagQuizBank.randomMode(a), FlagQuizBank.randomMode(b))
        }
    }

    @Test
    fun `1단과 최종에 쓸 두 나라는 서로 다르다`() {
        val random = Random(7)
        repeat(100) {
            val (first, second) = FlagQuizBank.pair(random)
            assertTrue("서로 다른 나라", first.code != second.code)
            assertTrue("모두 30개 안", first in FlagQuizBank.questions && second in FlagQuizBank.questions)
        }
        repeat(30) {
            val picked = FlagQuizBank.random(random, excludeCode = "fr")
            assertTrue("제외한 나라는 나오지 않는다", picked.code != "fr")
        }
    }
}
