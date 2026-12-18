package com.hayeon.wakemission

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.speech.SpeechRecognizer
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hayeon.wakemission.alarm.AlarmAudioHolder
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.mission.EnglishPhrases
import com.hayeon.wakemission.mission.FlagCapitalMissionView
import com.hayeon.wakemission.mission.FlagChoiceMissionView
import com.hayeon.wakemission.mission.FlagImages
import com.hayeon.wakemission.mission.FlagQuizBank
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.QuizMode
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
 * 국기·수도 음성 퀴즈의 배선·안전장치 테스트(Robolectric).
 * 실제 마이크·스피커·TTS/STT 동작은 기기에서만 확인할 수 있으므로,
 * 여기서는 (1) 권한/엔진이 없을 때 4지선다로 넘어가는지 (2) 국기 문제 하나를 한 번에 말했을 때 통과하는지
 * (3) 인식이 3번 실패하면 4지선다로 전환하는지 (4) 4지선다 화면이 동작하는지
 * (5) 새 미션 종류·구버전 데이터 이행이 저장되는지를 확인한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceMissionTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun grantMic() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    private fun denyMic() {
        Shadows.shadowOf(context as Application).denyPermissions(Manifest.permission.RECORD_AUDIO)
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

    private fun findClickable(root: View, text: String): View? {
        if (root is TextView && root.isClickable && root.text?.toString()?.contains(text) == true) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findClickable(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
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

    private fun session(
        first: MissionType,
        last: MissionType,
        flag1: String = "fr",
        flag2: String = "jp",
        mode1: QuizMode = QuizMode.FLAG,
        mode2: QuizMode = QuizMode.FLAG
    ) = Session(
        alarmId = 1,
        token = "flag-token",
        startedAt = System.currentTimeMillis(),
        stage = Session.STAGE_FIRST,
        firstMission = first,
        finalMission = last,
        nextRepeatAt = System.currentTimeMillis() + 300_000L,
        flag1 = flag1,
        flag2 = flag2,
        quizMode1 = mode1,
        quizMode2 = mode2
    )

    @Test
    fun `마이크 권한이 없으면 국기 미션 대신 4지선다 화면으로 대체된다`() {
        denyMic()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val container = FrameLayout(activity)
        val host = MissionHost(activity, container, Difficulty.NORMAL, "fr") {}

        assertFalse("기본 상태는 마이크 권한 없음", VoiceSupport.hasMicPermission(activity))
        host.start(MissionType.FLAG_CAPITAL)
        assertTrue("권한 안내가 먼저 뜬다", hasText(container, "마이크 권한"))

        host.onMicPermissionResult(false)
        assertTrue("거절하면 이유와 함께 4지선다", hasText(container, "마이크 권한이 없어"))
        assertTrue(hasText(container, "4지선다로 대체"))
        assertNotNull("4지선다 국기 화면이 있어야 한다", findByClass(container, "FlagChoiceMissionView"))
        assertNotNull("국기 이미지가 있어야 한다", findByClass(container, "ImageView"))
        assertNull(findByClass(container, "StrokeCanvas"))

        controller.pause().stop().destroy()
    }

    private fun assertNull(value: Any?) {
        assertTrue("null 이어야 한다", value == null)
    }

    private fun assertNull(message: String, value: Any?) {
        assertTrue(message, value == null)
    }

    @Test
    fun `음성 인식 서비스가 없으면 처음부터 4지선다로 간다`() {
        grantMic()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val container = FrameLayout(activity)
        val host = MissionHost(activity, container, Difficulty.NORMAL, "fr") {}

        assertTrue(VoiceSupport.hasMicPermission(activity))
        val recognition = VoiceSupport.recognitionAvailable(activity)
        host.start(MissionType.FLAG_CAPITAL)

        if (recognition) {
            assertNotNull(
                "인식 서비스가 있으면 국기 음성 퀴즈 화면",
                findByClass(container, "FlagCapitalMissionView")
            )
        } else {
            assertTrue(hasText(container, "음성 인식을 쓸 수 없어"))
            assertNotNull(findByClass(container, "FlagChoiceMissionView"))
        }
        assertEquals(
            "테스트 환경에서는 인식 서비스가 없어 폴백 경로를 탄다",
            !recognition,
            hasText(container, "음성 인식을 쓸 수 없어")
        )

        controller.pause().stop().destroy()
    }

    @Test
    fun `국기·수도 세션은 알람 화면에서 권한 확인 뒤 4지선다로 이어진다`() {
        denyMic()
        val store = Store(context)
        store.saveSession(session(MissionType.FLAG_CAPITAL, MissionType.FLAG_CAPITAL))

        val controller = Robolectric.buildActivity(RingingActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("알람 화면", hasText(activity.window.decorView, "일어나세요"))
        assertTrue("마이크 권한 안내", hasText(activity.window.decorView, "마이크 권한"))

        activity.onRequestPermissionsResult(
            MissionHost.REQUEST_MIC,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            intArrayOf(PackageManager.PERMISSION_DENIED)
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("4지선다 대체 안내", hasText(activity.window.decorView, "4지선다"))
        assertNotNull("프랑스 보기 버튼", findClickableExact(activity.window.decorView, "프랑스"))

        controller.pause().stop().destroy()
        store.clearSession()
    }

    @Test
    fun `국기 미션 화면에는 큰 국기와 질문과 다시 듣기와 4지선다 버튼이 있다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "fr",
            onPassed = {},
            onFallback = {},
            autoStart = false,
            voiceAvailableOverride = true
        )
        val container = FrameLayout(activity)
        container.addView(view)

        assertEquals("프랑스", view.currentQuestion().country)
        assertEquals("파리", view.currentQuestion().capital)
        assertTrue("화면 제목", hasText(container, "국기·수도 퀴즈"))
        assertTrue("질문 문장", hasText(container, "이 국기는 어느 나라일까요?"))
        assertNotNull("국기 이미지", findByClass(container, "ImageView"))
        assertNotNull("다시 듣기", findClickable(container, "다시 듣기"))
        assertNotNull("4지선다로 풀기", findClickable(container, "4지선다로 풀기"))

        val flagView = findByClass(container, "ImageView") as ImageView
        assertNotNull("국기 이미지 리소스가 붙어 있다", flagView.drawable)

        controller.pause().stop().destroy()
    }

    @Test
    fun `국기 30개 나라 모두 그림 리소스가 있다`() {
        for (question in FlagQuizBank.questions) {
            val id = FlagImages.resId(context, question.code)
            assertTrue("${question.country}(${question.code}) 국기 리소스", id != 0)
        }
    }

    @Test
    fun `나라만 말하면 수도 질문으로 넘어가고 수도까지 말하면 통과한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var passedScore: Double? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "fr",
            onPassed = { passedScore = it },
            onFallback = {},
            autoStart = false,
            voiceAvailableOverride = true
        )
        FrameLayout(activity).addView(view)

        view.submitTranscripts(listOf("프랑스"))
        assertEquals("수도 단계로 넘어간다", FlagCapitalMissionView.Phase.CAPITAL, view.currentPhase())
        assertTrue("아직 통과 전", passedScore == null)
        assertTrue("수도 질문", hasText(view, "수도는 어디일까요?"))

        view.submitTranscripts(listOf("Paris"))
        assertEquals(1.0, passedScore ?: 0.0, 0.0001)

        controller.pause().stop().destroy()
    }

    @Test
    fun `프랑스 파리처럼 한 번에 말하면 두 단계를 한꺼번에 통과한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var passedScore: Double? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "fr",
            onPassed = { passedScore = it },
            onFallback = {},
            autoStart = false,
            voiceAvailableOverride = true
        )
        FrameLayout(activity).addView(view)

        view.submitTranscripts(listOf("프랑스 파리"))
        assertEquals("한 번에 통과", 1.0, passedScore ?: 0.0, 0.0001)
        assertTrue(hasText(view, "정답"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `음성 인식이 3번 연속 실패하면 4지선다로 전환한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var fallbackReason: String? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "fr",
            onPassed = {},
            onFallback = { fallbackReason = it },
            autoStart = false,
            voiceAvailableOverride = true
        )
        FrameLayout(activity).addView(view)

        view.onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
        assertTrue("1번째 실패는 아직 폴백 전", fallbackReason == null)
        view.onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
        assertTrue("2번째 실패도 아직 폴백 전", fallbackReason == null)
        view.onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
        assertNotNull("3번째 실패에서 4지선다로 전환", fallbackReason)
        assertTrue("폴백 이유에 4지선다", fallbackReason!!.contains("4지선다"))
        assertTrue("폴백 이유가 비어 있지 않다", fallbackReason!!.length > 4)

        controller.pause().stop().destroy()
    }

    @Test
    fun `4지선다 화면은 나라 4개와 수도 4개를 보여 주고 맞히면 통과한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var passed = false
        val view = FlagChoiceMissionView(
            activity,
            Difficulty.NORMAL,
            flagCode = "fr",
            reason = "테스트",
            onPassed = { passed = true },
            random = Random(7)
        )
        val container = FrameLayout(activity)
        container.addView(view)

        assertEquals("나라 보기 4개", 4, view.currentOptions().size)
        assertTrue("정답 나라 포함", "프랑스" in view.currentOptions())
        assertEquals(FlagChoiceMissionView.Phase.COUNTRY, view.currentPhase())

        // 오답을 눌러도 통과하지 않는다
        val wrong = view.currentOptions().first { it != "프랑스" }
        findClickableExact(container, wrong)!!.performClick()
        assertFalse("오답은 통과 아님", passed)
        assertEquals("아직 나라 단계", FlagChoiceMissionView.Phase.COUNTRY, view.currentPhase())

        findClickableExact(container, "프랑스")!!.performClick()
        assertEquals("수도 단계", FlagChoiceMissionView.Phase.CAPITAL, view.currentPhase())
        assertEquals("수도 보기 4개", 4, view.currentOptions().size)
        assertTrue("정답 수도 포함", "파리" in view.currentOptions())
        assertFalse("아직 통과 전", passed)

        findClickableExact(container, "파리")!!.performClick()
        assertTrue("수도까지 맞히면 통과", passed)

        controller.pause().stop().destroy()
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기 화면은 국기 없이 질문과 음성 문제를 보여 주고 수도만 받는다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var passedScore: Double? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "fr",
            quizMode = QuizMode.SPOKEN_COUNTRY,
            onPassed = { passedScore = it },
            onFallback = {},
            autoStart = false,
            voiceAvailableOverride = true
        )
        val container = FrameLayout(activity)
        container.addView(view)

        assertEquals(QuizMode.SPOKEN_COUNTRY, view.currentMode())
        assertEquals(FlagCapitalMissionView.Phase.CAPITAL, view.currentPhase())
        assertEquals("프랑스", view.currentQuestion().country)
        assertTrue("화면 제목", hasText(container, "나라 이름 듣고 수도 맞히기"))
        assertTrue("질문 문장", hasText(container, "프랑스의 수도는 어디일까요?"))
        assertTrue("음성 문제 표시", hasText(container, "음성 문제"))
        assertNull("국기 이미지는 미리 보여 주지 않는다", findByClass(container, "ImageView"))
        assertNotNull("다시 듣기", findClickable(container, "다시 듣기"))
        assertNotNull("4지선다로 풀기", findClickable(container, "4지선다로 풀기"))

        // 나라 이름만 말하면 수도가 아니므로 통과하지 못한다.
        view.submitTranscripts(listOf("프랑스"))
        assertNull("나라 이름만으로는 통과하지 않는다", passedScore)

        // 수도만 말하면 통과한다(한국어).
        view.submitTranscripts(listOf("파리"))
        assertEquals("수도까지 말하면 통과", 1.0, passedScore ?: 0.0, 0.0001)

        controller.pause().stop().destroy()
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기는 영어 수도와 한 번에 말한 답도 인정한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var passedScore: Double? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "jp",
            quizMode = QuizMode.SPOKEN_COUNTRY,
            onPassed = { passedScore = it },
            onFallback = {},
            autoStart = false,
            voiceAvailableOverride = true
        )
        FrameLayout(activity).addView(view)

        assertTrue("일본 질문", hasText(view, "일본의 수도는 어디일까요?"))
        view.submitTranscripts(listOf("Tokyo"))
        assertEquals("영어 수도 정답", 1.0, passedScore ?: 0.0, 0.0001)
        controller.pause().stop().destroy()
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기 4지선다는 수도 보기 4개를 바로 보여 주고 맞히면 통과한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var passed = false
        val view = FlagChoiceMissionView(
            activity,
            Difficulty.NORMAL,
            flagCode = "fr",
            quizMode = QuizMode.SPOKEN_COUNTRY,
            reason = "음성 인식이 3번 연속 실패해서 4지선다로 바꿨어요",
            onPassed = { passed = true },
            random = Random(7)
        )
        val container = FrameLayout(activity)
        container.addView(view)

        assertEquals(QuizMode.SPOKEN_COUNTRY, view.currentMode())
        assertEquals("처음부터 수도 단계", FlagChoiceMissionView.Phase.CAPITAL, view.currentPhase())
        assertEquals("수도 보기 4개", 4, view.currentOptions().size)
        assertTrue("정답 수도 포함", "파리" in view.currentOptions())
        assertTrue("질문 문장", hasText(container, "프랑스의 수도는 어디일까요?"))
        assertNull("국기 이미지는 보여 주지 않는다", findByClass(container, "ImageView"))
        assertNull("나라 보기 버튼은 없다", findClickableExact(container, "프랑스"))

        val wrong = view.currentOptions().first { it != "파리" }
        findClickableExact(container, wrong)!!.performClick()
        assertFalse("오답은 통과 아님", passed)
        assertEquals("아직 수도 단계", FlagChoiceMissionView.Phase.CAPITAL, view.currentPhase())

        findClickableExact(container, "파리")!!.performClick()
        assertTrue("수도까지 맞히면 통과", passed)

        controller.pause().stop().destroy()
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기 모드도 인식이 3번 연속 실패하면 4지선다로 전환한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var fallbackReason: String? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.NORMAL,
            null,
            flagCode = "fr",
            quizMode = QuizMode.SPOKEN_COUNTRY,
            onPassed = {},
            onFallback = { fallbackReason = it },
            autoStart = false,
            voiceAvailableOverride = true
        )
        FrameLayout(activity).addView(view)

        view.onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
        view.onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
        assertNull("2번째까지는 아직 폴백 전", fallbackReason)
        view.onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
        assertNotNull("3번째 실패에서 4지선다로 전환", fallbackReason)
        assertTrue("폴백 이유에 4지선다", fallbackReason!!.contains("4지선다"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `나라 이름 듣고 수도 맞히기 모드는 마이크 권한이 없으면 수도 4지선다로 대체된다`() {
        denyMic()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val container = FrameLayout(activity)
        val host = MissionHost(
            activity,
            container,
            Difficulty.NORMAL,
            "fr",
            QuizMode.SPOKEN_COUNTRY
        ) {}

        host.start(MissionType.FLAG_CAPITAL)
        assertTrue("권한 안내가 먼저 뜬다", hasText(container, "마이크 권한"))

        host.onMicPermissionResult(false)
        val choice = findByClass(container, "FlagChoiceMissionView") as? FlagChoiceMissionView
        assertNotNull("4지선다 수도 화면으로 대체", choice)
        assertEquals(QuizMode.SPOKEN_COUNTRY, choice!!.currentMode())
        assertEquals(FlagChoiceMissionView.Phase.CAPITAL, choice.currentPhase())
        assertNotNull("수도 보기 버튼(파리)", findClickableExact(container, "파리"))
        assertNull("나라 보기 버튼은 없다", findClickableExact(container, "프랑스"))
        assertTrue("질문 문장", hasText(container, "프랑스의 수도는 어디일까요?"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `새 미션 종류가 저장되고 읽히며 옛 미션 키는 국기·수도로 매핑된다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val alarm = Alarm(
            id = 3, hour = 6, minute = 30, days = DayOfWeek.entries.toSet(),
            intervalMinutes = 3, difficulty = Difficulty.NORMAL,
            missions = setOf(MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK)
        )
        store.upsert(alarm)

        val saved = Store(context).alarms().first { it.id == 3 }
        assertEquals(
            setOf(MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK),
            saved.missions
        )
        assertTrue(saved.missionsText.contains("국기·수도 퀴즈"))
        assertTrue(saved.missionsText.contains("영어 문장 말하기"))
        assertEquals(MissionType.FLAG_CAPITAL, MissionType.fromKey("flag_capital"))
        assertEquals(MissionType.ENGLISH_SPEAK, MissionType.fromKey("english_speak"))
        assertEquals("옛 그림 미션", MissionType.FLAG_CAPITAL, MissionType.fromKey("draw"))
        assertEquals("옛 색상 미션", MissionType.FLAG_CAPITAL, MissionType.fromKey("color"))
        assertEquals("옛 음성 퀴즈", MissionType.FLAG_CAPITAL, MissionType.fromKey("voice_quiz"))
        assertEquals("알 수 없는 키", MissionType.FLAG_CAPITAL, MissionType.fromKey("???"))
        store.saveAlarms(emptyList())
    }

    @Test
    fun `v0_2_0 알람과 세션 데이터는 크래시 없이 국기·수도로 이행된다`() {
        val prefs = context.getSharedPreferences("wake_mission_store", Context.MODE_PRIVATE)
        // v0.2.0 형식: 그림(draw)+색상(color) 미션, shape/color 가 든 세션
        prefs.edit()
            .putString(
                "alarms",
                """[{"id":1,"hour":7,"minute":0,"days":[1,2,3,4,5,6,7],"oneShot":false,"intervalMinutes":5,"difficulty":"hard","missions":["draw","color"],"enabled":true}]"""
            )
            .putString(
                "session",
                """{"alarmId":1,"token":"old","startedAt":1000,"stage":1,"firstMission":"color","finalMission":"draw","shape1":"star","shape2":"heart","color1":"#E5484D","color2":"#2F6FE0","nextRepeatAt":400000,"test":false}"""
            )
            .commit()

        val store = Store(context)
        val alarm = store.alarms().first()
        assertEquals("옛 알람은 국기·수도 미션 하나로", setOf(MissionType.FLAG_CAPITAL), alarm.missions)
        assertEquals(1, alarm.activeMissions.size)

        val session = store.session()
        assertNotNull("옛 세션도 읽힌다", session)
        assertEquals(MissionType.FLAG_CAPITAL, session!!.firstMission)
        assertEquals(MissionType.FLAG_CAPITAL, session.finalMission)
        assertEquals("국기 코드가 없으면 빈 문자열", "", session.flag1)
        assertEquals("옛 세션의 출제 모드는 국기 모드로 이행", QuizMode.FLAG, session.quizMode1)
        assertEquals("다음 반복 시각은 유지", 400000L, session.nextRepeatAt)

        store.clearSession()
        store.saveAlarms(emptyList())
    }

    @Test
    fun `국기 미션이 켜져 있어도 1단과 최종 미션은 다른 나라로 나온다`() {
        val random = Random(7)
        repeat(50) {
            val (first, second) = Schedule.pickMissions(setOf(MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK), null, random)
            assertTrue("2단 구조 유지", first != second)
        }
        val (onlyFirst, onlySecond) = Schedule.pickMissions(setOf(MissionType.FLAG_CAPITAL), null, random)
        assertEquals(MissionType.FLAG_CAPITAL, onlyFirst)
        assertEquals("하나뿐이면 같은 종류를 쓴다", MissionType.FLAG_CAPITAL, onlySecond)
        repeat(50) {
            val (a, b) = FlagQuizBank.pair(random)
            assertTrue("1단·최종 국기는 다른 나라", a.code != b.code)
        }
    }

    @Test
    fun `편집 화면에는 국기·수도와 영어 말하기만 있고 기본은 국기·수도만 켜져 있다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        findClickable(activity.window.decorView, "알람 추가")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertNotNull("국기·수도 퀴즈 칩", findClickable(activity.window.decorView, "국기·수도 퀴즈"))
        assertNotNull("영어 문장 말하기 칩", findClickable(activity.window.decorView, "영어 문장 말하기"))
        assertTrue("그림 그리기 칩은 없다", findClickable(activity.window.decorView, "그림 그리기") == null)
        assertTrue("색상 코드 맞추기 칩은 없다", findClickable(activity.window.decorView, "색상 코드 맞추기") == null)

        findClickable(activity.window.decorView, "저장")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val saved = Store(context).alarms().first()
        assertEquals("기본 미션은 국기·수도 퀴즈만", setOf(MissionType.FLAG_CAPITAL), saved.missions)

        controller.pause().stop().destroy()
        store.saveAlarms(emptyList())
        store.clearSession()
    }

    @Test
    fun `편집 화면에서 영어 문장 말하기를 선택 옵션으로 켤 수 있다`() {
        val store = Store(context)
        store.saveAlarms(emptyList())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        findClickable(activity.window.decorView, "알람 추가")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        findClickable(activity.window.decorView, "영어 문장 말하기")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        findClickable(activity.window.decorView, "저장")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val saved = Store(context).alarms().first()
        assertEquals(
            setOf(MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK),
            saved.missions
        )

        controller.pause().stop().destroy()
        store.saveAlarms(emptyList())
        store.clearSession()
    }

    @Test
    fun `점검 화면에 마이크와 음성 인식 항목이 있고 카메라 항목은 없다`() {
        val store = Store(context)
        store.clearSession()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        findClickable(activity.window.decorView, "점검")?.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val decor = activity.window.decorView
        assertTrue("마이크 항목", hasText(decor, "마이크"))
        assertTrue("국기·수도 항목", hasText(decor, "국기·수도"))
        assertTrue("음성 인식 항목", hasText(decor, "음성 인식"))
        assertTrue("TTS 항목", hasText(decor, "음성 읽기"))
        assertTrue("카메라 항목은 없다", !hasText(decor, "카메라"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `알람이 울리지 않을 때도 소리 줄이기는 안전하다`() {
        AlarmAudioHolder.attach(null)
        AlarmAudioHolder.duck()
        AlarmAudioHolder.unduck()
        assertFalse(AlarmAudioHolder.isRinging())
    }

    @Test
    fun `문제 은행과 영어 문장은 미션 화면 없이도 검증된다`() {
        val question = FlagQuizBank.random(Random(3))
        assertTrue(question.country.isNotBlank())
        assertTrue(question.capital.isNotBlank())
        val phrase = EnglishPhrases.next(Difficulty.EASY, Random(3))
        assertTrue(phrase in EnglishPhrases.easy)
    }

    @Test
    fun `영어 말하기 화면에는 문장과 두 버튼·4지선다 안전장치가 있다`() {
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
        assertNotNull("안전장치 버튼", findClickable(container, "4지선다로 풀기"))

        findClickable(container, "다른 문장")?.performClick()
        assertTrue("문장이 바뀐다", view.currentSentence() != sentence)
        assertTrue(view.currentSentence() in EnglishPhrases.easy)

        findClickable(container, "4지선다로 풀기")?.performClick()
        assertNotNull("폴백 이유가 전달된다", fallbackReason)
        assertTrue("폴백은 4지선다", fallbackReason!!.contains("4지선다"))

        controller.pause().stop().destroy()
    }

    @Test
    fun `국기 미션 화면은 마이크를 쓸 수 없으면 스스로 4지선다를 요청한다`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        var fallbackReason: String? = null
        val view = FlagCapitalMissionView(
            activity,
            Difficulty.EASY,
            null,
            flagCode = "fr",
            onPassed = {},
            onFallback = { fallbackReason = it }
        )
        FrameLayout(activity).addView(view)
        assertNotNull("권한/엔진이 없으면 바로 폴백", fallbackReason)
        assertTrue("폴백 이유에 4지선다가 언급된다", fallbackReason!!.contains("4지선다"))

        controller.pause().stop().destroy()
    }
}
