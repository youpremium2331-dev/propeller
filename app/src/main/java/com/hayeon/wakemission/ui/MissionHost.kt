package com.hayeon.wakemission.ui

import android.Manifest
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import com.hayeon.wakemission.mission.EnglishSpeakMissionView
import com.hayeon.wakemission.mission.FlagCapitalMissionView
import com.hayeon.wakemission.mission.FlagChoiceMissionView
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.QuizMode
import com.hayeon.wakemission.speech.VoiceSupport

/**
 * 미션 화면을 붙이고, 권한·기기 상태 때문에 음성 미션을 할 수 없으면
 * 4지선다 터치 국기 문제로 자동 대체한다(이유 표시).
 * - 국기·수도 퀴즈 / 영어 말하기: 마이크 권한 + 음성 인식 서비스
 * - 인식이 3번 연속 실패해도 4지선다로 넘어간다
 */
class MissionHost(
    private val activity: ComponentActivity,
    private val container: FrameLayout,
    private val difficulty: Difficulty,
    private val flagCode: String,
    private val quizMode: QuizMode = QuizMode.FLAG,
    private val onPassed: (Double) -> Unit
) {

    private var pendingVoice: MissionType? = null

    fun start(type: MissionType, note: String? = null) {
        container.removeAllViews()
        when (type) {
            MissionType.FLAG_CAPITAL, MissionType.ENGLISH_SPEAK -> {
                if (!VoiceSupport.hasMicPermission(activity)) {
                    pendingVoice = type
                    requestMic()
                } else if (!VoiceSupport.recognitionAvailable(activity)) {
                    showFlagChoice("이 기기에서 음성 인식을 쓸 수 없어 4지선다로 대체했어요")
                } else {
                    showVoice(type, note)
                }
            }
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        val type = pendingVoice ?: return
        pendingVoice = null
        if (granted && VoiceSupport.recognitionAvailable(activity)) {
            showVoice(type, null)
        } else {
            showFlagChoice("마이크 권한이 없어 4지선다로 대체했어요")
        }
    }

    private fun requestMic() {
        container.removeAllViews()
        container.addView(
            Ui.text(
                activity,
                "마이크 권한을 확인하는 중이에요…\n허용하지 않으면 4지선다 문제로 진행됩니다.",
                15f,
                Ui.MUTED
            )
        )
        try {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        } catch (e: Exception) {
            showFlagChoice("마이크 권한을 요청할 수 없어 4지선다로 대체했어요")
        }
    }

    private fun showFlagChoice(reason: String?) {
        container.removeAllViews()
        val view = FlagChoiceMissionView(
            activity,
            difficulty,
            flagCode = flagCode,
            quizMode = quizMode,
            reason = reason,
            onPassed = onPassed
        )
        container.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun showVoice(type: MissionType, note: String?) {
        container.removeAllViews()
        val reason = when {
            note != null -> note
            !VoiceSupport.ttsAvailable(activity) -> "이 기기에는 음성 읽기(TTS) 엔진이 없어 글자로만 안내해요"
            !VoiceSupport.onDeviceAvailable(activity) -> "온디바이스 인식을 쓸 수 없어 온라인 인식으로 진행해요"
            else -> null
        }
        val view = when (type) {
            MissionType.ENGLISH_SPEAK -> EnglishSpeakMissionView(
                activity, difficulty, reason, onPassed = onPassed,
                onFallback = { why -> showFlagChoice(why) }
            )
            else -> FlagCapitalMissionView(
                activity, difficulty, reason,
                flagCode = flagCode,
                quizMode = quizMode,
                onPassed = onPassed,
                onFallback = { why -> showFlagChoice(why) }
            )
        }
        container.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    companion object {
        const val REQUEST_MIC = 2404
    }
}
