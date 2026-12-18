package com.hayeon.wakemission.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.hayeon.wakemission.data.Store

/** 알람 시각에 깨어나 포그라운드 서비스를 띄운다. 여기서 소리를 멈추는 일은 없다. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_FIRE) return
        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, Int.MIN_VALUE)
        val repeat = intent.getBooleanExtra(AlarmScheduler.EXTRA_REPEAT, false)
        if (alarmId == Int.MIN_VALUE) return

        val store = Store(context)
        val alarm = store.alarmById(alarmId) ?: run {
            Log.w(TAG, "alarm $alarmId not found")
            return
        }
        // 꺼 둔 알람의 잔여 예약은 무시한다(테스트 알람은 목록에 없다).
        if (!alarm.enabled && alarm.id != com.hayeon.wakemission.model.Schedule.TEST_ALARM_ID) {
            Log.i(TAG, "alarm $alarmId disabled — skip")
            return
        }

        try {
            ContextCompat.startForegroundService(
                context,
                AlarmService.startIntent(context, alarmId, repeat)
            )
        } catch (e: Exception) {
            Log.e(TAG, "startForegroundService failed", e)
        }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
    }
}
