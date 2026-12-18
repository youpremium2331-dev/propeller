package com.hayeon.wakemission.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** 2단 미션에서 쓰는 미션 종류. v0.1.0 그림/색상 + v0.2.0 음성 2종. */
enum class MissionType(val key: String, val label: String) {
    DRAW("draw", "그림 그리기"),
    COLOR("color", "색상 코드 맞추기"),
    VOICE_QUIZ("voice_quiz", "음성 퀴즈"),
    ENGLISH_SPEAK("english_speak", "영어 문장 말하기");

    companion object {
        fun fromKey(key: String?): MissionType =
            entries.firstOrNull { it.key == key } ?: DRAW
    }
}

/** 미션 난이도 3단계. */
enum class Difficulty(val key: String, val label: String) {
    EASY("easy", "쉬움"),
    NORMAL("normal", "보통"),
    HARD("hard", "확실히");

    /** 그림 판정 IoU 기준값(임시). */
    val iouThreshold: Double
        get() = when (this) {
            EASY -> 0.40
            NORMAL -> 0.50
            HARD -> 0.60
        }

    /** 색상 판정 ΔE 기준값(임시). */
    val deltaEThreshold: Double
        get() = when (this) {
            EASY -> 22.0
            NORMAL -> 14.0
            HARD -> 9.0
        }

    /** 채도(chroma) 최소값 조건이 필요한지. */
    val requireSaturation: Boolean
        get() = this != EASY

    companion object {
        fun fromKey(key: String?): Difficulty =
            entries.firstOrNull { it.key == key } ?: HARD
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
    val missions: Set<MissionType> = setOf(MissionType.DRAW, MissionType.COLOR),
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

    /** 실제로 켜진 미션 목록(비어 있으면 그림 미션 하나로 본다). */
    val activeMissions: Set<MissionType>
        get() = if (missions.isEmpty()) setOf(MissionType.DRAW) else missions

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
    val shape1: String,
    val shape2: String,
    val color1: String,
    val color2: String,
    val nextRepeatAt: Long,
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
