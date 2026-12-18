package com.hayeon.wakemission.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.mission.FlagQuizBank
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.model.WakeRecord
import java.util.UUID
import kotlin.random.Random

/**
 * 알람이 울리는 동안 사는 포그라운드 서비스.
 * 종료 액션이 없다 — 소리를 멈추는 곳은 최종 미션 통과 콜백(ACTION_STOP_WAKE) 한 곳뿐이다.
 */
class AlarmService : Service() {

    private lateinit var store: Store
    private var audio: AlarmAudio? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        Notifications.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        if (action == ACTION_STOP_WAKE) {
            handleStop(intent?.getStringExtra(EXTRA_TOKEN))
            return START_NOT_STICKY
        }

        val alarmId = intent?.getIntExtra(EXTRA_ALARM_ID, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val isRepeat = intent?.getBooleanExtra(EXTRA_REPEAT, false) ?: false

        if (alarmId == Int.MIN_VALUE) {
            // 시스템이 서비스를 되살린 경우: 남아 있는 세션이 있으면 이어서 울린다.
            val existing = store.session()
            if (existing == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            val alarm = store.alarmById(existing.alarmId) ?: Schedule.testAlarm()
            ring(alarm, existing, resumed = true)
            return START_REDELIVER_INTENT
        }

        val alarm = store.alarmById(alarmId) ?: run {
            Log.w(TAG, "unknown alarm id $alarmId")
            stopSelf()
            return START_NOT_STICKY
        }

        val now = System.currentTimeMillis()
        val random = Random(now xor alarmId.toLong())
        val (first, second) = Schedule.pickMissions(alarm.activeMissions, null, random)
        // 1단·최종이 둘 다 국기·수도 퀴즈여도 서로 다른 나라가 나오도록 두 나라를 미리 뽑아 둔다.
        val (firstFlag, secondFlag) = FlagQuizBank.pair(random)
        // v0.4.0: 1단·최종 각각 국기 모드 / 나라 이름 듣고 수도 맞히기 모드를 50:50 무작위로 고른다.
        val firstMode = FlagQuizBank.randomMode(random)
        val secondMode = FlagQuizBank.randomMode(random)

        val session = Session(
            alarmId = alarm.id,
            token = UUID.randomUUID().toString(),
            startedAt = now,
            stage = Session.STAGE_FIRST,
            firstMission = first,
            finalMission = second,
            nextRepeatAt = Schedule.nextRepeat(now, alarm.intervalMinutes),
            flag1 = firstFlag.code,
            flag2 = secondFlag.code,
            quizMode1 = firstMode,
            quizMode2 = secondMode,
            test = alarm.id == Schedule.TEST_ALARM_ID
        )
        store.saveSession(session)

        // 다음 반복 알람은 울리자마자 미리 예약한다(앱이 죽어도 OS가 깨운다).
        AlarmScheduler.scheduleRepeat(this, alarm.id, session.nextRepeatAt)

        // 요일 반복 알람은 이번 회차가 소모됐으니 다음 회차를 다시 예약한다.
        if (!isRepeat) {
            if (alarm.isOneShot) {
                if (alarm.id != Schedule.TEST_ALARM_ID) store.setEnabled(alarm.id, false)
                AlarmScheduler.cancelRegular(this, alarm.id)
            } else {
                AlarmScheduler.scheduleRegular(this, alarm)
            }
        }

        ring(alarm, session, resumed = false)
        return START_REDELIVER_INTENT
    }

    private fun ring(alarm: Alarm, session: Session, resumed: Boolean) {
        val notification = Notifications.foregroundNotification(this, session, alarm)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                Notifications.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(Notifications.NOTIFICATION_ID, notification)
        }
        acquireWakeLock()
        if (audio == null) {
            audio = AlarmAudio(this).also { it.start() }
            AlarmAudioHolder.attach(audio)
        }
        Notifications.showRinging(this, session, alarm)
    }

    /** 최종 미션 통과 시에만 불린다. */
    private fun handleStop(token: String?) {
        val session = store.session()
        if (session != null && token != null && session.token != token) {
            Log.w(TAG, "stop with stale token — 무시")
            return
        }
        if (session != null) {
            val now = System.currentTimeMillis()
            store.addWakeRecord(
                WakeRecord(
                    at = now,
                    alarmId = session.alarmId,
                    elapsedMs = (now - session.startedAt).coerceAtLeast(0),
                    test = session.test
                )
            )
            AlarmScheduler.cancelRepeat(this, session.alarmId)
            store.clearSession()
        }
        Notifications.cancel(this)
        AlarmAudioHolder.attach(null)
        audio?.stop()
        audio = null
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Log.i(TAG, "알람 정지 (최종 미션 통과)")
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wake-mission:ringing").apply {
            setReferenceCounted(false)
            acquire(30 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    override fun onDestroy() {
        AlarmAudioHolder.attach(null)
        audio?.stop()
        audio = null
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "AlarmService"
        const val ACTION_START = "com.hayeon.wakemission.action.START_ALARM_SERVICE"
        const val ACTION_STOP_WAKE = "com.hayeon.wakemission.action.STOP_WAKE"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_REPEAT = "extra_repeat"
        const val EXTRA_TOKEN = "extra_token"

        fun startIntent(context: Context, alarmId: Int, repeat: Boolean): Intent =
            Intent(context, AlarmService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_REPEAT, repeat)
            }

        fun stopWake(context: Context, token: String) {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = ACTION_STOP_WAKE
                putExtra(EXTRA_TOKEN, token)
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "stopWake failed", e)
            }
        }
    }
}
