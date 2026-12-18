package com.hayeon.wakemission

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.ui.MainActivity
import com.hayeon.wakemission.ui.MissionHost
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

/**
 * 국기·수도 미션을 실제 화면에서 통과시키는 통합 테스트.
 * 음성 인식 대신 4지선다(안전장치) 화면에서 나라 → 수도 순서로 눌러
 * 캔버스 → 판정 → 단계 전환 → 기상 완료까지 확인한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissionFlowTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun makeSession(stage: Int) = Session(
        alarmId = 1,
        token = "mission-token",
        startedAt = System.currentTimeMillis(),
        stage = stage,
        firstMission = MissionType.FLAG_CAPITAL,
        finalMission = MissionType.FLAG_CAPITAL,
        nextRepeatAt = System.currentTimeMillis() + 300_000L,
        flag1 = "fr",
        flag2 = "jp"
    )

    private fun hasText(view: View, target: String): Boolean {
        if (view is TextView && view.text?.contains(target) == true) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (hasText(view.getChildAt(i), target)) return true
            }
        }
        return false
    }

    private fun findClickableExact(root: View, text: String): View? {
        if (root is TextView && root.isClickable && root.text?.toString() == text) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findClickableExact(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }

    private fun denyMic(activity: androidx.activity.ComponentActivity) {
        activity.onRequestPermissionsResult(
            MissionHost.REQUEST_MIC,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            intArrayOf(PackageManager.PERMISSION_DENIED)
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `1단 국기 미션은 권한이 없으면 4지선다로 대체되고 나라와 수도를 고르면 최종 단계로 넘어간다`() {
        Shadows.shadowOf(context as Application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val store = Store(context)
        store.saveSession(makeSession(Session.STAGE_FIRST))

        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        assertEquals("1단계 미션은 국기·수도", MissionType.FLAG_CAPITAL, store.session()?.firstMission)
        assertTrue("마이크 권한 안내", hasText(activity.window.decorView, "마이크 권한"))

        denyMic(activity)
        assertTrue("4지선다로 대체 안내", hasText(activity.window.decorView, "4지선다"))
        assertTrue("국기 질문", hasText(activity.window.decorView, "이 국기는 어느 나라일까요?"))

        val france = findClickableExact(activity.window.decorView, "프랑스")
        assertNotNull("나라 보기 버튼(프랑스)이 있어야 한다", france)
        france!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("수도 질문으로 넘어간다", hasText(activity.window.decorView, "수도는 어디일까요?"))

        val paris = findClickableExact(activity.window.decorView, "파리")
        assertNotNull("수도 보기 버튼(파리)이 있어야 한다", paris)
        paris!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            "1단 통과 뒤에는 최종 단계로 바뀐다",
            Session.STAGE_FINAL,
            store.session()?.stage
        )
        assertTrue("앱 열기 안내가 나온다", hasText(activity.window.decorView, "앱 열기"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    @Test
    fun `1단이 나라 이름 듣고 수도 맞히기 모드면 권한이 없을 때 수도 4지선다만 보여 주고 고르면 최종 단계로 넘어간다`() {
        Shadows.shadowOf(context as Application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val store = Store(context)
        store.saveSession(
            makeSession(Session.STAGE_FIRST).copy(quizMode1 = QuizMode.SPOKEN_COUNTRY)
        )

        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("마이크 권한 안내", hasText(activity.window.decorView, "마이크 권한"))

        denyMic(activity)
        assertTrue("4지선다로 대체 안내", hasText(activity.window.decorView, "4지선다"))
        assertTrue("나라 이름 듣고 수도 질문", hasText(activity.window.decorView, "프랑스의 수도는 어디일까요?"))
        assertNull(
            "나라 보기 버튼은 없어야 한다",
            findClickableExact(activity.window.decorView, "프랑스")
        )

        val paris = findClickableExact(activity.window.decorView, "파리")
        assertNotNull("수도 보기 버튼(파리)이 있어야 한다", paris)
        paris!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            "1단 통과 뒤에는 최종 단계로 바뀐다",
            Session.STAGE_FINAL,
            store.session()?.stage
        )
        assertTrue("앱 열기 안내가 나온다", hasText(activity.window.decorView, "앱 열기"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    @Test
    fun `최종 미션이 나라 이름 듣고 수도 맞히기 모드면 수도만 고르면 기상 완료 화면이 나온다`() {
        Shadows.shadowOf(context as Application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val store = Store(context)
        store.saveSession(
            makeSession(Session.STAGE_FINAL).copy(quizMode2 = QuizMode.SPOKEN_COUNTRY)
        )

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("최종 미션 화면", hasText(activity.window.decorView, "최종 미션"))
        denyMic(activity)
        assertTrue("최종 수도 질문", hasText(activity.window.decorView, "일본의 수도는 어디일까요?"))
        assertNull(
            "최종 나라 보기 버튼은 없어야 한다",
            findClickableExact(activity.window.decorView, "일본")
        )

        val tokyo = findClickableExact(activity.window.decorView, "도쿄")
        assertNotNull("최종 수도 보기(도쿄)", tokyo)
        tokyo!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("기상 완료 화면", hasText(activity.window.decorView, "기상 완료"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    @Test
    fun `최종 국기 미션을 나라와 수도 순서로 고르면 기상 완료 화면이 나온다`() {
        Shadows.shadowOf(context as Application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val store = Store(context)
        store.saveSession(makeSession(Session.STAGE_FINAL))

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("최종 미션 화면", hasText(activity.window.decorView, "최종 미션"))
        denyMic(activity)
        assertTrue("최종 나라 질문", hasText(activity.window.decorView, "이 국기는 어느 나라일까요?"))

        val japan = findClickableExact(activity.window.decorView, "일본")
        assertNotNull("최종 나라 보기(일본)", japan)
        japan!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val tokyo = findClickableExact(activity.window.decorView, "도쿄")
        assertNotNull("최종 수도 보기(도쿄)", tokyo)
        tokyo!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("기상 완료 화면", hasText(activity.window.decorView, "기상 완료"))

        controller.pause().stop().destroy()
        store.clearSession()
    }
}
