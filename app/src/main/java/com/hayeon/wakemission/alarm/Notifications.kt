package com.hayeon.wakemission.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.ui.MainActivity
import com.hayeon.wakemission.ui.RingingActivity

/**
 * 알람 알림. 소리·진동은 서비스가 직접 내므로 채널은 무음으로 두고,
 * 잠금화면 위 전체 화면 인텐트로 RingingActivity 를 띄운다.
 */
object Notifications {

    const val CHANNEL_ALARM = "alarm_ringing"
    const val NOTIFICATION_ID = 4101
    const val EXTRA_SESSION_TOKEN = "extra_session_token"
    const val EXTRA_FINAL = "extra_final_mission"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ALARM) != null) return
        val channel = NotificationChannel(
            CHANNEL_ALARM,
            "알람 울림",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "미션을 완료할 때까지 울리는 알람"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    private fun ringingIntent(context: Context, session: Session): PendingIntent {
        val intent = Intent(context, RingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(EXTRA_SESSION_TOKEN, session.token)
        }
        return PendingIntent.getActivity(
            context,
            2001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun finalIntent(context: Context, session: Session): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FINAL, true)
            putExtra(EXTRA_SESSION_TOKEN, session.token)
        }
        return PendingIntent.getActivity(
            context,
            2002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun base(context: Context, session: Session): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(finalIntent(context, session))
            .setWhen(System.currentTimeMillis())

    /** 1단 미션 화면을 전체 화면으로 띄우는 알림. */
    fun showRinging(context: Context, session: Session, alarm: Alarm) {
        ensureChannel(context)
        val n = base(context, session)
            .setContentTitle("일어나세요! ${alarm.timeText}")
            .setContentText("1단 미션을 완료해도 소리는 계속 울려요")
            .setFullScreenIntent(ringingIntent(context, session), true)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "알람 화면 열기", ringingIntent(context, session))
            .build()
        notify(context, n)
    }

    /** 1단 통과 후: 소리는 계속, 앱에서 최종 미션을 하라는 알림. */
    fun showFinalStage(context: Context, session: Session, alarm: Alarm) {
        ensureChannel(context)
        val n = base(context, session)
            .setContentTitle("1단계 통과! 앱에서 최종 미션을 완료하세요")
            .setContentText("[앱 열기]를 눌러 최종 미션을 끝내야 알람이 꺼져요")
            .setFullScreenIntent(null, false)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "앱 열기", finalIntent(context, session))
            .build()
        notify(context, n)
    }

    private fun notify(context: Context, n: Notification) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            // 알림 권한이 없어도 서비스는 소리로 계속 울린다.
            return
        }
        nm.notify(NOTIFICATION_ID, n)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    /** 서비스가 startForeground 에 넘길 알림. */
    fun foregroundNotification(context: Context, session: Session, alarm: Alarm): Notification =
        base(context, session)
            .setContentTitle("일어나세요! ${alarm.timeText}")
            .setContentText("1단 미션을 완료해도 소리는 계속 울려요")
            .setFullScreenIntent(ringingIntent(context, session), true)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "알람 화면 열기", ringingIntent(context, session))
            .build()

}
