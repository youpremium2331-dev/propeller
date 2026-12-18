package com.hayeon.wakemission

import android.app.AlarmManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** 편집 화면·점검 화면이 실제로 만들어지고 동작하는지 확인한다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorAndCheckScreenTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun findText(root: View, text: String): TextView? {
        if (root is TextView && root.text?.toString()?.contains(text) == true) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findText(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }

    private fun findClickable(root: View, text: String): View? {
        if (root is TextView && root.isClickable && root.text?.toString()?.contains(text) == true) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findClickable(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }

    private fun click(root: View, text: String): Boolean {
        val v = findClickable(root, text) ?: return false
        v.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return true
    }

    @Test
    fun `알람 추가 화면에서 저장하면 알람이 생기고 예약된다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        store.clearSession()

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        assertTrue("알람 추가 버튼", click(activity.window.decorView, "알람 추가"))

        // 편집 화면의 주요 요소가 만들어졌는지
        val decor = activity.window.decorView
        assertTrue("시간 선택", findText(decor, "반복 요일") != null)
        assertTrue("간격", findText(decor, "계속 울리는 간격") != null)
        assertTrue("난이도", findText(decor, "미션 난이도") != null)

        assertTrue("저장", click(decor, "저장"))

        val alarms = Store(context).alarms()
        assertEquals(1, alarms.size)
        val alarm = alarms.first()
        assertEquals(com.hayeon.wakemission.model.Difficulty.HARD, alarm.difficulty)
        assertEquals(5, alarm.intervalMinutes)
        assertEquals("새 알람의 기본 미션은 국기·수도 퀴즈 하나", 1, alarm.activeMissions.size)
        assertEquals(
            setOf(com.hayeon.wakemission.model.MissionType.FLAG_CAPITAL),
            alarm.missions
        )

        val shadowAm = Shadows.shadowOf(context.getSystemService(AlarmManager::class.java))
        assertNotNull("저장하면 예약된다", shadowAm.nextScheduledAlarm)

        controller.pause().stop().destroy()
        store.saveAlarms(emptyList())
    }

    @Test
    fun `한 번만 알람을 고르면 요일이 비워진다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        click(activity.window.decorView, "알람 추가")
        assertTrue(click(activity.window.decorView, "한 번만"))
        assertTrue(click(activity.window.decorView, "저장"))

        val alarm = Store(context).alarms().first()
        assertTrue(alarm.days.isEmpty())
        assertTrue(alarm.isOneShot)
        assertEquals("한 번만", alarm.daysText)

        controller.pause().stop().destroy()
        store.saveAlarms(emptyList())
    }

    @Test
    fun `점검 화면이 열리고 1분 테스트 알람이 예약된다`() {
        val store = Store(context)
        store.clearSession()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        assertTrue(click(activity.window.decorView, "점검"))
        val decor = activity.window.decorView
        assertTrue("배터리 항목", findText(decor, "배터리 최적화") != null)
        assertTrue("정확한 알람 항목", findText(decor, "정확한 알람") != null)
        assertTrue("마이크 항목", findText(decor, "마이크") != null)
        assertTrue("국기·수도 항목", findText(decor, "국기·수도") != null)
        assertTrue("카메라 항목은 없다", findText(decor, "카메라") == null)
        assertTrue("색상 미션 항목도 없다", findText(decor, "색상 미션") == null)
        assertTrue("강제 종료 경고", findText(decor, "강제 종료") != null)

        assertTrue(click(decor, "1분 뒤 테스트 알람 울리기"))
        val shadowAm = Shadows.shadowOf(context.getSystemService(AlarmManager::class.java))
        val scheduled = shadowAm.scheduledAlarms
        assertTrue("테스트 알람이 예약된다", scheduled.isNotEmpty())
        val inOneMinute = System.currentTimeMillis() + 60_000L
        assertTrue(
            "1분 뒤로 잡힌다",
            scheduled.any { kotlin.math.abs(it.triggerAtTime - inOneMinute) < 30_000L }
        )

        controller.pause().stop().destroy()
    }
}
