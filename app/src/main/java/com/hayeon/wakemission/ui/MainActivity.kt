package com.hayeon.wakemission.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

import com.hayeon.wakemission.alarm.AlarmScheduler
import com.hayeon.wakemission.alarm.AlarmService
import com.hayeon.wakemission.alarm.Notifications
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session

/**
 * 앱의 중심 화면. 알람 목록 · 알람 편집 · 점검 · 최종 미션 화면을 한 Activity 안에서 그린다.
 */
class MainActivity : ComponentActivity() {

    private lateinit var store: Store
    private lateinit var content: FrameLayout
    private var host: MissionHost? = null
    private var mode = MODE_LIST
    private var askedNotification = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        Notifications.ensureChannel(this)
        content = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
        setContentView(content)
        requestNotificationPermissionIfNeeded()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (mode) {
                    MODE_FINAL -> android.widget.Toast.makeText(
                        this@MainActivity,
                        "최종 미션을 완료해야 알람이 꺼져요",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    MODE_EDIT, MODE_CHECK, MODE_DONE, MODE_HINT -> renderList()
                    else -> finish()
                }
            }
        })
        render()
    }

    override fun onResume() {
        super.onResume()
        val session = store.session()
        when (mode) {
            MODE_LIST -> renderList()
            MODE_CHECK -> renderCheck()
            MODE_HINT -> if (session == null || session.isFinalStage) render()
            MODE_FINAL -> if (session == null) render() else if (!session.isFinalStage) render()
        }
    }

    private fun render() {
        val session = store.session()
        when {
            session == null -> renderList()
            session.isFinalStage -> renderFinalMission(session)
            else -> renderRingingHint(session)
        }
    }

    // ------------------------------------------------------------- 목록 화면
    private fun renderList() {
        mode = MODE_LIST
        host = null
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 28f), Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 40f))
        }
        scroll.addView(col)
        content.removeAllViews()
        content.addView(scroll)

        col.addView(Ui.text(this, "미션알람", 28f, Ui.TEXT, bold = true))
        col.addView(
            Ui.text(this, "미션을 완료해야 꺼지는 알람", 13f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, Ui.dp(this@MainActivity, 14f)) }
        )

        val session = store.session()
        if (session != null) {
            val banner = Ui.card(this)
            banner.addView(Ui.text(this, "지금 알람이 울리는 중이에요", 16f, Ui.ACCENT, bold = true))
            banner.addView(
                Ui.text(this, "최종 미션을 완료해야 꺼져요", 13f, Ui.MUTED)
                    .apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, Ui.dp(this@MainActivity, 10f)) }
            )
            banner.addView(Ui.actionButton(this, "최종 미션 하러 가기", filled = true) {
                val current = store.session()
                when {
                    current == null -> render()
                    current.isFinalStage -> renderFinalMission(current)
                    else -> renderRingingHint(current)
                }
            })
            col.addView(banner)
            col.addView(Ui.spacing(this, 12f))
        }

        val alarms = store.alarms().sortedBy { it.hour * 60 + it.minute }
        if (alarms.isEmpty()) {
            val empty = Ui.card(this)
            empty.addView(Ui.text(this, "아직 알람이 없어요", 17f, Ui.TEXT, bold = true))
            empty.addView(
                Ui.text(this, "아래 [알람 추가]로 첫 알람을 만들어 보세요.", 13f, Ui.MUTED)
                    .apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, 0) }
            )
            col.addView(empty)
        } else {
            alarms.forEach { alarm ->
                col.addView(alarmCard(alarm))
                col.addView(Ui.spacing(this, 10f))
            }
        }

        col.addView(Ui.spacing(this, 6f))
        col.addView(
            Ui.actionButton(this, "＋ 알람 추가", filled = true) { renderEdit(null) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        col.addView(Ui.spacing(this, 10f))
        col.addView(
            Ui.actionButton(this, "점검 · 1분 테스트") { renderCheck() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        col.addView(Ui.spacing(this, 18f))
        val warn = Ui.card(this)
        warn.addView(Ui.text(this, "꼭 알아 두세요", 14f, Ui.DANGER, bold = true))
        warn.addView(
            Ui.text(
                this,
                "앱을 '강제 종료'하면 알람이 꺼져요.\n배터리 최적화 예외 설정도 함께 확인해 주세요.",
                12f,
                Ui.MUTED
            ).apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, 0) }
        )
        col.addView(warn)

        val records = store.wakeRecords().takeLast(3).reversed()
        if (records.isNotEmpty()) {
            col.addView(Ui.spacing(this, 12f))
            val card = Ui.card(this)
            card.addView(Ui.text(this, "최근 기상 완료", 14f, Ui.TEXT, bold = true))
            val fmt = DateTimeFormatter.ofPattern("M/d HH:mm")
            records.forEach { record ->
                val when_ = Instant.ofEpochMilli(record.at).atZone(ZoneId.systemDefault()).format(fmt)
                val minutes = (record.elapsedMs / 60000).coerceAtLeast(0)
                val label = "$when_ · ${if (record.test) "테스트 · " else ""}${minutes}분 만에 완료"
                card.addView(
                    Ui.text(this, label, 12f, Ui.MUTED)
                        .apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, 0) }
                )
            }
            col.addView(card)
        }
    }

    private fun alarmCard(alarm: Alarm): LinearLayout {
        val card = Ui.card(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(
            Ui.text(this, alarm.timeText, 32f, if (alarm.enabled) Ui.TEXT else Ui.MUTED, bold = true)
        )
        col.addView(Ui.text(this, "${alarm.daysText} · ${alarm.missionsText}", 13f, Ui.MUTED))
        col.addView(
            Ui.text(this, alarm.summaryText, 12f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(this@MainActivity, 2f), 0, 0) }
        )
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val sw = Switch(this).apply {
            isChecked = alarm.enabled
            setOnCheckedChangeListener { _, checked ->
                store.setEnabled(alarm.id, checked)
                if (checked) {
                    AlarmScheduler.scheduleRegular(this@MainActivity, alarm.copy(enabled = true))
                } else {
                    AlarmScheduler.cancelRegular(this@MainActivity, alarm.id)
                    AlarmScheduler.cancelRepeat(this@MainActivity, alarm.id)
                }
                renderList()
            }
        }
        row.addView(sw)
        card.addView(row)

        card.addView(
            Ui.actionButton(this, "수정") { renderEdit(alarm) }
                .apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = Ui.dp(this@MainActivity, 10f) }
                }
        )
        return card
    }

    // --------------------------------------------------------------- 편집 화면
    private fun renderEdit(alarm: Alarm?) {
        mode = MODE_EDIT
        host = null
        content.removeAllViews()
        content.addView(AlarmEditScreen(this, store, alarm) { renderList() })
    }

    // --------------------------------------------------------------- 점검 화면
    private fun renderCheck() {
        mode = MODE_CHECK
        host = null
        content.removeAllViews()
        content.addView(CheckScreen(this) { renderList() })
    }

    // ------------------------------------------------- 알람이 울리는 중 안내
    private fun renderRingingHint(session: Session) {
        mode = MODE_HINT
        host = null
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@MainActivity, 24f), 0, Ui.dp(this@MainActivity, 24f), 0)
        }
        content.removeAllViews()
        content.addView(col)

        col.addView(Ui.text(this, "알람이 울리는 중이에요", 24f, Ui.ACCENT, bold = true, gravity = Gravity.CENTER))
        col.addView(
            Ui.text(
                this,
                "1단계 미션을 먼저 통과해야 해요.\n알람 화면에서 미션을 완료해 주세요.",
                15f,
                Ui.TEXT,
                gravity = Gravity.CENTER
            ).apply { setPadding(0, Ui.dp(this@MainActivity, 10f), 0, Ui.dp(this@MainActivity, 24f)) }
        )
        val open = Ui.actionButton(this, "알람 화면 열기", filled = true) {
            startActivity(Intent(this, RingingActivity::class.java).apply {
                putExtra(Notifications.EXTRA_SESSION_TOKEN, session.token)
            })
        }
        open.layoutParams = LinearLayout.LayoutParams(
            Ui.dp(this@MainActivity, 240f), LinearLayout.LayoutParams.WRAP_CONTENT
        )
        col.addView(open)
    }

    // ------------------------------------------------------------- 최종 미션
    private fun renderFinalMission(session: Session) {
        mode = MODE_FINAL
        val alarm = store.alarmById(session.alarmId) ?: Schedule.testAlarm()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 24f), Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 12f))
        }
        content.removeAllViews()
        content.addView(col)

        col.addView(Ui.text(this, "최종 미션", 26f, Ui.ACCENT, bold = true))
        col.addView(
            Ui.text(
                this,
                "1단계 통과! 이 미션까지 끝내야 알람이 꺼져요",
                13f,
                Ui.MUTED
            ).apply { setPadding(0, Ui.dp(this@MainActivity, 4f), 0, Ui.dp(this@MainActivity, 8f)) }
        )

        val container = FrameLayout(this)
        col.addView(
            container,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        col.addView(
            Ui.text(
                this,
                "홈으로 나가도 소리는 계속 울려요 · ${alarm.interval.label}마다 다시 울림",
                12f,
                Ui.MUTED,
                gravity = Gravity.CENTER
            )
        )

        host = MissionHost(
            this,
            container,
            alarm.difficulty,
            session.shape2,
            session.color2
        ) { onWakeComplete(session) }
        host?.start(session.finalMission)
    }

    /** 최종 미션 통과 콜백 — 소리를 멈추는 유일한 지점. */
    private fun onWakeComplete(session: Session) {
        AlarmService.stopWake(this, session.token)
        renderDone(session)
    }

    private fun renderDone(session: Session) {
        mode = MODE_DONE
        host = null
        val minutes = ((System.currentTimeMillis() - session.startedAt) / 60000).coerceAtLeast(0)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@MainActivity, 24f), 0, Ui.dp(this@MainActivity, 24f), 0)
        }
        content.removeAllViews()
        content.addView(col)

        col.addView(Ui.text(this, "기상 완료!", 34f, Ui.OK, bold = true, gravity = Gravity.CENTER))
        col.addView(
            Ui.text(
                this,
                "알람을 껐어요. ${if (session.test) "테스트 알람이었어요." else "오늘도 잘 일어났어요."}\n걸린 시간: ${minutes}분",
                16f,
                Ui.TEXT,
                gravity = Gravity.CENTER
            ).apply { setPadding(0, Ui.dp(this@MainActivity, 12f), 0, Ui.dp(this@MainActivity, 28f)) }
        )
        val ok = Ui.actionButton(this, "확인", filled = true) { renderList() }
        ok.layoutParams = LinearLayout.LayoutParams(
            Ui.dp(this@MainActivity, 200f), LinearLayout.LayoutParams.WRAP_CONTENT
        )
        col.addView(ok)
    }

    // ------------------------------------------------------------- 권한 요청
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || askedNotification) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        askedNotification = true
        try {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } catch (_: Exception) {
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            MissionHost.REQUEST_CAMERA -> host?.onCameraPermissionResult(granted)
            MissionHost.REQUEST_MIC -> host?.onMicPermissionResult(granted)
            MissionHost.REQUEST_CAMERA + 1 -> if (mode == MODE_CHECK) renderCheck()
            MissionHost.REQUEST_MIC + 1 -> if (mode == MODE_CHECK) renderCheck()
        }
    }

    companion object {
        private const val MODE_LIST = 0
        private const val MODE_FINAL = 1
        private const val MODE_EDIT = 2
        private const val MODE_CHECK = 3
        private const val MODE_DONE = 4
        private const val MODE_HINT = 5
        private const val REQUEST_NOTIFICATIONS = 2402
    }
}
