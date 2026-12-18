package com.hayeon.wakemission.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.ui.MainActivity
import java.time.ZonedDateTime

/**
 * AlarmManager 예약 담당. 정확한 알람 → 안 되면 알람시계 → 그래도 안 되면 느슨한 예약 순으로 내려간다.
 */
object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    const val ACTION_FIRE = "com.hayeon.wakemission.action.FIRE_ALARM"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_REPEAT = "extra_repeat"

    private fun requestCode(alarmId: Int, repeat: Boolean): Int =
        (alarmId * 10 + if (repeat) 2 else 1) and 0x7FFFFFFF

    fun firePendingIntent(context: Context, alarmId: Int, repeat: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_REPEAT, repeat)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(alarmId, repeat),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode(999999, false),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 요일 반복(또는 1회성) 알람의 다음 시각을 예약한다. */
    fun scheduleRegular(context: Context, alarm: Alarm): Long? {
        val next = Schedule.nextTrigger(alarm, ZonedDateTime.now()) ?: return null
        val at = next.toInstant().toEpochMilli()
        setAt(context, at, firePendingIntent(context, alarm.id, false))
        Log.i(TAG, "regular alarm ${alarm.id} -> $next")
        return at
    }

    fun cancelRegular(context: Context, alarmId: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(firePendingIntent(context, alarmId, false))
    }

    /** 울리는 중 다음 반복 알람(지금 + 간격)을 예약한다. */
    fun scheduleRepeat(context: Context, alarmId: Int, atMillis: Long) {
        setAt(context, atMillis, firePendingIntent(context, alarmId, true))
        Log.i(TAG, "repeat alarm $alarmId -> $atMillis")
    }

    fun cancelRepeat(context: Context, alarmId: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(firePendingIntent(context, alarmId, true))
    }

    /** 재부팅 직후: 앱이 직접 FGS 를 띄우지 않고 10초 뒤 알람으로 복구한다. */
    fun scheduleRecovery(context: Context, alarmId: Int, delayMillis: Long = 10_000L) {
        setAt(context, System.currentTimeMillis() + delayMillis, firePendingIntent(context, alarmId, true))
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java)
        return am.canScheduleExactAlarms()
    }

    /** 정확한 예약. 실패하면 한 단계씩 물러난다. */
    fun setAt(context: Context, atMillis: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        try {
            if (canScheduleExact(context)) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, showIntent(context)), pi)
                return
            }
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            return
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm denied: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "setAlarmClock failed: ${e.message}")
        }
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } catch (e: Exception) {
            Log.e(TAG, "inexact alarm also failed", e)
        }
    }
}
