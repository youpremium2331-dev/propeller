package com.hayeon.wakemission

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.mission.ShapeTemplates
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.ui.MainActivity
import com.hayeon.wakemission.ui.RingingActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import android.os.Looper

/**
 * 미션을 실제로 '그려서' 통과시키는 통합 테스트.
 * 손가락 대신 터치 이벤트를 템플릿 모양대로 흘려 넣어 캔버스 → 판정 → 콜백까지 확인한다.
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
        firstMission = MissionType.DRAW,
        finalMission = MissionType.DRAW,
        shape1 = "star",
        shape2 = "star",
        color1 = "#E5484D",
        color2 = "#2F6FE0",
        nextRepeatAt = System.currentTimeMillis() + 300_000L
    )

    private fun forceLayout(root: View, w: Int = 1080, h: Int = 1920) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
    }

    private fun findCanvas(root: View): View? {
        if (root.javaClass.simpleName == "StrokeCanvas") return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findCanvas(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun findText(root: View, text: String): TextView? {
        if (root is TextView && root.text?.toString() == text) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findText(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }

    private fun drawShape(view: View, shapeKey: String) {
        val template = ShapeTemplates.byKey(shapeKey)
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        var t = SystemClock.uptimeMillis()
        for (line in template.polylines) {
            val first = line.first()
            view.dispatchTouchEvent(
                MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, first.x * w, first.y * h, 0)
            )
            for (p in line.drop(1)) {
                t += 8
                view.dispatchTouchEvent(
                    MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, p.x * w, p.y * h, 0)
                )
            }
            t += 8
            view.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, 0f, 0f, 0))
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `1단 미션을 그려 통과하면 최종 단계로 넘어간다`() {
        val store = Store(context)
        store.saveSession(makeSession(Session.STAGE_FIRST))

        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        forceLayout(activity.window.decorView)

        val canvas = findCanvas(activity.window.decorView)
        assertNotNull("그림 캔버스가 있어야 한다", canvas)
        drawShape(canvas!!, "star")

        val confirm = findText(activity.window.decorView, "확인")
        assertNotNull("확인 버튼이 있어야 한다", confirm)
        confirm!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            "1단 통과 뒤에는 최종 단계로 바뀐다",
            Session.STAGE_FINAL, store.session()?.stage
        )
        assertTrue("앱 열기 안내가 나온다", hasText(activity.window.decorView, "앱 열기"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    @Test
    fun `최종 미션을 그려 통과하면 기상 완료 화면이 나온다`() {
        val store = Store(context)
        store.saveSession(makeSession(Session.STAGE_FINAL))

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        forceLayout(activity.window.decorView)

        val canvas = findCanvas(activity.window.decorView)
        assertNotNull("최종 미션 캔버스가 있어야 한다", canvas)
        drawShape(canvas!!, "star")

        val confirm = findText(activity.window.decorView, "확인")
        assertNotNull(confirm)
        confirm!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("기상 완료 화면", hasText(activity.window.decorView, "기상 완료"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    private fun hasText(view: View, target: String): Boolean {
        if (view is TextView && view.text?.contains(target) == true) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (hasText(view.getChildAt(i), target)) return true
            }
        }
        return false
    }

    @Suppress("unused")
    private fun difficultyRef(): Difficulty = Difficulty.HARD
}
