package com.hayeon.wakemission

import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

/** 알람 예약 시각·반복 체인·미션 선택 로직 단위 테스트. */
class ScheduleTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): ZonedDateTime =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone)

    @Test
    fun `매일 알람은 오늘 남은 시각으로 잡힌다`() {
        val alarm = Alarm(id = 1, hour = 7, minute = 0, days = DayOfWeek.entries.toSet())
        val next = Schedule.nextTrigger(alarm, at(2026, 12, 17, 6, 30))!!
        assertEquals(at(2026, 12, 17, 7, 0), next)
    }

    @Test
    fun `오늘 시각이 지났으면 내일로 넘어간다`() {
        val alarm = Alarm(id = 1, hour = 7, minute = 0)
        val next = Schedule.nextTrigger(alarm, at(2026, 12, 17, 7, 0))!!
        assertEquals(at(2026, 12, 18, 7, 0), next)
    }

    @Test
    fun `평일 알람은 금요일 저녁에 다음 월요일로 잡힌다`() {
        val weekdays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
        )
        val alarm = Alarm(id = 2, hour = 7, minute = 0, days = weekdays)
        // 2026-12-18 은 금요일
        val next = Schedule.nextTrigger(alarm, at(2026, 12, 18, 8, 0))!!
        assertEquals(at(2026, 12, 21, 7, 0), next)
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
    }

    @Test
    fun `한 번만 알람은 시각이 지나면 다음 날로 잡힌다`() {
        val alarm = Alarm(id = 3, hour = 7, minute = 0, days = emptySet(), oneShot = true)
        assertTrue(alarm.isOneShot)
        val next = Schedule.nextTrigger(alarm, at(2026, 12, 17, 9, 0))!!
        assertEquals(at(2026, 12, 18, 7, 0), next)
    }

    @Test
    fun `꺼진 알람은 예약하지 않는다`() {
        val alarm = Alarm(id = 4, hour = 7, minute = 0, enabled = false)
        assertNull(Schedule.nextTrigger(alarm, at(2026, 12, 17, 1, 0)))
    }

    @Test
    fun `반복 간격은 지금부터 N분 뒤`() {
        val now = 1_000_000L
        assertEquals(now + 5 * 60_000L, Schedule.nextRepeat(now, 5))
        assertEquals(now + 60_000L, Schedule.nextRepeat(now, 1))
        assertEquals(now + 10 * 60_000L, Schedule.nextRepeat(now, 10))
        // 0 이하 값은 1분으로 보정
        assertEquals(now + 60_000L, Schedule.nextRepeat(now, 0))
    }

    @Test
    fun `미션이 2종이면 1단과 최종이 다른 종류로 뽑힌다`() {
        val random = Random(42)
        repeat(50) {
            val (first, second) = Schedule.pickMissions(
                setOf(MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK), null, random
            )
            assertNotEquals(first, second)
        }
    }

    @Test
    fun `국기 미션 1종이어도 2단 구조를 유지한다`() {
        val (first, second) = Schedule.pickMissions(setOf(MissionType.FLAG_CAPITAL), null, Random(1))
        assertEquals(MissionType.FLAG_CAPITAL, first)
        assertEquals("하나뿐이면 같은 종류를 두 단계에 쓴다", MissionType.FLAG_CAPITAL, second)
    }

    @Test
    fun `미션 목록이 비어 있어도 국기·수도 퀴즈로 진행한다`() {
        val (first, second) = Schedule.pickMissions(emptySet(), null, Random(3))
        assertEquals(MissionType.FLAG_CAPITAL, first)
        assertEquals(MissionType.FLAG_CAPITAL, second)
    }

    @Test
    fun `1단 통과는 반복 예약을 건드리지 않는다`() {
        val session = Session(
            alarmId = 1,
            token = "t1",
            startedAt = 1000L,
            stage = Session.STAGE_FIRST,
            firstMission = MissionType.FLAG_CAPITAL,
            finalMission = MissionType.FLAG_CAPITAL,
            nextRepeatAt = 1000L + 5 * 60_000L,
            flag1 = "fr",
            flag2 = "jp"
        )
        val passed = session.copy(stage = Session.STAGE_FINAL)
        assertEquals(session.nextRepeatAt, passed.nextRepeatAt)
        assertEquals(session.alarmId, passed.alarmId)
        assertTrue(passed.isFinalStage)
        assertTrue(!session.isFinalStage)
    }

    @Test
    fun `요일 표시 문자열`() {
        assertEquals("매일", Alarm(id = 1, hour = 7, minute = 0).daysText)
        assertEquals(
            "평일",
            Alarm(
                id = 1, hour = 7, minute = 0,
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
            ).daysText
        )
        assertEquals("한 번만", Alarm(id = 1, hour = 7, minute = 0, days = emptySet()).daysText)
        assertEquals(
            "월·수·금",
            Alarm(id = 1, hour = 7, minute = 0, days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)).daysText
        )
    }

    @Test
    fun `테스트 알람은 1분 간격 기본값을 갖는다`() {
        val test = Schedule.testAlarm()
        assertEquals(Schedule.TEST_ALARM_ID, test.id)
        assertEquals(1, test.intervalMinutes)
        assertEquals(Difficulty.HARD, test.difficulty)
        assertNotNull(test.activeMissions)
        assertTrue(test.isOneShot)
    }
}
