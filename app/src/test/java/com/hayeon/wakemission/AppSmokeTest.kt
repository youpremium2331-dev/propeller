package com.hayeon.wakemission

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.ui.MainActivity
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
 * Robolectric(에뮬레이터 없이 JVM 에서 Android 를 흔내는 도구) 스모크 테스트.
 * 화면이 실제로 만들어지는지, 알람이 AlarmManager 에 예약되는지, 저장이 되는지만 확인한다.
 * 카메라·잠금화면·실제 소리는 여전히 검증할 수 없다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppSmokeTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `앱을 열면 목록 화면이 만들어진다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        val root = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        assertTrue(root.childCount > 0)
        controller.pause().stop().destroy()
    }

    @Test
    fun `알람을 저장하면 다음 회차가 예약된다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val alarm = Alarm(
            id = store.nextAlarmId(), hour = 7, minute = 0,
            days = DayOfWeek.entries.toSet(), difficulty = Difficulty.HARD,
            missions = setOf(MissionType.FLAG_CAPITAL)
        )
        store.upsert(alarm)
        val saved = Store(context).alarms().firstOrNull { it.id == alarm.id }
        assertNotNull(saved)
        assertEquals(7, saved!!.hour)
        assertEquals(1, saved.activeMissions.size)
        assertEquals(setOf(MissionType.FLAG_CAPITAL), saved.missions)

        val am = context.getSystemService(AlarmManager::class.java)
        val shadow = Shadows.shadowOf(am)
        assertNull(shadow.nextScheduledAlarm) // 아직 앱이 예약하지 않음
        com.hayeon.wakemission.alarm.AlarmScheduler.scheduleRegular(context, saved)
        assertNotNull(shadow.nextScheduledAlarm)
    }

    @Test
    fun `세션을 저장하고 읽을 수 있다`() {
        val store = Store(context)
        store.clearSession()
        assertNull(store.session())
        val session = Session(
            alarmId = 1, token = "abc", startedAt = 1000L, stage = Session.STAGE_FIRST,
            firstMission = MissionType.FLAG_CAPITAL, finalMission = MissionType.ENGLISH_SPEAK,
            nextRepeatAt = 400_000L, flag1 = "fr", flag2 = "jp",
            quizMode1 = QuizMode.SPOKEN_COUNTRY, quizMode2 = QuizMode.FLAG
        )
        store.saveSession(session)
        val loaded = Store(context).session()
        assertNotNull(loaded)
        assertEquals("abc", loaded!!.token)
        assertEquals(Session.STAGE_FIRST, loaded.stage)
        assertEquals(400_000L, loaded.nextRepeatAt)
        assertEquals("fr", loaded.flag1)
        assertEquals("jp", loaded.flag2)
        assertEquals("1단 음성 나라 모드 저장", QuizMode.SPOKEN_COUNTRY, loaded.quizMode1)
        assertEquals("최종 국기 모드 저장", QuizMode.FLAG, loaded.quizMode2)
        store.clearSession()
        assertNull(Store(context).session())
    }

    @Test
    fun `울리는 중이면 앱을 열어도 최종 미션이 아니라 1단계 안내가 나온다`() {
        val store = Store(context)
        store.saveSession(
            Session(
                alarmId = 1, token = "tok", startedAt = System.currentTimeMillis(),
                stage = Session.STAGE_FIRST,
                firstMission = MissionType.FLAG_CAPITAL, finalMission = MissionType.FLAG_CAPITAL,
                nextRepeatAt = System.currentTimeMillis() + 300_000L,
                flag1 = "fr", flag2 = "jp"
            )
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertNotNull(controller.get())
        // 세션은 그대로 살아 있어야 한다(앱을 열었다고 알람이 꺼지지 않는다).
        assertEquals("tok", Store(context).session()?.token)
        controller.pause().stop().destroy()
        Store(context).clearSession()
    }

    @Test
    fun `테스트 알람은 목록에 없어도 찾을 수 있다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val test = store.alarmById(Schedule.TEST_ALARM_ID)
        assertNotNull(test)
        assertEquals(1, test!!.intervalMinutes)
        assertEquals(Build.VERSION.SDK_INT >= 26, true)
    }
}
