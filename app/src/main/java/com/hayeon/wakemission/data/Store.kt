package com.hayeon.wakemission.data

import android.content.Context
import com.hayeon.wakemission.model.Alarm
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.model.MissionType
import com.hayeon.wakemission.model.Schedule
import com.hayeon.wakemission.model.Session
import com.hayeon.wakemission.model.WakeRecord
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek

/**
 * 알람·설정·세션·기상 기록을 SharedPreferences JSON 으로 저장한다. DB 없음.
 */
class Store(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("wake_mission_store", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- alarms
    fun alarms(): MutableList<Alarm> {
        val raw = prefs.getString(KEY_ALARMS, null) ?: return mutableListOf()
        val out = mutableListOf<Alarm>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                out.add(alarmFromJson(arr.getJSONObject(i)))
            }
        }
        return out
    }

    fun saveAlarms(list: List<Alarm>) {
        val arr = JSONArray()
        list.forEach { arr.put(alarmToJson(it)) }
        prefs.edit().putString(KEY_ALARMS, arr.toString()).apply()
    }

    fun upsert(alarm: Alarm) {
        val list = alarms()
        val idx = list.indexOfFirst { it.id == alarm.id }
        if (idx >= 0) list[idx] = alarm else list.add(alarm)
        saveAlarms(list)
    }

    fun delete(id: Int) {
        saveAlarms(alarms().filterNot { it.id == id })
    }

    fun setEnabled(id: Int, enabled: Boolean) {
        val list = alarms()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(enabled = enabled)
            saveAlarms(list)
        }
    }

    fun nextAlarmId(): Int = (alarms().maxOfOrNull { it.id } ?: 0) + 1

    /** 저장된 알람 또는 테스트 알람(ID -7)을 찾는다. */
    fun alarmById(id: Int): Alarm? {
        if (id == Schedule.TEST_ALARM_ID) return Schedule.testAlarm()
        return alarms().firstOrNull { it.id == id }
    }

    // --------------------------------------------------------------- session
    fun session(): Session? {
        val raw = prefs.getString(KEY_SESSION, null) ?: return null
        return runCatching { sessionFromJson(JSONObject(raw)) }.getOrNull()
    }

    fun saveSession(session: Session) {
        prefs.edit().putString(KEY_SESSION, sessionToJson(session).toString()).apply()
    }

    fun clearSession() {
        prefs.edit().remove(KEY_SESSION).apply()
    }

    // ------------------------------------------------------------ 기록/설정
    fun addWakeRecord(record: WakeRecord) {
        val raw = prefs.getString(KEY_RECORDS, null)
        val arr = runCatching { JSONArray(raw ?: "[]") }.getOrElse { JSONArray() }
        arr.put(
            JSONObject()
                .put("at", record.at)
                .put("alarmId", record.alarmId)
                .put("elapsedMs", record.elapsedMs)
                .put("test", record.test)
        )
        // 최근 30개만 남긴다.
        val trimmed = JSONArray()
        val start = (arr.length() - 30).coerceAtLeast(0)
        for (i in start until arr.length()) trimmed.put(arr.get(i))
        prefs.edit().putString(KEY_RECORDS, trimmed.toString()).apply()
    }

    fun wakeRecords(): List<WakeRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                WakeRecord(
                    at = o.optLong("at"),
                    alarmId = o.optInt("alarmId"),
                    elapsedMs = o.optLong("elapsedMs"),
                    test = o.optBoolean("test")
                )
            }
        }.getOrElse { emptyList() }
    }

    /** 처음 실행 여부(온보딩 권한 안내에 쓴다). */
    fun isFirstRun(): Boolean = !prefs.getBoolean(KEY_SEEN, false)

    fun markSeen() {
        prefs.edit().putBoolean(KEY_SEEN, true).apply()
    }

    // ------------------------------------------------------------------ JSON
    private fun alarmToJson(a: Alarm): JSONObject {
        val days = JSONArray()
        a.days.sortedBy { it.value }.forEach { days.put(it.value) }
        val missions = JSONArray()
        a.missions.forEach { missions.put(it.key) }
        return JSONObject()
            .put("id", a.id)
            .put("hour", a.hour)
            .put("minute", a.minute)
            .put("days", days)
            .put("oneShot", a.oneShot)
            .put("intervalMinutes", a.intervalMinutes)
            .put("difficulty", a.difficulty.key)
            .put("missions", missions)
            .put("enabled", a.enabled)
    }

    private fun alarmFromJson(o: JSONObject): Alarm {
        val days = mutableSetOf<DayOfWeek>()
        val dayArr = o.optJSONArray("days") ?: JSONArray()
        for (i in 0 until dayArr.length()) {
            val v = dayArr.optInt(i)
            DayOfWeek.entries.firstOrNull { it.value == v }?.let { days.add(it) }
        }
        val missions = mutableSetOf<MissionType>()
        val missionArr = o.optJSONArray("missions") ?: JSONArray()
        for (i in 0 until missionArr.length()) {
            missions.add(MissionType.fromKey(missionArr.optString(i)))
        }
        return Alarm(
            id = o.optInt("id"),
            hour = o.optInt("hour"),
            minute = o.optInt("minute"),
            days = days,
            oneShot = o.optBoolean("oneShot", false),
            intervalMinutes = o.optInt("intervalMinutes", 5),
            difficulty = Difficulty.fromKey(o.optString("difficulty")),
            missions = if (missions.isEmpty()) setOf(MissionType.DRAW) else missions,
            enabled = o.optBoolean("enabled", true)
        )
    }

    private fun sessionToJson(s: Session): JSONObject = JSONObject()
        .put("alarmId", s.alarmId)
        .put("token", s.token)
        .put("startedAt", s.startedAt)
        .put("stage", s.stage)
        .put("firstMission", s.firstMission.key)
        .put("finalMission", s.finalMission.key)
        .put("shape1", s.shape1)
        .put("shape2", s.shape2)
        .put("color1", s.color1)
        .put("color2", s.color2)
        .put("nextRepeatAt", s.nextRepeatAt)
        .put("test", s.test)

    private fun sessionFromJson(o: JSONObject): Session = Session(
        alarmId = o.optInt("alarmId"),
        token = o.optString("token"),
        startedAt = o.optLong("startedAt"),
        stage = o.optInt("stage", Session.STAGE_FIRST),
        firstMission = MissionType.fromKey(o.optString("firstMission")),
        finalMission = MissionType.fromKey(o.optString("finalMission")),
        shape1 = o.optString("shape1", "star"),
        shape2 = o.optString("shape2", "heart"),
        color1 = o.optString("color1", "#E5484D"),
        color2 = o.optString("color2", "#2F6FE0"),
        nextRepeatAt = o.optLong("nextRepeatAt"),
        test = o.optBoolean("test", false)
    )

    companion object {
        private const val KEY_ALARMS = "alarms"
        private const val KEY_SESSION = "session"
        private const val KEY_RECORDS = "wake_records"
        private const val KEY_SEEN = "first_run_seen"
    }
}
