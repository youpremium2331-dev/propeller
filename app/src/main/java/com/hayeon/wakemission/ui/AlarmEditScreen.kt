package com.hayeon.wakemission.ui

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.hayeon.wakemission.alarm.AlarmScheduler
import com.hayeon.wakemission.data.Store
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.RepeatOption
import java.time.DayOfWeek

/** 알람 편집 화면(시간·요일·간격·난이도·미션). */
class AlarmEditScreen(
    private val activity: ComponentActivity,
    private val store: Store,
    private val original: Alarm?,
    private val onDone: () -> Unit
) : ScrollView(activity) {

    private val draft = original ?: Alarm.default(store.nextAlarmId())
    private var days: MutableSet<DayOfWeek> = draft.days.toMutableSet()
    private var oneShot: Boolean = draft.isOneShot
    private var interval: RepeatOption = draft.interval
    private var difficulty: Difficulty = draft.difficulty
    private var missions: MutableSet<MissionType> = draft.activeMissions.toMutableSet()

    private val timeSelector = TimeSelectorView(activity, draft.hour, draft.minute)

    private val dayChips = LinkedHashMap<DayOfWeek, TextView>()
    private val intervalChips = LinkedHashMap<RepeatOption, TextView>()
    private val difficultyChips = LinkedHashMap<Difficulty, TextView>()
    private val missionChips = LinkedHashMap<MissionType, TextView>()
    private lateinit var intervalNote: TextView

    init {
        setBackgroundColor(Ui.BG)
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(activity, 16f), Ui.dp(activity, 24f), Ui.dp(activity, 16f), Ui.dp(activity, 40f))
        }
        addView(col)

        col.addView(Ui.text(activity, if (original == null) "알람 추가" else "알람 수정", 26f, Ui.TEXT, bold = true))
        col.addView(
            Ui.text(activity, "미션을 완료할 때까지 반복해서 울려요", 13f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(activity, 4f), 0, Ui.dp(activity, 12f)) }
        )

        col.addView(
            timeSelector,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        col.addView(
            Ui.text(activity, "숫자를 눌러 1씩, 분은 길게 누르면 5씩 움직여요", 12f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(activity, 6f), 0, 0) }
        )

        // 요일
        col.addView(section("반복 요일"))
        // 요일 7칸은 폭을 균등하게 나눠 항상 한 줄에 들어가게 한다.
        val dayRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        DayOfWeek.entries.forEach { day ->
            val chip = Ui.chip(activity, Alarm.shortDay(day), day in days, sizeSp = 14f, paddingH = 0f) {
                oneShot = false
                if (!days.add(day)) days.remove(day)
                if (days.isEmpty()) days.add(day)
                refreshAll()
            }
            dayChips[day] = chip
            dayRow.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { rightMargin = Ui.dp(activity, 4f) }
            )
        }
        col.addView(dayRow)

        val quickRow = wrapRow()
        val everyDay = Ui.chip(activity, "매일", days.size == 7 && !oneShot) {
            oneShot = false
            days = DayOfWeek.entries.toMutableSet()
            refreshAll()
        }
        quickRow.addView(everyDay, chipParams())
        val weekdaysChip = Ui.chip(activity, "평일", days == weekdays() && !oneShot) {
            oneShot = false
            days = weekdays().toMutableSet()
            refreshAll()
        }
        quickRow.addView(weekdaysChip, chipParams())
        val onceChip = Ui.chip(activity, "한 번만", oneShot) {
            oneShot = true
            refreshAll()
        }
        quickRow.addView(onceChip, chipParams())
        col.addView(Ui.spacing(activity, 2f))
        col.addView(quickRow)

        // 간격
        col.addView(section("계속 울리는 간격"))
        val intervalRow = wrapRow()
        RepeatOption.entries.forEach { option ->
            val chip = Ui.chip(activity, option.label, option == interval) {
                interval = option
                refreshAll()
            }
            intervalChips[option] = chip
            intervalRow.addView(chip, chipParams())
        }
        col.addView(intervalRow)
        intervalNote = Ui.text(activity, "", 12f, Ui.MUTED)
        col.addView(intervalNote)

        // 난이도
        col.addView(section("미션 난이도"))
        val diffRow = wrapRow()
        Difficulty.entries.forEach { level ->
            val chip = Ui.chip(activity, level.label, level == difficulty) {
                difficulty = level
                refreshAll()
            }
            difficultyChips[level] = chip
            diffRow.addView(chip, chipParams())
        }
        col.addView(diffRow)

        // 미션 선택
        col.addView(section("미션 선택 (하나는 꼭 켜져야 함)"))
        val missionRow = wrapRow()
        MissionType.entries.forEach { type ->
            val chip = Ui.chip(activity, type.label, type in missions) {
                if (!missions.add(type)) missions.remove(type)
                if (missions.isEmpty()) missions.add(MissionType.FLAG_CAPITAL)
                refreshAll()
            }
            missionChips[type] = chip
            missionRow.addView(chip, chipParams())
        }
        col.addView(missionRow)
        col.addView(
            Ui.text(
                activity,
                "국기·수도 퀴즈는 국기 보고 맞히기와 나라 이름 듣고 수도 맞히기 중 하나가 무작위로 나와요. 마이크 권한이 필요하고, 권한이 없거나 음성 인식이 3번 연속 실패하면 4지선다 터치 문제로 자동 대체됩니다.",
                12f,
                Ui.MUTED
            )
        )

        col.addView(Ui.spacing(activity, 20f))
        col.addView(
            Ui.actionButton(activity, "저장", filled = true) { save() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        col.addView(Ui.spacing(activity, 8f))
        col.addView(
            Ui.actionButton(activity, "취소") { onDone() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        if (original != null) {
            col.addView(Ui.spacing(activity, 20f))
            col.addView(
                Ui.actionButton(activity, "이 알람 삭제", filled = false, color = Ui.DANGER, textColor = Ui.DANGER) {
                    store.delete(original.id)
                    AlarmScheduler.cancelRegular(activity, original.id)
                    AlarmScheduler.cancelRepeat(activity, original.id)
                    onDone()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        }

        refreshAll()
    }

    private fun weekdays(): Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
    )

    private fun section(title: String): TextView = Ui.text(activity, title, 15f, Ui.TEXT, bold = true).apply {
        setPadding(0, Ui.dp(activity, 18f), 0, Ui.dp(activity, 8f))
    }

    private fun wrapRow(): FlowRow = FlowRow(activity)

    private fun chipParams(): ViewGroup.LayoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun refreshAll() {
        if (oneShot) days = mutableSetOf()
        dayChips.forEach { (day, chip) ->
            styleChip(chip, !oneShot && day in days)
            chip.alpha = if (oneShot) 0.4f else 1f
        }
        intervalChips.forEach { (option, chip) -> styleChip(chip, option == interval) }
        difficultyChips.forEach { (level, chip) -> styleChip(chip, level == difficulty) }
        missionChips.forEach { (type, chip) -> styleChip(chip, type in missions) }
        intervalNote.text = if (oneShot) {
            "한 번 울린 뒤에는 꺼진 알람이에요. 대신 미션을 끝낼 때까지 ${interval.label}마다 다시 울려요."
        } else {
            "미션을 완료할 때까지 ${interval.label}마다 다시 울려요."
        }
    }

    private fun styleChip(chip: TextView, selected: Boolean) {
        chip.setTextColor(if (selected) Color.BLACK else Ui.TEXT)
        chip.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        chip.background = if (selected) {
            Ui.rounded(Ui.ACCENT, 20f, activity)
        } else {
            Ui.rounded(Ui.CARD2, 20f, activity, 0xFF323C4E.toInt(), 1f)
        }
    }

    private fun save() {
        val base = original ?: Alarm.default(store.nextAlarmId())
        val alarm = base.copy(
            hour = timeSelector.hour,
            minute = timeSelector.minute,
            days = if (oneShot) emptySet() else days,
            oneShot = oneShot,
            intervalMinutes = interval.minutes,
            difficulty = difficulty,
            missions = if (missions.isEmpty()) setOf(MissionType.FLAG_CAPITAL) else missions.toSet(),
            enabled = true
        )
        store.upsert(alarm)
        AlarmScheduler.scheduleRegular(activity, alarm)
        onDone()
    }
}
