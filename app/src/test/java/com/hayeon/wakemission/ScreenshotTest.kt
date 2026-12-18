package com.hayeon.wakemission

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.ui.MainActivity
import com.hayeon.wakemission.ui.RingingActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek

/**
 * 화면을 PNG 로 찍어 확인하기 위한 도구(항상 통과).
 * 실기기 화면은 아니고 Robolectric 이 그린 레이아웃이다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    private val outDir = File("/workspace/wake-mission-alarm/docs/screens")

    private fun capture(view: View, name: String) {
        val w = 1080
        val h = 2160
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        outDir.mkdirs()
        File(outDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, name).length() > 1000)
    }

    /** ScrollView 안쪽 전체를 한 장에 담는다. */
    private fun captureScroll(root: View, name: String) {
        val scroll = findScroll(root) ?: return capture(root, name)
        val content = (scroll as android.view.ViewGroup).getChildAt(0) ?: return capture(root, name)
        val w = 1080
        content.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val h = content.measuredHeight.coerceAtMost(4200)
        content.layout(0, 0, w, h)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(android.graphics.Color.parseColor("#0E1116"))
        content.draw(canvas)
        outDir.mkdirs()
        File(outDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, name).length() > 1000)
    }

    private fun findScroll(root: View): View? {
        if (root is android.widget.ScrollView) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                findScroll(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    @Test
    fun `주요 화면 캡처`() {
        val store = Store(ApplicationProvider.getApplicationContext())
        store.saveAlarms(
            listOf(
                Alarm(1, 6, 40, DayOfWeek.entries.toSet(), intervalMinutes = 5,
                    difficulty = Difficulty.HARD, missions = setOf(MissionType.DRAW, MissionType.COLOR)),
                Alarm(2, 7, 30, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                    intervalMinutes = 3, difficulty = Difficulty.NORMAL,
                    missions = setOf(MissionType.DRAW))
            )
        )
        store.clearSession()

        val list = Robolectric.buildActivity(MainActivity::class.java).setup()
        capture(list.get().window.decorView, "1-list.png")
        list.pause().stop().destroy()

        store.saveSession(
            Session(
                alarmId = 1, token = "shot", startedAt = System.currentTimeMillis(),
                stage = Session.STAGE_FIRST, firstMission = MissionType.DRAW,
                finalMission = MissionType.COLOR, shape1 = "star", shape2 = "heart",
                color1 = "#E5484D", color2 = "#2F6FE0",
                nextRepeatAt = System.currentTimeMillis() + 300_000L
            )
        )
        val ringing = Robolectric.buildActivity(RingingActivity::class.java).setup()
        capture(ringing.get().window.decorView, "2-ringing-draw.png")
        ringing.pause().stop().destroy()

        // 최종 미션 화면
        store.saveSession(
            Session(
                alarmId = 1, token = "shot2", startedAt = System.currentTimeMillis(),
                stage = Session.STAGE_FINAL, firstMission = MissionType.COLOR,
                finalMission = MissionType.DRAW, shape1 = "circle", shape2 = "duck",
                color1 = "#E5484D", color2 = "#2F6FE0",
                nextRepeatAt = System.currentTimeMillis() + 300_000L
            )
        )
        val finalScreen = Robolectric.buildActivity(MainActivity::class.java).setup()
        capture(finalScreen.get().window.decorView, "3-final-draw.png")
        finalScreen.pause().stop().destroy()
        store.clearSession()

        // 알람 추가 화면
        val editor = Robolectric.buildActivity(MainActivity::class.java).setup()
        val addButton = findClickableText(editor.get().window.decorView, "알람 추가")
        addButton?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        captureScroll(editor.get().window.decorView, "4-editor.png")
        editor.pause().stop().destroy()

        // 점검 화면
        val check = Robolectric.buildActivity(MainActivity::class.java).setup()
        findClickableText(check.get().window.decorView, "점검")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        captureScroll(check.get().window.decorView, "5-check.png")
        check.pause().stop().destroy()

        // 영어 문장 말하기 미션 화면(v0.2.0)
        val voice = Robolectric.buildActivity(MainActivity::class.java).setup()
        val voiceActivity = voice.get()
        val voiceBox = android.widget.FrameLayout(voiceActivity)
        voiceBox.setBackgroundColor(android.graphics.Color.parseColor("#0E1116"))
        voiceBox.addView(
            com.hayeon.wakemission.mission.EnglishSpeakMissionView(
                voiceActivity,
                Difficulty.EASY,
                null,
                onPassed = {},
                onFallback = {}
            )
        )
        capture(voiceBox, "6-english-mission.png")
        voice.pause().stop().destroy()

        // 음성 퀴즈 미션 화면(v0.2.0) — 실제 기기에서는 TTS 가 문제를 읽어 준다.
        val quizActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val quizBox = android.widget.FrameLayout(quizActivity)
        quizBox.setBackgroundColor(android.graphics.Color.parseColor("#0E1116"))
        quizBox.addView(
            com.hayeon.wakemission.mission.VoiceQuizMissionView(
                quizActivity,
                Difficulty.HARD,
                null,
                onPassed = {},
                onFallback = {}
            )
        )
        capture(quizBox, "7-voice-quiz.png")
    }

    private fun findClickableText(root: View, text: String): View? {
        if (root is android.widget.TextView && root.isClickable && root.text?.contains(text) == true) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                findClickableText(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }
}
