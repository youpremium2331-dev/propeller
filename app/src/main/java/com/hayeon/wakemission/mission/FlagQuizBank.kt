package com.hayeon.wakemission.mission

import com.hayeon.wakemission.model.QuizMode
import kotlin.random.Random

/**
 * 국기 & 수도 음성 퀴즈 문제 하나.
 * [code] 는 ISO 3166-1 alpha-2 소문자 코드이자 `res/drawable-nodpi/flag_<code>.png` 이름이다.
 * [countryAnswers] / [capitalAnswers] 에는 한국어 이름과 영어 표기·흔한 다른 이름을 모두 담았다.
 */
data class FlagQuestion(
    val code: String,
    val country: String,
    val capital: String,
    val countryAliases: List<String> = emptyList(),
    val capitalAliases: List<String> = emptyList()
) {
    val countryAnswers: List<String>
        get() = (listOf(country) + countryAliases).distinct()

    val capitalAnswers: List<String>
        get() = (listOf(capital) + capitalAliases).distinct()

    val countryPrompt: String
        get() = "이 국기는 어느 나라일까요?"

    val capitalPrompt: String
        get() = "정답! 수도는 어디일까요?"

    /** 나라 이름 듣고 수도 맞히기 모드(v0.4.0)의 질문 문장. TTS 가 그대로 읽는다. */
    val spokenPrompt: String
        get() = "${country}의 수도는 어디일까요?"
}

/**
 * 국기 & 수도 퀴즈 문제 은행(30개국). Android 클래스에 의존하지 않아 JVM 단위 테스트가 가능하다.
 *
 * v0.2.0 의 수도 퀴즈 30개국과 같은 나라 목록을 쓴다.
 * - 아시아·중동 6 / 유럽 14 / 아메리카 6 / 오세아니아·아프리카 4
 */
object FlagQuizBank {

    val questions: List<FlagQuestion> = listOf(
        // 아시아·중동 (6)
        FlagQuestion(
            "jp", "일본", "도쿄",
            countryAliases = listOf("japan", "nippon"),
            capitalAliases = listOf("동경", "tokyo")
        ),
        FlagQuestion(
            "cn", "중국", "베이징",
            countryAliases = listOf("china", "중화인민공화국"),
            capitalAliases = listOf("북경", "beijing", "peking")
        ),
        FlagQuestion(
            "in", "인도", "뉴델리",
            countryAliases = listOf("india"),
            capitalAliases = listOf("뉴 델리", "델리", "new delhi", "newdelhi", "delhi")
        ),
        FlagQuestion(
            "th", "태국", "방콕",
            countryAliases = listOf("thailand"),
            capitalAliases = listOf("bangkok")
        ),
        FlagQuestion(
            "vn", "베트남", "하노이",
            countryAliases = listOf("vietnam", "viet nam"),
            capitalAliases = listOf("hanoi")
        ),
        FlagQuestion(
            "tr", "터키", "앙카라",
            countryAliases = listOf("튀르키예", "turkey", "turkiye", "türkiye"),
            capitalAliases = listOf("ankara")
        ),
        // 유럽 (14)
        FlagQuestion(
            "fr", "프랑스", "파리",
            countryAliases = listOf("france"),
            capitalAliases = listOf("빠리", "paris")
        ),
        FlagQuestion(
            "gb", "영국", "런던",
            countryAliases = listOf("uk", "u.k.", "britain", "united kingdom", "england", "잉글랜드"),
            capitalAliases = listOf("london")
        ),
        FlagQuestion(
            "de", "독일", "베를린",
            countryAliases = listOf("germany", "deutschland"),
            capitalAliases = listOf("berlin")
        ),
        FlagQuestion(
            "it", "이탈리아", "로마",
            countryAliases = listOf("italy", "italia"),
            capitalAliases = listOf("rome", "roma")
        ),
        FlagQuestion(
            "es", "스페인", "마드리드",
            countryAliases = listOf("spain", "espana", "españa"),
            capitalAliases = listOf("madrid")
        ),
        FlagQuestion(
            "ch", "스위스", "베른",
            countryAliases = listOf("switzerland", "swiss", "schweiz", "suisse"),
            capitalAliases = listOf("bern", "berne")
        ),
        FlagQuestion(
            "ru", "러시아", "모스크바",
            countryAliases = listOf("russia", "russian federation"),
            capitalAliases = listOf("moscow", "moskva")
        ),
        FlagQuestion(
            "nl", "네덜란드", "암스테르담",
            countryAliases = listOf("netherlands", "holland", "dutch"),
            capitalAliases = listOf("amsterdam")
        ),
        FlagQuestion(
            "be", "벨기에", "브뤼셀",
            countryAliases = listOf("belgium"),
            capitalAliases = listOf("브뤼쎌", "brussels", "bruxelles")
        ),
        FlagQuestion(
            "gr", "그리스", "아테네",
            countryAliases = listOf("greece", "hellas"),
            capitalAliases = listOf("athens")
        ),
        FlagQuestion(
            "pt", "포르투갈", "리스본",
            countryAliases = listOf("portugal"),
            capitalAliases = listOf("lisbon", "lisboa")
        ),
        FlagQuestion(
            "at", "오스트리아", "빈",
            countryAliases = listOf("austria", "osterreich", "österreich"),
            capitalAliases = listOf("비엔나", "vienna", "wien")
        ),
        FlagQuestion(
            "pl", "폴란드", "바르샤바",
            countryAliases = listOf("poland"),
            capitalAliases = listOf("warsaw", "warszawa")
        ),
        FlagQuestion(
            "se", "스웨덴", "스톡홀름",
            countryAliases = listOf("sweden"),
            capitalAliases = listOf("stockholm")
        ),
        // 아메리카 (6)
        FlagQuestion(
            "us", "미국", "워싱턴",
            countryAliases = listOf(
                "usa", "u.s.a.", "us", "u.s.", "america",
                "united states", "united states of america", "미합중국"
            ),
            capitalAliases = listOf(
                "워싱턴디씨", "워싱턴 디씨", "워싱턴 dc", "워싱턴 d.c.", "워싱턴 d.c",
                "washington", "washington dc", "washington d.c.", "washington d c"
            )
        ),
        FlagQuestion(
            "ca", "캐나다", "오타와",
            countryAliases = listOf("canada"),
            capitalAliases = listOf("ottawa")
        ),
        FlagQuestion(
            "mx", "멕시코", "멕시코시티",
            countryAliases = listOf("mexico", "méxico"),
            capitalAliases = listOf("멕시코 시티", "mexico city", "mexicocity")
        ),
        FlagQuestion(
            "br", "브라질", "브라질리아",
            countryAliases = listOf("brazil", "brasil"),
            capitalAliases = listOf("brasilia", "brasília")
        ),
        FlagQuestion(
            "ar", "아르헨티나", "부에노스아이레스",
            countryAliases = listOf("argentina"),
            capitalAliases = listOf("부에노스 아이레스", "buenos aires", "buenosaires")
        ),
        FlagQuestion(
            "pe", "페루", "리마",
            countryAliases = listOf("peru", "perú"),
            capitalAliases = listOf("lima")
        ),
        // 오세아니아·아프리카 (4)
        FlagQuestion(
            "au", "호주", "캔버라",
            countryAliases = listOf("australia"),
            capitalAliases = listOf("canberra")
        ),
        FlagQuestion(
            "nz", "뉴질랜드", "웰링턴",
            countryAliases = listOf("new zealand", "newzealand"),
            capitalAliases = listOf("wellington")
        ),
        FlagQuestion(
            "eg", "이집트", "카이로",
            countryAliases = listOf("egypt"),
            capitalAliases = listOf("cairo")
        ),
        FlagQuestion(
            "ke", "케냐", "나이로비",
            countryAliases = listOf("kenya"),
            capitalAliases = listOf("nairobi")
        )
    )

    private val byCode: Map<String, FlagQuestion> = questions.associateBy { it.code }

    fun question(code: String?): FlagQuestion? = byCode[code]

    /** 무작위 문제 하나. [excludeCode] 가 있으면 그 나라는 피한다. */
    fun random(random: Random, excludeCode: String? = null): FlagQuestion {
        val pool = if (excludeCode != null) questions.filter { it.code != excludeCode } else questions
        return pool[random.nextInt(pool.size)]
    }

    /** 1단·최종에 쓸 서로 다른 두 나라. */
    fun pair(random: Random): Pair<FlagQuestion, FlagQuestion> {
        val first = random(random)
        val second = random(random, excludeCode = first.code)
        return first to second
    }

    /**
     * 국기 보고 맞히기 / 나라 이름 듣고 수도 맞히기 중 하나를 무작위(50:50)로 고른다.
     * [random] 을 주입할 수 있어 테스트에서 시드 재현과 분포를 확인할 수 있다.
     */
    fun randomMode(random: Random): QuizMode =
        if (random.nextBoolean()) QuizMode.FLAG else QuizMode.SPOKEN_COUNTRY

    /** 4지선다 보기(정답 1 + 오답 3)를 섞어서 돌려준다. */
    fun choices(question: FlagQuestion, capital: Boolean, random: Random): List<String> {
        val correct = if (capital) question.capital else question.country
        val wrong = questions
            .filter { it.code != question.code }
            .map { if (capital) it.capital else it.country }
            .filter { it != correct }
            .distinct()
            .shuffled(random)
            .take(3)
        return (listOf(correct) + wrong).shuffled(random)
    }

    /** 한 번의 인식 결과에서 나라/수도가 각각 맞았는지. */
    data class Match(val country: Boolean, val capital: Boolean) {
        val any: Boolean get() = country || capital
        val both: Boolean get() = country && capital
    }

    /** 음성 인식 후보 문장들 중 하나라도 나라 이름·수도 이름이 맞으면 참. */
    fun match(question: FlagQuestion, candidates: List<String>): Match {
        var country = false
        var capital = false
        for (candidate in candidates) {
            if (candidate.isBlank()) continue
            if (!country && AnswerText.matchesAny(question.countryAnswers, candidate)) country = true
            if (!capital && AnswerText.matchesAny(question.capitalAnswers, candidate)) capital = true
        }
        return Match(country, capital)
    }

    fun matchesCountry(question: FlagQuestion, candidates: List<String>): Boolean =
        match(question, candidates).country

    fun matchesCapital(question: FlagQuestion, candidates: List<String>): Boolean =
        match(question, candidates).capital

    /** 나라 이름 듣고 수도 맞히기 모드: 수도를 한국어·영어 어느 쪽으로 말해도 정답이다. */
    fun matchesSpokenCapital(question: FlagQuestion, candidates: List<String>): Boolean =
        matchesCapital(question, candidates)
}

/**
 * 정답 표기 비교. 대소문자·띄어쓰기·문장 부호·흔한 조사를 무시한다.
 * 한국어("파리", "정답은 파리입니다")와 영어("Paris", "Washington D.C.")를 모두 받는다.
 *
 * - 한 글자 한글 정답('빈')은 낱말 하나(+조사)일 때만 인정한다("빈대" 오인 방지).
 * - 두 글자 이상 한글 정답은 문장 안에 포함되어도 인정한다("프랑스", "프랑스 파리입니다").
 * - 영어는 낱말/구 단위로 비교해 짧은 약어("US")가 다른 낱말("Russia") 안에서 우연히 맞지 않게 한다.
 */
object AnswerText {

    private val punctuation = Regex("[.,!?~·\"'’`()\\[\\]{}<>:;、。?!]")
    private val suffix = Regex("(이에요|입니다|이요|예요|이야|요)$")
    private val prefix = Regex("^(정답은|정답|답은|수도는|수도|나라는|그건|그것은)\\s*")
    private val particles = setOf("은", "는", "이", "가", "을", "를", "에", "의", "도", "요", "야")

    fun normalize(text: String): String = text
        .lowercase()
        .replace(punctuation, " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .replace(suffix, "")
        .replace(prefix, "")
        .trim()

    private fun isHangul(text: String): Boolean =
        text.any { it in '\uAC00'..'\uD7A3' }

    fun matchesAny(answers: List<String>, candidate: String): Boolean =
        answers.any { matches(it, candidate) }

    fun matches(answer: String, candidate: String): Boolean {
        val a = normalize(answer)
        val c = normalize(candidate)
        if (a.isEmpty() || c.isEmpty()) return false
        val aCompact = a.replace(" ", "")
        val cCompact = c.replace(" ", "")
        if (aCompact == cCompact) return true

        if (isHangul(aCompact)) {
            if (aCompact.length == 1) {
                // '빈' 같은 한 글자 정답은 낱말 그대로이거나 조사가 붙은 꼴만 인정한다.
                return c.split(' ').any { token ->
                    token == aCompact ||
                        (token.startsWith(aCompact) && token.removePrefix(aCompact) in particles)
                }
            }
            return cCompact.contains(aCompact)
        }

        // 영어(라틴 문자): 낱말/구 경계를 지켜 비교한다.
        val padded = " $c "
        if (a.contains(' ')) {
            if (padded.contains(" $a ")) return true
            // "washington dc" 와 "washington d.c." 처럼 띄어쓰기만 다른 경우
            return aCompact.length >= 5 && cCompact.contains(aCompact)
        }
        if (c.split(' ').any { it == a }) return true
        return a.length >= 5 && cCompact.contains(aCompact)
    }
}
