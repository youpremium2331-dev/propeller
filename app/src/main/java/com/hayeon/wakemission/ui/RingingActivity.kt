package com.hayeon.wakemission.ui

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.hayeon.wakemission.alarm.Notifications
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session

/**
 * 잠금화면 위 1단 미션 화면.
 * 미션을 통과해도 소리는 계속 울리고, 앱에서 최종 미션을 해야 꺼진다.
 * 볼륨키는 먹어 버리고 알람 음량은 90% 로 유지한다.
 */
class RingingActivity : ComponentActivity() {

    private lateinit var store: Store
    private var session: Session? = null
    private var alarm: Alarm? = null
    private lateinit var root: FrameLayout
    private lateinit var container: FrameLayout
    private var host: MissionHost? = null
    private lateinit var audioManager: AudioManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        store = Store(this)
        val s = store.session()
        if (s == null) {
            finish()
            return
        }
        session = s
        alarm = store.alarmById(s.alarmId) ?: Schedule.testAlarm()
        buildUi()
        Notifications.showRinging(this, s, alarm!!)
    }

    private fun buildUi() {
        root = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
        setContentView(root)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@RingingActivity, 16f), Ui.dp(this@RingingActivity, 28f), Ui.dp(this@RingingActivity, 16f), Ui.dp(this@RingingActivity, 16f))
        }
        root.addView(
            col,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        col.addView(Ui.text(this, "⏰ 일어나세요", 26f, Ui.ACCENT, bold = true))
        val a = alarm
        col.addView(
            Ui.text(
                this,
                "${a?.timeText ?: ""} 알람 · 1단계 미션을 통과해도 소리는 계속 울려요",
                13f,
                Ui.MUTED
            ).apply { setPadding(0, Ui.dp(this@RingingActivity, 4f), 0, Ui.dp(this@RingingActivity, 8f)) }
        )

        container = FrameLayout(this)
        col.addView(
            container,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        col.addView(
            Ui.text(
                this,
                "이 화면의 미션은 첫 관문이에요. 앱에서 최종 미션을 마쳐야 알람이 꺼집니다.",
                12f,
                Ui.MUTED,
                gravity = Gravity.CENTER
            )
        )

        val s = session!!
        if (s.isFinalStage) {
            showPassedOverlay()
        } else {
            host = MissionHost(
                this,
                container,
                a?.difficulty ?: com.hayeon.wakemission.model.Difficulty.HARD,
                s.shape1,
                s.color1
            ) { showPassedOverlay() }
            host?.start(s.firstMission)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 미션을 통과하기 전에는 뒤로가기로 빠져나갈 수 없다.
            }
        })
    }

    private fun showPassedOverlay() {
        session?.let {
            if (!it.isFinalStage) {
                val updated = it.copy(stage = Session.STAGE_FINAL)
                store.saveSession(updated)
                session = updated
                alarm?.let { a -> Notifications.showFinalStage(this, updated, a) }
            }
        }
        host = null
        root.removeAllViews()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@RingingActivity, 24f), 0, Ui.dp(this@RingingActivity, 24f), 0)
        }
        col.addView(Ui.text(this, "1단계 통과!", 34f, Ui.OK, bold = true, gravity = Gravity.CENTER))
        col.addView(
            Ui.text(
                this,
                "소리는 계속 울리고 있어요.\n앱을 열어 최종 미션을 완료해야 알람이 꺼져요.",
                16f,
                Ui.TEXT,
                gravity = Gravity.CENTER
            ).apply { setPadding(0, Ui.dp(this@RingingActivity, 12f), 0, Ui.dp(this@RingingActivity, 28f)) }
        )
        val open = Ui.actionButton(this, "앱 열기 →", filled = true) {
            startActivity(android.content.Intent(this, MainActivity::class.java).apply {
                putExtra(Notifications.EXTRA_FINAL, true)
                flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            })
            finish()
        }
        open.layoutParams = LinearLayout.LayoutParams(
            Ui.dp(this@RingingActivity, 220f), LinearLayout.LayoutParams.WRAP_CONTENT
        )
        col.addView(open)
        root.addView(
            col,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun onResume() {
        super.onResume()
        val s = store.session()
        if (s == null) {
            finish()
            return
        }
        if (s.isFinalStage && host != null) {
            showPassedOverlay()
        }
        enforceVolume()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            enforceVolume()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun enforceVolume() {
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = (max * 0.9f).toInt().coerceAtLeast(1)
            if (audioManager.getStreamVolume(AudioManager.STREAM_ALARM) < target) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // 같은 인스턴스로 새 알람이 왔거나 세션이 새로 만들어졌으면 화면을 다시 그린다.
        recreate()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == MissionHost.REQUEST_CAMERA) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            host?.onCameraPermissionResult(granted)
        }
        if (requestCode == MissionHost.REQUEST_MIC) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            host?.onMicPermissionResult(granted)
        }
    }
}
