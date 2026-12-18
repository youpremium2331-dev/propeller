package com.hayeon.wakemission.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.hayeon.wakemission.mission.ColorMissionView
import com.hayeon.wakemission.mission.DrawingMissionView
import com.hayeon.wakemission.mission.EnglishSpeakMissionView
import com.hayeon.wakemission.mission.VoiceQuizMissionView
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.speech.VoiceSupport

/**
 * 미션 화면을 붙이고, 권한·기기 상태 때문에 해당 미션을 할 수 없으면 그림 그리기로 자동 대체한다(이유 표시).
 * - 색상 미션: 카메라 권한
 * - 음성 미션: 마이크 권한 + 음성 인식 서비스 (인식이 3번 연속 실패해도 그림으로 넘어간다)
 */
class MissionHost(
    private val activity: ComponentActivity,
    private val container: FrameLayout,
    private val difficulty: Difficulty,
    private val shapeKey: String,
    private val colorHex: String,
    private val onPassed: (Double) -> Unit
) {

    private var pendingColor = false
    private var pendingVoice: MissionType? = null

    fun start(type: MissionType, note: String? = null) {
        container.removeAllViews()
        when (type) {
            MissionType.DRAW -> showDrawing(note)
            MissionType.COLOR -> {
                if (hasCamera()) {
                    showColor()
                } else {
                    pendingColor = true
                    requestCamera()
                }
            }
            MissionType.VOICE_QUIZ, MissionType.ENGLISH_SPEAK -> {
                if (!VoiceSupport.hasMicPermission(activity)) {
                    pendingVoice = type
                    requestMic()
                } else if (!VoiceSupport.recognitionAvailable(activity)) {
                    showDrawing("이 기기에서 음성 인식을 쓸 수 없어 그림 미션으로 대체했어요")
                } else {
                    showVoice(type, note)
                }
            }
        }
    }

    fun onCameraPermissionResult(granted: Boolean) {
        if (!pendingColor) return
        pendingColor = false
        if (granted) {
            showColor()
        } else {
            showDrawing("카메라 권한이 없어 그림 미션으로 대체했어요")
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        val type = pendingVoice ?: return
        pendingVoice = null
        if (granted && VoiceSupport.recognitionAvailable(activity)) {
            showVoice(type, null)
        } else {
            showDrawing("마이크 권한이 없어 그림 미션으로 대체했어요")
        }
    }

    private fun hasCamera(): Boolean = ContextCompat.checkSelfPermission(
        activity, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    private fun requestCamera() {
        container.removeAllViews()
        container.addView(
            Ui.text(
                activity,
                "카메라 권한을 확인하는 중이에요…\n허용하지 않으면 그림 미션으로 진행됩니다.",
                15f,
                Ui.MUTED
            )
        )
        try {
            activity.requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
        } catch (e: Exception) {
            showDrawing("카메라 권한을 요청할 수 없어 그림 미션으로 대체했어요")
        }
    }

    private fun requestMic() {
        container.removeAllViews()
        container.addView(
            Ui.text(
                activity,
                "마이크 권한을 확인하는 중이에요…\n허용하지 않으면 그림 미션으로 진행됩니다.",
                15f,
                Ui.MUTED
            )
        )
        try {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        } catch (e: Exception) {
            showDrawing("마이크 권한을 요청할 수 없어 그림 미션으로 대체했어요")
        }
    }

    private fun showDrawing(reason: String?) {
        container.removeAllViews()
        container.addView(
            DrawingMissionView(activity, difficulty, shapeKey, reason, onPassed),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun showColor() {
        container.removeAllViews()
        val view = ColorMissionView(
            activity,
            difficulty,
            colorHex,
            onPassed = onPassed,
            onUnavailable = { reason -> showDrawing(reason) }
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
                onFallback = { why -> showDrawing(why) }
            )
            else -> VoiceQuizMissionView(
                activity, difficulty, reason, onPassed = onPassed,
                onFallback = { why -> showDrawing(why) }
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
        const val REQUEST_CAMERA = 2401
        const val REQUEST_MIC = 2404
    }
}
