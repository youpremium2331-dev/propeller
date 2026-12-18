package com.hayeon.wakemission.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hayeon.wakemission.data.Store

/**
 * 재부팅 후 알람을 되살린다.
 * Android 15 부터 부팅 직후 포그라운드 서비스를 바로 띄울 수 없으므로
 * 진행 중이던 세션이 있으면 "10초 뒤 알람"을 예약해 서비스가 그때 뜨게 한다.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val store = Store(context)
        var count = 0
        store.alarms().filter { it.enabled }.forEach { alarm ->
            if (AlarmScheduler.scheduleRegular(context, alarm) != null) count++
        }
        val session = store.session()
        if (session != null) {
            AlarmScheduler.scheduleRecovery(context, session.alarmId)
            Log.i(TAG, "활성 세션 복구 예약: alarm ${session.alarmId}")
        }
        Log.i(TAG, "재부팅 후 알람 $count 개 재예약")
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
