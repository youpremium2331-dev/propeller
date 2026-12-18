package com.hayeon.wakemission.model

import java.time.ZonedDateTime

/**
 * 알람 예약 시각 계산. Android 클래스에 의존하지 않아 JVM 단위 테스트가 가능하다.
 */
object Schedule {

    /**
     * 반복 알람의 다음 울릴 시각. now 보다 "엄격히 뒤"인 가장 빠른 시각.
     * 켜진 알람이 아니면 null.
     */
    fun nextTrigger(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (!alarm.enabled) return null
        if (alarm.isOneShot) {
            var candidate = now.toLocalDate().atTime(alarm.timeOfDay).atZone(now.zone)
            if (!candidate.isAfter(now)) {
                candidate = now.toLocalDate().plusDays(1).atTime(alarm.timeOfDay).atZone(now.zone)
            }
            return candidate
        }
        // 오늘 포함 8일 안에 반드시 한 번은 걸린다.
        for (offset in 0..8) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek !in alarm.days) continue
            val candidate = date.atTime(alarm.timeOfDay).atZone(now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    /** 지금부터 interval 분 뒤. 반복 체인 예약에 쓴다. */
    fun nextRepeat(nowMillis: Long, intervalMinutes: Int): Long =
        nowMillis + intervalMinutes.coerceIn(1, 60) * 60_000L

    /** 같은 날 이미 울린 1회성 알람인지 확인할 때 쓰는 키. */
    fun dayKey(epochMillis: Long, zone: java.time.ZoneId): String =
        java.time.Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toString()

    /**
     * 1단 미션과 최종 미션이 서로 다른 종류가 되도록 고른다.
     * 켜진 미션이 하나뿐이면 같은 종류를 쓸 수밖에 없다.
     */
    fun pickMissions(
        enabled: Set<MissionType>,
        first: MissionType?,
        random: kotlin.random.Random
    ): Pair<MissionType, MissionType> {
        val pool = if (enabled.isEmpty()) setOf(MissionType.DRAW) else enabled
        val firstPick = first ?: pool.random(random)
        val others = pool.filter { it != firstPick }
        val second = if (others.isNotEmpty()) others.random(random) else firstPick
        return firstPick to second
    }

    /** 테스트 알람(알람 ID -7)은 저장된 알람 목록에 없다. */
    const val TEST_ALARM_ID = -7

    fun testAlarm(intervalMinutes: Int = 1): Alarm = Alarm(
        id = TEST_ALARM_ID,
        hour = 0,
        minute = 0,
        days = emptySet(),
        oneShot = true,
        intervalMinutes = intervalMinutes,
        difficulty = Difficulty.HARD,
        missions = setOf(MissionType.DRAW, MissionType.COLOR),
        enabled = true
    )
}
