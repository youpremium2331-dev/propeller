package com.hayeon.wakemission

import com.hayeon.wakemission.mission.AnswerText
import com.hayeon.wakemission.mission.CapitalQuestion
import com.hayeon.wakemission.mission.Numbers
import com.hayeon.wakemission.mission.Quiz
import com.hayeon.wakemission.mission.QuizBank
import com.hayeon.wakemission.mission.QuizKind
import com.hayeon.wakemission.model.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 음성 퀴즈 문제 은행·정답 판정 테스트(순수 JVM).
 * - 수도 30개 목록이 요청한 나라와 정확히 같은지
 * - 한국어/영어 수도 답을 모두 정답으로 받는지
 * - 암산 답을 숫자·한글 읽기("51", "오십일", "쉰하나")로 받는지
 */
class QuizBankTest {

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

    @Test
    fun `수도 퀴즈는 요청한 30개 나라만 쓴다`() {
        val pool = QuizBank.capitalPool()
        assertEquals("수도 문제는 30개", 30, pool.size)
        assertEquals("중복 없이 요청한 나라와 정확히 같다", expectedCountries, pool.map { it.country }.toSet())
        assertEquals("수도 이름도 중복이 없다", 30, pool.map { it.capital }.toSet().size)
    }

    @Test
    fun `30개 나라 모두 영어 수도 이름을 정답으로 인정한다`() {
        for (question in QuizBank.capitalPool()) {
            val english = question.aliases.filter { it.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' } && it.any { ch -> ch in 'a'..'z' } }
            assertTrue("${question.country} 에 영어 표기가 있어야 한다", english.isNotEmpty())
            val quiz = quizOf(question)
            for (alias in english) {
                assertTrue(
                    "${question.country} 의 영어 답 '$alias' 이 정답이어야 한다",
                    QuizBank.isCorrect(quiz, listOf(alias))
                )
                assertTrue(
                    "대문자로 말해도 정답: '${alias.uppercase()}'",
                    QuizBank.isCorrect(quiz, listOf(alias.uppercase()))
                )
            }
        }
    }

    @Test
    fun `한국어 수도 답을 정답으로 인정한다`() {
        for (question in QuizBank.capitalPool()) {
            val quiz = quizOf(question)
            assertTrue("${question.capital}", QuizBank.isCorrect(quiz, listOf(question.capital)))
            assertTrue(
                "문장 속 답: 정답은 ${question.capital}입니다",
                QuizBank.isCorrect(quiz, listOf("정답은 ${question.capital}입니다"))
            )
            assertTrue(
                "조사가 붙어도 정답: ${question.capital}이요",
                QuizBank.isCorrect(quiz, listOf("${question.capital}이요"))
            )
        }
    }

    @Test
    fun `영어 수도 답변을 정답으로 인정한다`() {
        assertTrue("Paris", correct("프랑스", "Paris"))
        assertTrue("paris (소문자)", correct("프랑스", "paris"))
        assertTrue("London", correct("영국", "London"))
        assertTrue("Washington D.C.", correct("미국", "Washington D.C."))
        assertTrue("washington dc", correct("미국", "washington dc"))
        assertTrue("워싱턴 디씨", correct("미국", "워싱턴 디씨"))
        assertTrue("Tokyo", correct("일본", "Tokyo"))
        assertTrue("Vienna", correct("오스트리아", "Vienna"))
        assertTrue("비엔나", correct("오스트리아", "비엔나"))
        assertTrue("Bern", correct("스위스", "Bern"))
        assertTrue("New Delhi", correct("인도", "New Delhi"))
        assertTrue("Mexico City", correct("멕시코", "Mexico City"))
        assertTrue("Buenos Aires", correct("아르헨티나", "Buenos Aires"))
        assertTrue("Seoul 같은 오답은 아니다", !correct("프랑스", "seoul"))
    }

    @Test
    fun `틀린 수도는 오답으로 본다`() {
        assertFalse("미국에 뉴욕", correct("미국", "뉴욕"))
        assertFalse("미국에 New York", correct("미국", "New York"))
        assertFalse("일본에 오사카", correct("일본", "오사카"))
        assertFalse("프랑스에 런던", correct("프랑스", "런던"))
        assertFalse("빈(오스트리아) 오답: 빈대", correct("오스트리아", "빈대"))
        assertFalse("아무 말", correct("프랑스", "잘 모르겠어요"))
    }

    @Test
    fun `한 글자 정답 빈은 낱말로 말할 때만 인정한다`() {
        val quiz = quizOf(QuizBank.capitalPool().first { it.country == "오스트리아" })
        assertTrue(QuizBank.isCorrect(quiz, listOf("빈")))
        assertTrue(QuizBank.isCorrect(quiz, listOf("정답은 빈 입니다")))
        assertFalse(QuizBank.isCorrect(quiz, listOf("빈대")))
        assertFalse(QuizBank.isCorrect(quiz, listOf("빈티지")))
    }

    @Test
    fun `암산 답을 숫자와 한글 읽기로 모두 인정한다`() {
        val quiz = Quiz(
            kind = QuizKind.ARITHMETIC,
            prompt = "23 더하기 28 은 얼마일까요?",
            answers = listOf("51", Numbers.toKorean(51)),
            numberAnswer = 51
        )
        assertTrue("51", QuizBank.isCorrect(quiz, listOf("51")))
        assertTrue("오십일", QuizBank.isCorrect(quiz, listOf("오십일")))
        assertTrue("쉰하나", QuizBank.isCorrect(quiz, listOf("쉰하나")))
        assertTrue("정답은 오십일이에요", QuizBank.isCorrect(quiz, listOf("정답은 오십일이에요")))
        assertTrue("쉰하나요", QuizBank.isCorrect(quiz, listOf("쉰하나요")))
        assertTrue("여러 후보 중 하나", QuizBank.isCorrect(quiz, listOf("모르겠는데", "오십일", "글쎄")))
        assertFalse("15", QuizBank.isCorrect(quiz, listOf("15")))
        assertFalse("오십", QuizBank.isCorrect(quiz, listOf("오십")))
        assertFalse("몰라", QuizBank.isCorrect(quiz, listOf("몰라")))
    }

    @Test
    fun `한글 수 해석`() {
        assertEquals(51, Numbers.parseKorean("오십일"))
        assertEquals(51, Numbers.parseKorean("쉰하나"))
        assertEquals(42, Numbers.parseKorean("마흔두"))
        assertEquals(23, Numbers.parseKorean("이십삼"))
        assertEquals(35, Numbers.parseKorean("서른다섯"))
        assertEquals(25, Numbers.parseKorean("스물다섯"))
        assertEquals(67, Numbers.parseKorean("예순일곱"))
        assertEquals(10, Numbers.parseKorean("열"))
        assertEquals(10, Numbers.parseKorean("십"))
        assertEquals(100, Numbers.parseKorean("백"))
        assertEquals(320, Numbers.parseKorean("삼백이십"))
        assertEquals(1000, Numbers.parseKorean("천"))
        assertEquals(9, Numbers.parseKorean("구"))
        assertEquals(null, Numbers.parseKorean("몰라"))
        assertEquals(null, Numbers.parseKorean(""))
    }

    @Test
    fun `한글 수 생성과 왕복`() {
        assertEquals("오십일", Numbers.toKorean(51))
        assertEquals("십", Numbers.toKorean(10))
        assertEquals("백", Numbers.toKorean(100))
        assertEquals("삼백이십", Numbers.toKorean(320))
        for (n in 1..999) {
            assertEquals("$n 왕복", n, Numbers.parseKorean(Numbers.toKorean(n)))
        }
    }

    @Test
    fun `문장에서 숫자 뽑기`() {
        assertEquals(setOf(51), Numbers.values("51"))
        assertTrue(Numbers.values("정답은 사십일 입니다").contains(41))
        assertTrue(Numbers.values("오, 오십일").contains(51))
        assertTrue(Numbers.values("마흔두 개요").contains(42))
        assertTrue(Numbers.values("몰라").isEmpty())
        assertTrue(Numbers.values("정답은 41").contains(41))
        assertTrue(Numbers.values("오십일이요").contains(51))
        assertTrue(Numbers.values("쉰한").contains(51))
        assertTrue(Numbers.values("마흔두").contains(42))
    }

    @Test
    fun `수도 문제는 요청한 나라에서만 나온다`() {
        val random = Random(20261218)
        val prompts = mutableSetOf<String>()
        repeat(300) {
            val quiz = QuizBank.next(Difficulty.NORMAL, random)
            assertNotNull(quiz.answerText)
            if (quiz.kind == QuizKind.CAPITAL) {
                val country = quiz.prompt.removeSuffix("의 수도는 어디일까요?")
                assertTrue("문제 나라는 30개 목록 안: $country", country in expectedCountries)
                prompts.add(country)
            } else {
                assertTrue("암산 답이 있다", (quiz.numberAnswer ?: 0) > 0)
                assertTrue("암산 문제 문장", quiz.prompt.contains("얼마일까요"))
            }
        }
        assertTrue("여러 나라가 골고루 나온다", prompts.size >= 20)
    }

    @Test
    fun `수도 정답 표기 묶음에 한국어와 영어가 함께 있다`() {
        val france = QuizBank.capitalPool().first { it.country == "프랑스" }
        assertTrue(france.allAnswers().containsAll(listOf("파리", "paris")))
        val usa = QuizBank.capitalPool().first { it.country == "미국" }
        assertTrue(usa.allAnswers().contains("washington dc"))
        val austria = QuizBank.capitalPool().first { it.country == "오스트리아" }
        assertTrue(austria.allAnswers().containsAll(listOf("빈", "비엔나", "vienna")))

        // AnswerText 자체도 대소문자·마침표·띄어쓰기를 무시한다
        assertTrue(AnswerText.matches("Washington D.C.", "washington dc"))
        assertTrue(AnswerText.matches("paris", "Paris"))
        assertEquals("", AnswerText.normalize("  "))
    }

    private fun quizOf(question: CapitalQuestion): Quiz = Quiz(
        kind = QuizKind.CAPITAL,
        prompt = question.prompt,
        answers = question.allAnswers()
    )

    private fun correct(country: String, answer: String): Boolean {
        val question = QuizBank.capitalPool().first { it.country == country }
        return QuizBank.isCorrect(quizOf(question), listOf(answer))
    }
}
