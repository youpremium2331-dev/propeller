package com.hayeon.wakemission

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.alarm.AlarmReceiver
import com.hayeon.wakemission.alarm.AlarmScheduler
import com.hayeon.wakemission.alarm.AlarmService
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.ui.RingingActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek

/**
 * 알람이 울리는 흐름(서비스 → 세션 → 반복 예약 → 정지)을 Robolectric 으로 확인한다.
 * 실제 소리·잠금화면·카메라는 여전히 기기에서만 확인할 수 있다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmFlowTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun newAlarm(store: Store): Alarm {
        val alarm = Alarm(
            id = store.nextAlarmId(),
            hour = 7,
            minute = 0,
            days = DayOfWeek.entries.toSet(),
            intervalMinutes = 5,
            difficulty = Difficulty.HARD,
            missions = setOf(MissionType.FLAG_CAPITAL)
        )
        store.upsert(alarm)
        return alarm
    }

    @Test
    fun `알람이 울리면 세션이 생기고 다음 반복이 예약된다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        store.clearSession()
        val alarm = newAlarm(store)

        val intent = AlarmService.startIntent(context, alarm.id, false)
        val controller = Robolectric.buildService(AlarmService::class.java, intent).create()
        controller.startCommand(0, 0)

        val session = store.session()
        assertNotNull("울리면 세션이 저장돼야 한다", session)
        assertEquals(Session.STAGE_FIRST, session!!.stage)
        assertEquals(alarm.id, session.alarmId)
        assertTrue(session.nextRepeatAt > session.startedAt)
        assertEquals(MissionType.FLAG_CAPITAL, session.firstMission)
        assertEquals(MissionType.FLAG_CAPITAL, session.finalMission)
        assertTrue("1단 국기 문제가 배정된다", session.flag1.isNotBlank())
        assertTrue("최종 국기 문제가 배정된다", session.flag2.isNotBlank())
        assertTrue("1단과 최종은 서로 다른 나라", session.flag1 != session.flag2)
        assertTrue("1단 출제 모드가 저장된다", session.quizMode1 in QuizMode.entries)
        assertTrue("최종 출제 모드가 저장된다", session.quizMode2 in QuizMode.entries)

        val shadowAm = Shadows.shadowOf(context.getSystemService(AlarmManager::class.java))
        assertTrue("반복 알람이 예약돼야 한다", shadowAm.scheduledAlarms.isNotEmpty())

        controller.destroy()
    }

    @Test
    fun `최종 미션 통과 전에는 세션이 살아 있고 통과하면 정리된다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        store.clearSession()
        val alarm = newAlarm(store)

        val controller = Robolectric.buildService(
            AlarmService::class.java, AlarmService.startIntent(context, alarm.id, false)
        ).create()
        controller.startCommand(0, 0)
        val session = store.session()!!

        // 1단 단계 변경(소리 유지) — 서비스는 계속 살아 있어야 한다.
        store.saveSession(session.copy(stage = Session.STAGE_FINAL))
        assertEquals(Session.STAGE_FINAL, store.session()!!.stage)

        val stopIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_STOP_WAKE
            putExtra(AlarmService.EXTRA_TOKEN, session.token)
        }
        controller.get().onStartCommand(stopIntent, 0, 0)

        assertNull("최종 통과 뒤 세션은 지워진다", store.session())
        assertEquals("기상 완료 기록이 1건 쌓인다", 1, store.wakeRecords().size)
        val shadowAm = Shadows.shadowOf(context.getSystemService(AlarmManager::class.java))
        // 남아 있는 것은 '내일 07:00' 정규 알람 하나뿐이어야 한다(5분 반복은 취소).
        val remaining = shadowAm.scheduledAlarms
        assertEquals("정규 알람만 남는다", 1, remaining.size)
        assertTrue(
            "반복 알람은 취소된다",
            remaining.first().triggerAtTime > System.currentTimeMillis() + 30 * 60_000L
        )

        controller.destroy()
    }

    @Test
    fun `토큰이 다르면 정지 요청을 무시한다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        store.clearSession()
        val alarm = newAlarm(store)

        val controller = Robolectric.buildService(
            AlarmService::class.java, AlarmService.startIntent(context, alarm.id, false)
        ).create()
        controller.startCommand(0, 0)

        val stopIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_STOP_WAKE
            putExtra(AlarmService.EXTRA_TOKEN, "다른-토큰")
        }
        controller.get().onStartCommand(stopIntent, 0, 0)
        assertNotNull("엉뚱한 정지 요청으로는 꺼지지 않는다", store.session())
        controller.destroy()
    }

    @Test
    fun `꺼 둔 알람은 울리지 않는다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        store.clearSession()
        val alarm = newAlarm(store).copy(enabled = false)
        store.upsert(alarm)

        val receiver = AlarmReceiver()
        val intent = Intent(AlarmScheduler.ACTION_FIRE).apply {
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmScheduler.EXTRA_REPEAT, false)
        }
        receiver.onReceive(context, intent)

        val started = Shadows.shadowOf(context as android.app.Application).nextStartedService
        assertNull("꺼 둔 알람은 서비스를 띄우지 않는다", started)
        assertNull(store.session())
    }

    @Test
    fun `테스트 알람은 1분 간격으로 잡힌다`() {
        val store = Store(context)
        store.clearSession()
        val controller = Robolectric.buildService(
            AlarmService::class.java,
            AlarmService.startIntent(context, Schedule.TEST_ALARM_ID, true)
        ).create()
        controller.startCommand(0, 0)
        val session = store.session()
        assertNotNull(session)
        assertTrue(session!!.test)
        assertEquals(60_000L, session.nextRepeatAt - session.startedAt)
        controller.destroy()
        store.clearSession()
    }

    @Test
    fun `울리는 중에 알람 화면이 만들어지고 뒤로가기로 빠져나가지 않는다`() {
        val store = Store(context)
        store.saveSession(
            Session(
                alarmId = 1,
                token = "ring-token",
                startedAt = System.currentTimeMillis(),
                stage = Session.STAGE_FIRST,
                firstMission = MissionType.FLAG_CAPITAL,
                finalMission = MissionType.FLAG_CAPITAL,
                nextRepeatAt = System.currentTimeMillis() + 300_000L,
                flag1 = "fr", flag2 = "jp"
            )
        )
        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        assertTrue(hasText(activity.window.decorView, "일어나세요"))

        activity.onBackPressedDispatcher.onBackPressed()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("뒤로가기로는 닫히지 않는다", !activity.isFinishing)

        controller.pause().stop().destroy()
        store.clearSession()
    }

    private fun hasText(view: android.view.View, target: String): Boolean {
        if (view is android.widget.TextView && view.text?.contains(target) == true) return true
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                if (hasText(view.getChildAt(i), target)) return true
            }
        }
        return false
    }
}
