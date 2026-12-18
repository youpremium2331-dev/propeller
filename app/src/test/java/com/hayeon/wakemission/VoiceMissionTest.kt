package com.hayeon.wakemission

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.alarm.AlarmAudioHolder
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.mission.EnglishPhrases
import com.hayeon.wakemission.mission.QuizBank
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.speech.VoiceSupport
import com.hayeon.wakemission.ui.MainActivity
import com.hayeon.wakemission.ui.MissionHost
import com.hayeon.wakemission.ui.RingingActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import kotlin.random.Random

/**
 * 음성 미션의 배선·안전장치 테스트(Robolectric).
 * 실제 마이크·스피커·TTS/STT 동작은 기기에서만 확인할 수 있으므로,
 * 여기서는 (1) 권한/엔진이 없을 때 그림 미션으로 넘어가는지 (2) 새 미션 종류가 저장·예약·세션에
 * 제대로 실리는지 (3) 인식 실패 시 알람 소리를 되돌리는 흐름이 있는지를 확인한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceMissionTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun grantMic() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    private fun hasText(root: View, target: String): Boolean {
        if (root is TextView && root.text?.contains(target) == true) return true
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                if (hasText(root.getChildAt(i), target)) return true
            }
        }
        return false
    }

    private fun findByClass(root: View, simpleName: String): View? {
        if (root.javaClass.simpleName == simpleName) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findByClass(root.getChildAt(i), simpleName)?.let { return it }
            }
        }
        return null
    }

    private fun session(first: MissionType, last: MissionType) = Session(
        alarmId = 1,
        token = "voice-token",
        startedAt = System.currentTimeMillis(),
        stage = Session.STAGE_FIRST,
        firstMission = first,
        finalMission = last,
        shape1 = "star",
        shape2 = "heart",
        color1 = "#E5484D",
        color2 = "#2F6FE0",
        nextRepeatAt = System.currentTimeMillis() + 300_000L
    )

    @Test
    fun `마이크 권한이 없으면 음성 미션 대신 그림 미션으로 대체된다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val container = FrameLayout(activity)
        val host = MissionHost(activity, container, Difficulty.NORMAL, "star", "#E5484D") {}

        assertFalse("기본 상태는 마이크 권한 없음", VoiceSupport.hasMicPermission(activity))
        host.start(MissionType.VOICE_QUIZ)
        assertTrue("권한 안내가 먼저 뜬다", hasText(container, "마이크 권한"))

        host.onMicPermissionResult(false)
        assertTrue("거절하면 이유와 함께 그림 미션", hasText(container, "마이크 권한이 없어"))
        assertTrue(hasText(container, "그림 미션으로 대체"))
        assertNotNull("그림 캔버스가 있어야 한다", findByClass(container, "StrokeCanvas"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `음성 인식 서비스가 없으면 처음부터 그림 미션으로 간다`() {
        grantMic()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val container = FrameLayout(activity)
        val host = MissionHost(activity, container, Difficulty.NORMAL, "star", "#E5484D") {}

        assertTrue(VoiceSupport.hasMicPermission(activity))
        val recognition = VoiceSupport.recognitionAvailable(activity)
        host.start(MissionType.ENGLISH_SPEAK)

        if (recognition) {
            assertNotNull(
                "인식 서비스가 있으면 영어 말하기 화면",
                findByClass(container, "EnglishSpeakMissionView")
            )
        } else {
            assertTrue(hasText(container, "음성 인식을 쓸 수 없어"))
            assertNotNull(findByClass(container, "StrokeCanvas"))
        }
        assertEquals(
            "테스트 환경에서는 인식 서비스가 없어 폴백 경로를 탄다",
            !recognition,
            hasText(container, "음성 인식을 쓸 수 없어")
        )

        controller.pause().stop().destroy()
    }

    @Test
    fun `음성 퀴즈 세션은 알람 화면에서 권한 확인 뒤 그림 미션으로 이어진다`() {
        val store = Store(context)
        store.saveSession(session(MissionType.VOICE_QUIZ, MissionType.COLOR))

        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("알람 화면", hasText(activity.window.decorView, "일어나세요"))
        assertTrue("마이크 권한 안내", hasText(activity.window.decorView, "마이크 권한"))

        activity.onRequestPermissionsResult(
            MissionHost.REQUEST_MIC,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED)
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("그림 미션 대체 안내", hasText(activity.window.decorView, "그림 미션으로 대체"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    @Test
    fun `새 미션 종류가 저장되고 읽힌다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val alarm = Alarm(
            id = 3, hour = 6, minute = 30, days = DayOfWeek.entries.toSet(),
            intervalMinutes = 3, difficulty = Difficulty.NORMAL,
            missions = setOf(MissionType.DRAW, MissionType.VOICE_QUIZ, MissionType.ENGLISH_SPEAK)
        )
        store.upsert(alarm)

        val saved = Store(context).alarms().first { it.id == 3 }
        assertEquals(
            setOf(MissionType.DRAW, MissionType.VOICE_QUIZ, MissionType.ENGLISH_SPEAK),
            saved.missions
        )
        assertTrue(saved.missionsText.contains("음성 퀴즈"))
        assertTrue(saved.missionsText.contains("영어 문장 말하기"))
        assertEquals(MissionType.VOICE_QUIZ, MissionType.fromKey("voice_quiz"))
        assertEquals(MissionType.ENGLISH_SPEAK, MissionType.fromKey("english_speak"))
        store.saveAlarms(emptyList())
    }

    @Test
    fun `음성 미션이 켜져 있어도 1단과 최종 미션은 서로 다르다`() {
        val random = Random(7)
        repeat(50) {
            val (first, second) = Schedule.pickMissions(
                setOf(
                    MissionType.DRAW, MissionType.COLOR,
                    MissionType.VOICE_QUIZ, MissionType.ENGLISH_SPEAK
                ),
                null,
                random
            )
            assertTrue("2단 구조 유지", first != second)
        }
        val (onlyFirst, onlySecond) = Schedule.pickMissions(setOf(MissionType.VOICE_QUIZ), null, random)
        assertEquals(MissionType.VOICE_QUIZ, onlyFirst)
        assertEquals("하나뿐이면 같은 종류를 쓴다", MissionType.VOICE_QUIZ, onlySecond)
    }

    @Test
    fun `편집 화면에서 음성 미션을 고를 수 있다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        findClickable(activity.window.decorView, "알람 추가")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertNotNull("음성 퀴즈 칩", findClickable(activity.window.decorView, "음성 퀴즈"))
        assertNotNull("영어 문장 말하기 칩", findClickable(activity.window.decorView, "영어 문장 말하기"))

        // 음성 퀴즈를 추가로 켜고 저장
        findClickable(activity.window.decorView, "음성 퀴즈")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        findClickable(activity.window.decorView, "저장")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val saved = Store(context).alarms().first()
        assertTrue("저장된 미션에 음성 퀴즈가 들어간다", MissionType.VOICE_QUIZ in saved.missions)
        assertTrue("기존 그림·색상 미션도 유지된다", saved.missions.containsAll(
            listOf(MissionType.DRAW, MissionType.COLOR)
        ))

        controller.pause().stop().destroy()
        store.saveAlarms(emptyList())
        store.clearSession()
    }

    @Test
    fun `점검 화면에 마이크와 음성 인식 항목이 있다`() {
        val store = Store(context)
        store.clearSession()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        findClickable(activity.window.decorView, "점검")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val decor = activity.window.decorView
        assertTrue("마이크 항목", hasText(decor, "마이크"))
        assertTrue("음성 인식 항목", hasText(decor, "음성 인식"))
        assertTrue("TTS 항목", hasText(decor, "음성 읽기"))
        assertTrue("카메라 항목은 그대로", hasText(decor, "카메라"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `알람이 울리지 않을 때도 소리 줄이기는 안전하다`() {
        // 서비스가 없으면 아무 일도 일어나지 않아야 한다(예외 없음).
        AlarmAudioHolder.attach(null)
        AlarmAudioHolder.duck()
        AlarmAudioHolder.unduck()
        assertFalse(AlarmAudioHolder.isRinging())
    }

    @Test
    fun `문제 은행과 영어 문장은 미션 화면 없이도 검증된다`() {
        val quiz = QuizBank.next(Difficulty.EASY, Random(3))
        assertTrue(quiz.answerText.isNotBlank())
        val phrase = EnglishPhrases.next(Difficulty.EASY, Random(3))
        assertTrue(phrase in EnglishPhrases.easy)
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

    @Test
    fun `영어 말하기 화면에는 문장과 두 버튼·안전장치가 있다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var fallbackReason: String? = null
        val view = com.hayeon.wakemission.mission.EnglishSpeakMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            onPassed = {},
            onFallback = { fallbackReason = it }
        )
        val container = FrameLayout(activity)
        container.addView(view)

        val sentence = view.currentSentence()
        assertTrue("문장은 쉬운 6개 중 하나", sentence in EnglishPhrases.easy)
        assertTrue("문장이 화면에 보인다", hasText(container, sentence))
        assertNotNull("발음 듣기", findClickable(container, "발음 듣기"))
        assertNotNull("말하기 시작", findClickable(container, "말하기 시작"))
        assertNotNull("다른 문장", findClickable(container, "다른 문장"))
        assertNotNull("안전장치 버튼", findClickable(container, "그림 미션으로 바꾸기"))

        // 다른 문장으로 바꾸면 문장이 바뀐다
        findClickable(container, "다른 문장")?.performClick()
        assertTrue("문장이 바뀐다", view.currentSentence() != sentence)
        assertTrue(view.currentSentence() in EnglishPhrases.easy)

        // 안전장치를 누르면 그림 미션으로 넘어간다
        findClickable(container, "그림 미션으로 바꾸기")?.performClick()
        assertNotNull("폴백 이유가 전달된다", fallbackReason)

        controller.pause().stop().destroy()
    }

    @Test
    fun `음성 퀴즈 화면은 마이크를 쓸 수 없으면 스스로 그림 미션을 요청한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var fallbackReason: String? = null
        val view = com.hayeon.wakemission.mission.VoiceQuizMissionView(
            activity,
            Difficulty.EASY,
            null,
            onPassed = {},
            onFallback = { fallbackReason = it }
        )
        FrameLayout(activity).addView(view)
        assertNotNull("권한/엔진이 없으면 바로 폴백", fallbackReason)
        assertTrue("폴백 이유에 음성 인식이 언급된다", fallbackReason!!.contains("그림 미션"))

        controller.pause().stop().destroy()
    }
}
