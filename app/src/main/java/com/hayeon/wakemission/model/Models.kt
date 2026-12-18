package com.hayeon.wakemission.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * 2단 미션에서 쓰는 미션 종류.
 * v0.3.0 부터 그림 그리기·색상 맞추기 미션은 삭제했고 기본 미션은 국기·수도 퀴즈만이다.
 * 영어 문장 말하기는 선택 옵션으로만 남긴다.
 */
enum class MissionType(val key: String, val label: String) {
    FLAG_CAPITAL("flag_capital", "국기·수도 퀴즈"),
    ENGLISH_SPEAK("english_speak", "영어 문장 말하기");

    companion object {
        /**
         * 저장된 키를 읽는다. v0.2.0 이하의 구 미션 키(draw·color·voice_quiz)나 알 수 없는 값은
         * 크래시 없이 새 기본 미션인 국기·수도 퀴즈로 안전하게 매핑한다.
         */
        fun fromKey(key: String?): MissionType = when (key) {
            ENGLISH_SPEAK.key -> ENGLISH_SPEAK
            else -> FLAG_CAPITAL
        }
    }
}

/** 미션 난이도 3단계(영어 문장 말하기 통과 기준에 쓴다). */
enum class Difficulty(val key: String, val label: String) {
    EASY("easy", "쉬움"),
    NORMAL("normal", "보통"),
    HARD("hard", "확실히");

    companion object {
        fun fromKey(key: String?): Difficulty =
            entries.firstOrNull { it.key == key } ?: HARD
    }
}

/**
 * 국기·수도 퀴즈 출제 방식(v0.4.0).
 * 미션이 시작될 때 1단·최종 각각 50:50 무작위로 고른다.
 */
enum class QuizMode(val key: String, val label: String) {
    /** v0.3.0 방식: 국기를 보고 나라 이름 → 수도 이름을 말한다. */
    FLAG("flag", "국기 보고 나라·수도 맞히기"),

    /** v0.4.0 신규: 국기 없이 나라 이름을 듣고 수도만 말한다. */
    SPOKEN_COUNTRY("spoken_country", "나라 이름 듣고 수도 맞히기");

    companion object {
        /** 저장된 키를 읽는다. 없거나 알 수 없는 값이면 기존 방식(국기)으로 안전하게 진행한다. */
        fun fromKey(key: String?): QuizMode =
            entries.firstOrNull { it.key == key } ?: FLAG
    }
}

/** 계속 울리는 간격. 기본 5분. */
enum class RepeatOption(val minutes: Int, val label: String) {
    M1(1, "1분"),
    M3(3, "3분"),
    M5(5, "5분"),
    M10(10, "10분");

    companion object {
        fun of(minutes: Int): RepeatOption =
            entries.firstOrNull { it.minutes == minutes } ?: M5
    }
}

/**
 * 알람 하나. SharedPreferences JSON 으로 저장된다.
 * days 가 비어 있으면 oneShot 으로 취급한다.
 */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val oneShot: Boolean = false,
    val intervalMinutes: Int = RepeatOption.M5.minutes,
    val difficulty: Difficulty = Difficulty.HARD,
    val missions: Set<MissionType> = setOf(MissionType.FLAG_CAPITAL),
    val enabled: Boolean = true
) {
    val timeText: String
        get() = String.format("%02d:%02d", hour, minute)

    val timeOfDay: LocalTime
        get() = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    val interval: RepeatOption
        get() = RepeatOption.of(intervalMinutes)

    val isOneShot: Boolean
        get() = oneShot || days.isEmpty()

    /** 실제로 켜진 미션 목록(비어 있으면 국기·수도 퀴즈 하나로 본다). */
    val activeMissions: Set<MissionType>
        get() = if (missions.isEmpty()) setOf(MissionType.FLAG_CAPITAL) else missions

    val daysText: String
        get() = when {
            isOneShot -> "한 번만"
            days.size == 7 -> "매일"
            days == setOf(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
            ) -> "평일"
            days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "주말"
            else -> DayOfWeek.entries.filter { it in days }
                .joinToString("·") { shortDay(it) }
        }

    val missionsText: String
        get() = activeMissions.sortedBy { it.ordinal }.joinToString(" + ") { it.label }

    val summaryText: String
        get() = "미션 완료까지 ${interval.label}마다 다시 울려요 · ${difficulty.label}"

    companion object {
        fun shortDay(day: DayOfWeek): String = when (day) {
            DayOfWeek.MONDAY -> "월"
            DayOfWeek.TUESDAY -> "화"
            DayOfWeek.WEDNESDAY -> "수"
            DayOfWeek.THURSDAY -> "목"
            DayOfWeek.FRIDAY -> "금"
            DayOfWeek.SATURDAY -> "토"
            DayOfWeek.SUNDAY -> "일"
        }

        fun default(id: Int): Alarm =
            Alarm(id = id, hour = 7, minute = 0)

        fun fromLocalDate(date: LocalDate): Set<DayOfWeek> = setOf(date.dayOfWeek)
    }
}

/** 지금 울리고 있는 알람 세션. 새로 울릴 때마다 새 token 으로 교체된다. */
data class Session(
    val alarmId: Int,
    val token: String,
    val startedAt: Long,
    val stage: Int,
    val firstMission: MissionType,
    val finalMission: MissionType,
    val nextRepeatAt: Long,
    /** 1단 국기 문제 코드(ISO alpha-2). 1단·최종이 같은 국기·수도 퀴즈여도 다른 나라가 나온다. */
    val flag1: String = "",
    /** 최종 국기 문제 코드. */
    val flag2: String = "",
    /** 1단 국기·수도 퀴즈 출제 방식. */
    val quizMode1: QuizMode = QuizMode.FLAG,
    /** 최종 국기·수도 퀴즈 출제 방식. */
    val quizMode2: QuizMode = QuizMode.FLAG,
    val test: Boolean = false
) {
    val isFinalStage: Boolean
        get() = stage >= STAGE_FINAL

    companion object {
        const val STAGE_FIRST = 1
        const val STAGE_FINAL = 2
    }
}

/** '기상 완료' 기록. */
data class WakeRecord(
    val at: Long,
    val alarmId: Int,
    val elapsedMs: Long,
    val test: Boolean
)
