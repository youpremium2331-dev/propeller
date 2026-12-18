package com.hayeon.wakemission.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationManagerCompat
import com.hayeon.wakemission.alarm.AlarmScheduler
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.speech.VoiceSupport

/**
 * "알람이 확실히 울리게 하기" 점검 화면.
 * 앱이 대신 켤 수 없는 OS 설정은 상태만 보여 주고 설정 화면으로 보낸다.
 */
class CheckScreen(
    private val activity: ComponentActivity,
    private val onBack: () -> Unit
) : ScrollView(activity) {

    private val col = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(Ui.dp(activity, 16f), Ui.dp(activity, 24f), Ui.dp(activity, 16f), Ui.dp(activity, 40f))
    }

    init {
        setBackgroundColor(Ui.BG)
        addView(col)

        col.addView(Ui.text(activity, "알람이 확실히 울리게 하기", 24f, Ui.TEXT, bold = true))
        col.addView(
            Ui.text(activity, "아래 항목이 하나라도 꺼져 있으면 알람이 늦거나 안 울릴 수 있어요.", 13f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(activity, 4f), 0, Ui.dp(activity, 12f)) }
        )

        // 알림 권한
        val notificationsOn = NotificationManagerCompat.from(activity).areNotificationsEnabled()
        statusRow(
            "알림 표시",
            notificationsOn,
            if (notificationsOn) "켜져 있어요" else "꺼져 있으면 알람 화면이 뜨지 않아요",
            "설정 열기"
        ) { openNotificationSettings() }

        // 배터리 최적화
        val pm = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoring = pm.isIgnoringBatteryOptimizations(activity.packageName)
        statusRow(
            "배터리 최적화 예외 (제한 없음)",
            ignoring,
            if (ignoring) "제한 없음으로 설정됨" else "폰이 앱을 재우면 알람이 안 울려요",
            "제한 없음으로"
        ) { requestIgnoreBattery() }

        // 정확한 알람
        val am = activity.getSystemService(AlarmManager::class.java)
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        statusRow(
            "정확한 알람",
            exactOk,
            if (exactOk) "정시 알람 사용 가능" else "몇 분 늦게 울릴 수 있어요",
            "설정 열기"
        ) { openExactAlarmSettings() }

        // 전체 화면 인텐트
        val fullScreenOk = if (Build.VERSION.SDK_INT >= 34) {
            activity.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }
        statusRow(
            "전체 화면 알람 (잠금화면 위)",
            fullScreenOk,
            if (fullScreenOk) "잠금화면 위에 바로 떠요" else "알림만 뜨고 탭해야 열려요",
            "설정 열기"
        ) { openFullScreenSettings() }

        // 카메라
        val cameraOk = activity.checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        statusRow(
            "카메라 (색상 미션)",
            cameraOk,
            if (cameraOk) "사용 가능" else "없으면 그림 미션으로 대체돼요",
            if (cameraOk) null else "권한 허용"
        ) { activity.requestPermissions(arrayOf(Manifest.permission.CAMERA), MissionHost.REQUEST_CAMERA + 1) }

        // 마이크 (음성 퀴즈·영어 말하기)
        val micOk = VoiceSupport.hasMicPermission(activity)
        statusRow(
            "마이크 (음성 퀴즈·영어 문장 말하기)",
            micOk,
            if (micOk) "사용 가능" else "없으면 그림 미션으로 대체돼요",
            if (micOk) null else "권한 허용"
        ) { activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MissionHost.REQUEST_MIC + 1) }

        // 음성 인식 엔진
        val recognitionOk = VoiceSupport.recognitionAvailable(activity)
        statusRow(
            "음성 인식",
            recognitionOk,
            VoiceSupport.describe(activity),
            null,
            null
        )

        // 음성 읽기(TTS)
        val ttsOk = VoiceSupport.ttsAvailable(activity)
        statusRow(
            "음성 읽기 (TTS)",
            ttsOk,
            if (ttsOk) "문제·문장을 소리로 읽어 줄 수 있어요" else "없으면 문제를 글자로만 보여 줘요",
            null,
            null
        )

        col.addView(Ui.spacing(activity, 18f))

        // 테스트 알람
        val card = Ui.card(activity)
        card.addView(Ui.text(activity, "1분 뒤 테스트 알람", 18f, Ui.TEXT, bold = true))
        card.addView(
            Ui.text(
                activity,
                "낮에 미리 눌러서 1단 미션 → 앱 열기 → 최종 미션 → 꺼짐까지 확인하세요. 앱을 닫아도 울립니다.",
                13f,
                Ui.MUTED
            ).apply { setPadding(0, Ui.dp(activity, 4f), 0, Ui.dp(activity, 10f)) }
        )
        card.addView(
            Ui.actionButton(activity, "1분 뒤 테스트 알람 울리기", filled = true) {
                scheduleTestAlarm()
                toast("1분 뒤 알람이 울려요. 앱을 닫아 두세요.")
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        col.addView(card)

        col.addView(Ui.spacing(activity, 16f))
        col.addView(warningCard())

        col.addView(Ui.spacing(activity, 16f))
        col.addView(
            Ui.actionButton(activity, "뒤로") { onBack() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun statusRow(title: String, ok: Boolean, detail: String, buttonLabel: String?, onClick: (() -> Unit)?) {
        val card = Ui.card(activity)
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.dp(activity, 10f) }

        val head = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(
            Ui.text(activity, if (ok) "●" else "○", 16f, if (ok) Ui.OK else Ui.DANGER, bold = true)
                .apply { setPadding(0, 0, Ui.dp(activity, 8f), 0) }
        )
        head.addView(Ui.text(activity, title, 16f, Ui.TEXT, bold = true))
        card.addView(head)
        card.addView(
            Ui.text(activity, detail, 12f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(activity, 4f), 0, 0) }
        )
        if (buttonLabel != null && onClick != null) {
            val btn = Ui.actionButton(activity, buttonLabel) { onClick() }
            btn.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(activity, 10f) }
            card.addView(btn)
        }
        col.addView(card)
    }

    private fun warningCard(): LinearLayout {
        val card = Ui.card(activity)
        card.addView(Ui.text(activity, "알아 둘 것", 16f, Ui.ACCENT, bold = true))
        val lines = listOf(
            "앱을 '강제 종료'하면 예약된 알람이 모두 지워져요. 그날은 안 울립니다.",
            "삼성 폰은 설정 → 배터리 → 백그라운드 사용 제한 → '절전 예외 앱'에도 추가해 주세요.",
            "방해 금지 모드에서도 알람이 울리도록 설정 → 소리 → 방해 금지 → 알람 허용을 켜 주세요.",
            "기기 전원이 꺼져 있으면 어떤 알람 앱도 울리지 않아요."
        )
        lines.forEach { line ->
            card.addView(
                Ui.text(activity, "· $line", 13f, Ui.MUTED)
                    .apply { setPadding(0, Ui.dp(activity, 4f), 0, 0) }
            )
        }
        return card
    }

    private fun scheduleTestAlarm() {
        AlarmScheduler.scheduleRepeat(
            activity,
            Schedule.TEST_ALARM_ID,
            System.currentTimeMillis() + 60_000L
        )
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
        }
        launch(intent)
    }

    private fun requestIgnoreBattery() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            launch(intent)
        }
    }

    private fun openFullScreenSettings() {
        if (Build.VERSION.SDK_INT >= 34) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            launch(intent)
        }
    }

    private fun launch(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${activity.packageName}")
                    }
                )
            } catch (_: Exception) {
                toast("설정 화면을 열 수 없어요. 설정 앱에서 직접 찾아 주세요.")
            }
        }
    }
}
