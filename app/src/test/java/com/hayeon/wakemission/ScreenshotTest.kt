package com.hayeon.wakemission

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.mission.EnglishSpeakMissionView
import com.hayeon.wakemission.mission.FlagCapitalMissionView
import com.hayeon.wakemission.mission.FlagChoiceMissionView
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.ui.MainActivity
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

    private fun box(activity: MainActivity): FrameLayout = FrameLayout(activity).apply {
        setBackgroundColor(android.graphics.Color.parseColor("#0E1116"))
        setPadding(24, 24, 24, 24)
    }

    @Test
    fun `주요 화면 캡처`() {
        val store = Store(ApplicationProvider.getApplicationContext())
        store.saveAlarms(
            listOf(
                Alarm(
                    1, 6, 40, DayOfWeek.entries.toSet(), intervalMinutes = 5,
                    difficulty = Difficulty.HARD, missions = setOf(MissionType.FLAG_CAPITAL)
                ),
                Alarm(
                    2, 7, 30, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                    intervalMinutes = 3, difficulty = Difficulty.NORMAL,
                    missions = setOf(MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK)
                )
            )
        )
        store.clearSession()

        val list = Robolectric.buildActivity(MainActivity::class.java).setup()
        capture(list.get().window.decorView, "1-list.png")
        list.pause().stop().destroy()

        // 국기 & 수도 음성 퀴즈 화면(v0.3.0) — 실제 기기에서는 TTS 가 문제를 읽어 준다.
        val quizActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val quizBox = box(quizActivity)
        quizBox.addView(
            FlagCapitalMissionView(
                quizActivity,
                Difficulty.NORMAL,
                null,
                flagCode = "fr",
                onPassed = {},
                onFallback = {},
                autoStart = false,
                voiceAvailableOverride = true
            )
        )
        capture(quizBox, "2-flag-quiz.png")
        quizActivity.finish()

        // 최종 단계용 다른 나라(일본)
        val finalActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val finalBox = box(finalActivity)
        finalBox.addView(
            FlagCapitalMissionView(
                finalActivity,
                Difficulty.NORMAL,
                null,
                flagCode = "jp",
                onPassed = {},
                onFallback = {},
                autoStart = false,
                voiceAvailableOverride = true
            )
        )
        capture(finalBox, "3-flag-quiz-jp.png")
        finalActivity.finish()

        // v0.4.0 신규: 나라 이름 듣고 수도 맞히기 화면 — 국기 없이 음성 문제 카드와 질문을 보여 준다.
        val spokenActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val spokenBox = box(spokenActivity)
        spokenBox.addView(
            FlagCapitalMissionView(
                spokenActivity,
                Difficulty.NORMAL,
                null,
                flagCode = "fr",
                quizMode = QuizMode.SPOKEN_COUNTRY,
                onPassed = {},
                onFallback = {},
                autoStart = false,
                voiceAvailableOverride = true
            )
        )
        capture(spokenBox, "8-spoken-country.png")
        spokenActivity.finish()

        // 4지선다 안전장치 화면
        val choiceActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val choiceBox = box(choiceActivity)
        choiceBox.addView(
            FlagChoiceMissionView(
                choiceActivity,
                Difficulty.NORMAL,
                flagCode = "fr",
                reason = "음성 인식이 3번 연속 실패해서 4지선다로 바꿨어요",
                onPassed = {}
            )
        )
        capture(choiceBox, "4-flag-choice.png")
        choiceActivity.finish()

        // 알람 추가 화면
        val editor = Robolectric.buildActivity(MainActivity::class.java).setup()
        val addButton = findClickableText(editor.get().window.decorView, "알람 추가")
        addButton?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        captureScroll(editor.get().window.decorView, "5-editor.png")
        editor.pause().stop().destroy()

        // 점검 화면
        val check = Robolectric.buildActivity(MainActivity::class.java).setup()
        findClickableText(check.get().window.decorView, "점검")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        captureScroll(check.get().window.decorView, "6-check.png")
        check.pause().stop().destroy()

        // 영어 문장 말하기 미션 화면(선택 옵션)
        val voice = Robolectric.buildActivity(MainActivity::class.java).setup()
        val voiceActivity = voice.get()
        val voiceBox = box(voiceActivity)
        voiceBox.addView(
            EnglishSpeakMissionView(
                voiceActivity,
                Difficulty.EASY,
                null,
                onPassed = {},
                onFallback = {}
            )
        )
        capture(voiceBox, "7-english-mission.png")
        voice.pause().stop().destroy()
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
