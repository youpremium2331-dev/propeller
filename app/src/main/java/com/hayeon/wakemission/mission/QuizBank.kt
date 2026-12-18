package com.hayeon.wakemission.mission

import com.hayeon.wakemission.model.Difficulty
import kotlin.random.Random

/**
 * 음성 퀴즈 문제 은행. Android 클래스에 의존하지 않아 JVM 단위 테스트가 가능하다.
 * - 나라 수도 퀴즈 (수도 이름은 한국어·영어 표기를 모두 정답으로 인정)
 * - 간단한 암산 (숫자 답은 아라비아 숫자·한글 읽기를 모두 인정)
 */
enum class QuizKind(val label: String) {
    CAPITAL("나라 수도"),
    ARITHMETIC("암산")
}

/** 문제 하나. 화면에 그대로 보여 주고 TTS 로 읽는 문장이 [prompt] 이다. */
data class Quiz(
    val kind: QuizKind,
    val prompt: String,
    /** 정답 표기 후보(모두 정답으로 인정). 암산은 숫자 문자열도 들어 있다. */
    val answers: List<String>,
    /** 암산일 때 비교할 숫자. 수도 퀴즈는 null. */
    val numberAnswer: Int? = null
) {
    val answerText: String
        get() = numberAnswer?.toString() ?: answers.firstOrNull().orEmpty()
}

/** 나라 → 수도. 정답 인정 표기를 함께 둔다(한국어 별칭 + 영어 표기). */
data class CapitalQuestion(
    val country: String,
    val capital: String,
    val aliases: List<String> = emptyList()
) {
    val prompt: String
        get() = "${country}의 수도는 어디일까요?"

    fun allAnswers(): List<String> = (listOf(capital) + aliases).distinct()
}

object QuizBank {

    /**
     * 수도 퀴즈 30개 — 2026-12-18 새벽 모닝콜에서 낸 나라와 똑같은 목록만 쓴다.
     * 아시아·중동 6 / 유럽 14 / 아메리카 6 / 오세아니아·아프리카 4.
     *
     * 정답 인정 표기(aliases)는 한국어의 다른 이름(동경·북경·비엔나)과 영어 표기를 함께 담았다.
     * 영어는 대소문자·띄어쓰기·마침표를 무시하고 비교한다("Washington D.C." == "washington dc").
     */
    val capitals: List<CapitalQuestion> = listOf(
        // 아시아·중동 (6)
        CapitalQuestion("일본", "도쿄", listOf("동경", "tokyo")),
        CapitalQuestion("중국", "베이징", listOf("북경", "beijing", "peking")),
        CapitalQuestion("인도", "뉴델리", listOf("뉴 델리", "델리", "new delhi", "newdelhi")),
        CapitalQuestion("태국", "방콕", listOf("bangkok")),
        CapitalQuestion("베트남", "하노이", listOf("hanoi")),
        // 터키는 나라 이름을 '튀르키예'로도 쓰므로 함께 인정한다.
        CapitalQuestion("터키", "앙카라", listOf("튀르키예", "ankara", "turkiye")),
        // 유럽 (14)
        CapitalQuestion("프랑스", "파리", listOf("빠리", "paris")),
        CapitalQuestion("영국", "런던", listOf("london")),
        CapitalQuestion("독일", "베를린", listOf("berlin")),
        CapitalQuestion("이탈리아", "로마", listOf("rome", "roma")),
        CapitalQuestion("스페인", "마드리드", listOf("madrid")),
        CapitalQuestion("스위스", "베른", listOf("bern", "berne")),
        CapitalQuestion("러시아", "모스크바", listOf("moscow", "moskva")),
        CapitalQuestion("네덜란드", "암스테르담", listOf("amsterdam")),
        CapitalQuestion("벨기에", "브뤼셀", listOf("브뤼쎌", "brussels", "bruxelles")),
        CapitalQuestion("그리스", "아테네", listOf("athens")),
        CapitalQuestion("포르투갈", "리스본", listOf("lisbon", "lisboa")),
        CapitalQuestion("오스트리아", "빈", listOf("비엔나", "vienna", "wien")),
        CapitalQuestion("폴란드", "바르샤바", listOf("warsaw", "warszawa")),
        CapitalQuestion("스웨덴", "스톡홀름", listOf("stockholm")),
        // 아메리카 (6)
        CapitalQuestion(
            "미국", "워싱턴",
            listOf("워싱턴디씨", "워싱턴 디씨", "워싱턴 d.c.", "washington", "washington dc", "washington d.c.")
        ),
        CapitalQuestion("캐나다", "오타와", listOf("ottawa")),
        CapitalQuestion("멕시코", "멕시코시티", listOf("멕시코 시티", "mexico city", "mexicocity")),
        CapitalQuestion("브라질", "브라질리아", listOf("brasilia")),
        CapitalQuestion(
            "아르헨티나", "부에노스아이레스",
            listOf("부에노스 아이레스", "buenos aires", "buenosaires")
        ),
        CapitalQuestion("페루", "리마", listOf("lima")),
        // 오세아니아·아프리카 (4)
        CapitalQuestion("호주", "캔버라", listOf("canberra")),
        CapitalQuestion("뉴질랜드", "웰링턴", listOf("wellington")),
        CapitalQuestion("이집트", "카이로", listOf("cairo")),
        CapitalQuestion("케냐", "나이로비", listOf("nairobi"))
    )

    /** 수도 퀴즈 목록. */
    fun capitalPool(): List<CapitalQuestion> = capitals.filter { it.capital.isNotBlank() }

    /**
     * 암산 문제. 난이도에 따라 수 범위와 연산이 달라진다.
     * 쉬움: 한 자리 + 한 자리 / 두 자리 - 한 자리, 보통: 두 자리 ± 두 자리, 확실히: 두 자리 곱하기·세 자리 덧셈.
     */
    fun arithmetic(difficulty: Difficulty, random: Random): Quiz {
        val a: Int
        val b: Int
        val op: String
        val answer: Int
        when (difficulty) {
            Difficulty.EASY -> {
                if (random.nextBoolean()) {
                    a = random.nextInt(2, 10)
                    b = random.nextInt(2, 10)
                    op = "더하기"
                    answer = a + b
                } else {
                    a = random.nextInt(11, 30)
                    b = random.nextInt(1, 10)
                    op = "빼기"
                    answer = a - b
                }
            }
            Difficulty.NORMAL -> {
                if (random.nextBoolean()) {
                    a = random.nextInt(11, 60)
                    b = random.nextInt(11, 60)
                    op = "더하기"
                    answer = a + b
                } else {
                    a = random.nextInt(30, 90)
                    b = random.nextInt(11, 30)
                    op = "빼기"
                    answer = a - b
                }
            }
            Difficulty.HARD -> {
                when (random.nextInt(3)) {
                    0 -> {
                        a = random.nextInt(11, 30)
                        b = random.nextInt(3, 10)
                        op = "곱하기"
                        answer = a * b
                    }
                    1 -> {
                        a = random.nextInt(120, 480)
                        b = random.nextInt(120, 480)
                        op = "더하기"
                        answer = a + b
                    }
                    else -> {
                        a = random.nextInt(200, 900)
                        b = random.nextInt(50, 200)
                        op = "빼기"
                        answer = a - b
                    }
                }
            }
        }
        return Quiz(
            kind = QuizKind.ARITHMETIC,
            prompt = "$a $op $b 은 얼마일까요?",
            answers = listOf(answer.toString(), Numbers.toKorean(answer)),
            numberAnswer = answer
        )
    }

    /** 문제 하나를 고른다. 난이도 '쉬움'은 암산을 더 자주 낸다. */
    fun next(difficulty: Difficulty, random: Random): Quiz {
        val arithmeticFirst = when (difficulty) {
            Difficulty.EASY -> random.nextInt(100) < 60
            Difficulty.NORMAL -> random.nextInt(100) < 45
            Difficulty.HARD -> random.nextInt(100) < 35
        }
        return if (arithmeticFirst) {
            arithmetic(difficulty, random)
        } else {
            val pool = capitalPool()
            val pick = pool[random.nextInt(pool.size)]
            Quiz(
                kind = QuizKind.CAPITAL,
                prompt = pick.prompt,
                answers = pick.allAnswers()
            )
        }
    }

    /** 음성 인식 후보 문장들을 정답과 비교한다. 하나라도 맞으면 정답. */
    fun isCorrect(quiz: Quiz, candidates: List<String>): Boolean =
        candidates.any { matches(quiz, it) }

    fun matches(quiz: Quiz, candidate: String): Boolean {
        if (candidate.isBlank()) return false
        val number = quiz.numberAnswer
        if (number != null) {
            // 1순위: 아라비아 숫자/한글 읽기에서 숫자를 뽑아 비교
            if (number in Numbers.values(candidate)) return true
            // 2순위: 표기 그대로 비교("정답은 오십일")
            return quiz.answers.any { AnswerText.matches(it, candidate) }
        }
        return quiz.answers.any { AnswerText.matches(it, candidate) }
    }
}

/**
 * 정답 표기 비교. 대소문자·띄어쓰기·문장 부호·흔한 조사를 무시한다.
 * 한국어("파리", "정답은 파리입니다")와 영어("Paris", "Washington D.C.")를 모두 받는다.
 */
object AnswerText {

    private val punctuation = Regex("[.,!?~·\"'’`()\\[\\]{}<>:;、。?!]")

    fun normalize(text: String): String = text
        .lowercase()
        .replace(punctuation, " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .replace(Regex("(이에요|입니다|이요|예요|요)$"), "")
        .replace(Regex("^(정답은|정답|답은|수도는|그건|그것은)\\s*"), "")
        .trim()

    private fun compact(text: String): String = text.replace(" ", "")

    /**
     * - 전체가 정답 표기와 같으면 참("paris", "파리", "정답은 파리")
     * - 한 글자 정답('빈')은 낱말 하나로 등장할 때만 참(다른 낱말 속 글자로 오인하지 않도록)
     * - 두 글자 이상 정답은 문장 안에 포함되어도 참("파리입니다", "washington dc")
     */
    fun matches(answer: String, candidate: String): Boolean {
        val a = normalize(answer)
        val c = normalize(candidate)
        if (a.isEmpty() || c.isEmpty()) return false
        val aCompact = compact(a)
        val cCompact = compact(c)
        if (aCompact == cCompact) return true
        if (aCompact.length == 1) {
            return c.split(' ').any { compact(normalize(it)) == aCompact }
        }
        return cCompact.contains(aCompact)
    }
}

/** 한글 수 읽기를 숫자로 바꾼다. "오십일"·"쉰하나"·"마흔두" 모두 51·51·42. */
object Numbers {

    private const val SINO = "영일이삼사오육칠팔구"
    private const val UNITS = "십백천"

    private val nativeTens = listOf(
        "스물" to 20, "서른" to 30, "마흔" to 40, "쉰" to 50,
        "예순" to 60, "일흔" to 70, "여든" to 80, "아흔" to 90, "열" to 10
    )
    private val nativeOnes = listOf(
        "하나" to 1, "둘" to 2, "셋" to 3, "넷" to 4,
        "다섯" to 5, "여섯" to 6, "일곱" to 7, "여덟" to 8, "아홉" to 9
    )

    /** '쉰한'·'마흔두'처럼 뒤에 받침이 붙어 줄어든 꼴(한·두·세·네). */
    private val nativeOnesShort = listOf(
        "한" to 1, "두" to 2, "세" to 3, "네" to 4
    )

    /** 숫자 표기에 쓰일 수 있는 글자(공백 포함). 이 글자들이 이어진 토막만 해석한다. */
    private val allowedChars: Set<Char> = buildSet {
        SINO.forEach { add(it) }
        UNITS.forEach { add(it) }
        add('공')
        add(' ')
        (nativeTens + nativeOnes).forEach { (word, _) -> word.forEach { add(it) } }
        nativeOnesShort.forEach { (word, _) -> word.forEach { add(it) } }
    }

    /**
     * 문장에서 나올 수 있는 숫자 후보 전부.
     * 아라비아 숫자("51"), 한글 읽기("오십일", "쉰하나"), 조사가 붙은 형태("오십일이에요")를 모두 건진다.
     */
    fun values(text: String): Set<Int> {
        val out = linkedSetOf<Int>()
        Regex("\\d+").findAll(text).forEach { m ->
            m.value.toIntOrNull()?.let { out.add(it) }
        }
        for (run in runs(text)) {
            parseKorean(run)?.let { out.add(it) }
            // 끝에 붙은 조사·서술격('이', '은', '는')을 떼어 보고 한 번 더 해석한다.
            var trimmed = run.trim()
            repeat(3) {
                if (trimmed.isNotEmpty()) {
                    trimmed = trimmed.dropLast(1).trim()
                    if (trimmed.isNotEmpty()) parseKorean(trimmed)?.let { out.add(it) }
                }
            }
        }
        return out
    }

    /** 가장 그럴듯한 숫자 하나(편의용·진단용). */
    fun extract(text: String): Int? = values(text).firstOrNull()

    /** 숫자 글자들이 이어진 토막들. */
    private fun runs(text: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text.lowercase()) {
            if (ch in allowedChars) {
                sb.append(ch)
            } else {
                if (sb.isNotBlank()) result.add(sb.toString().trim())
                sb.clear()
            }
        }
        if (sb.isNotBlank()) result.add(sb.toString().trim())
        return result
    }

    /** 한글 수 표기 전체를 숫자로. 해석할 수 없으면 null. */
    fun parseKorean(raw: String): Int? {
        val s = raw.replace(" ", "")
        if (s.isEmpty()) return null
        var total = 0
        var num = 0
        var matched = 0
        var i = 0
        while (i < s.length) {
            val rest = s.substring(i)
            val nativeTen = nativeTens.firstOrNull { rest.startsWith(it.first) }
            if (nativeTen != null) {
                num += nativeTen.second
                i += nativeTen.first.length
                matched++
                continue
            }
            val nativeOne = nativeOnes.firstOrNull { rest.startsWith(it.first) }
            if (nativeOne != null) {
                num += nativeOne.second
                i += nativeOne.first.length
                matched++
                continue
            }
            val nativeShort = nativeOnesShort.firstOrNull { rest.startsWith(it.first) }
            if (nativeShort != null) {
                num += nativeShort.second
                i += nativeShort.first.length
                matched++
                continue
            }
            val ch = s[i]
            if (ch == '공') {
                i++
                matched++
                continue
            }
            val digit = SINO.indexOf(ch)
            if (digit >= 0) {
                num = digit
                i++
                matched++
                continue
            }
            val unit = when (ch) {
                '십' -> 10
                '백' -> 100
                '천' -> 1000
                else -> 0
            }
            if (unit > 0) {
                total += (if (num == 0) 1 else num) * unit
                num = 0
                i++
                matched++
                continue
            }
            // 숫자가 아닌 글자가 섞이면 해석 실패로 본다.
            return null
        }
        if (matched == 0) return null
        return total + num
    }

    /** 0~9999 숫자를 한글 읽기로. 테스트·정답 표기용. */
    fun toKorean(n: Int): String {
        if (n == 0) return "영"
        if (n < 0) return "마이너스" + toKorean(-n)
        val digits = "영일이삼사오육칠팔구"
        val sb = StringBuilder()
        val thousands = n / 1000
        val hundreds = (n / 100) % 10
        val tens = (n / 10) % 10
        val ones = n % 10
        if (thousands > 0) sb.append(if (thousands == 1) "" else digits[thousands]).append("천")
        if (hundreds > 0) sb.append(if (hundreds == 1) "" else digits[hundreds]).append("백")
        if (tens > 0) sb.append(if (tens == 1) "" else digits[tens]).append("십")
        if (ones > 0) sb.append(digits[ones])
        return sb.toString()
    }
}
