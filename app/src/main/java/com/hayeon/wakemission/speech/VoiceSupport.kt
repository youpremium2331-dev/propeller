package com.hayeon.wakemission.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat

/**
 * 이 기기에서 음성 미션을 쓸 수 있는지 확인한다.
 * 마이크 권한 · 음성 인식 서비스 · (보조) 한국어/영어 음성 읽기.
 */
object VoiceSupport {

    /** RECORD_AUDIO 권한이 있는지. */
    fun hasMicPermission(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    /** 음성 인식 서비스가 기기에 있는지(온라인 포함). */
    fun recognitionAvailable(context: Context): Boolean = try {
        SpeechRecognizer.isRecognitionAvailable(context)
    } catch (_: Exception) {
        false
    }

    /** API 31+ 에서 온디바이스 음성 인식을 쓸 수 있는지. */
    fun onDeviceAvailable(context: Context): Boolean = try {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    } catch (_: Exception) {
        false
    }

    /** TTS 엔진이 설치되어 있는지(엔진 목록 조회로 확인 — TTS 객체를 만들지 않는다). */
    fun ttsAvailable(context: Context): Boolean = try {
        context.packageManager.queryIntentServices(
            Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0
        ).isNotEmpty()
    } catch (_: Exception) {
        false
    }

    /** 인식 서비스 목록(점검 화면 표시용). */
    fun recognizerServices(context: Context): List<String> = try {
        context.packageManager.queryIntentServices(
            Intent(RecognitionService.SERVICE_INTERFACE), 0
        ).mapNotNull { it.serviceInfo?.packageName }.distinct()
    } catch (_: Exception) {
        emptyList()
    }

    /** 음성 미션을 시작해도 되는지: 마이크 권한 + 인식 서비스. */
    fun canRunVoiceMission(context: Context): Boolean =
        hasMicPermission(context) && recognitionAvailable(context)

    /** 점검 화면·미션 안내에 쓰는 한 줄 설명. */
    fun describe(context: Context): String = when {
        !hasMicPermission(context) && !recognitionAvailable(context) ->
            "마이크 권한과 음성 인식 서비스가 모두 없어요"
        !hasMicPermission(context) -> "마이크 권한이 없어요"
        !recognitionAvailable(context) -> "음성 인식 서비스를 찾지 못했어요"
        onDeviceAvailable(context) -> "온디바이스 음성 인식 사용 가능(인터넷 없이 동작)"
        else -> "음성 인식 사용 가능(기기·네트워크 상태에 따라 온라인 인식)"
    }
}
