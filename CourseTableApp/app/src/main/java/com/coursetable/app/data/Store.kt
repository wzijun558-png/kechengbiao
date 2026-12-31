package com.coursetable.app.data

import android.content.Context
import android.content.SharedPreferences
import com.coursetable.app.engine.JilongOutfit
import com.coursetable.app.engine.JilongRotation
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.ScheduleCodec
import java.time.LocalDate

/** 课表与设置持久化（SharedPreferences）。 */
class Store(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("coursetable", Context.MODE_PRIVATE)

    companion object {
        const val DEFAULT_TERM_START = "2026-08-31"   // 用户确认：第1周周一
        const val DEFAULT_WEEK_COUNT = 18
        private const val KEY_SCHEDULE = "schedule"
        private const val KEY_ARCHIVES = "archived_schedules"
        private const val KEY_MOVE_UNDO = "course_move_undo_v1"
        private const val KEY_SOURCE = "source_name"
        private const val KEY_TERM_START = "term_start"
        private const val KEY_NOTIFY = "notify_enabled"
        private const val KEY_NOTIFY_HOUR = "notify_hour"
        private const val KEY_NOTIFY_MIN = "notify_min"
        private const val KEY_WEEKEND = "show_weekend"
        private const val KEY_SELECTED = "selected_date"
        private const val KEY_DEFAULT_TERM_WEEKS = "default_term_weeks"
        private const val KEY_GUIDE = "import_guide_shown"
        private const val KEY_NOTIFY_MODE = "notify_mode"
        private const val KEY_CLASS_LEAD = "class_lead_min"
        private const val KEY_NOTIFY_VIA = "notify_via"
        private const val KEY_AUTO_UPDATE_DAY = "auto_update_day"
        private const val KEY_RINGTONE = "alarm_ringtone"
        private const val KEY_RINGTONE_NAME = "alarm_ringtone_name"
        private const val KEY_LEGACY_THEME = "theme_jilong"
        private const val KEY_THEME = "appearance_theme_v2"
        private const val KEY_JILONG_UNLOCKED = "jilong_unlocked_v2"
        private const val KEY_JILONG_OUTFIT = "jilong_outfit_v1"
        private const val KEY_ROTATE = "jilong_daily_v1"
        private const val KEY_ROTATION_SEED = "jilong_rotation_seed_v1"
        private const val KEY_MANUAL_DAY = "jilong_manual_day_v1"
        private const val KEY_LOCAL_ROTATE = "local_daily_v1"
        private const val KEY_LOCAL_SEED = "local_rotation_seed_v1"
    }

    fun schedule(): Schedule? {
        val json = sp.getString(KEY_SCHEDULE, null) ?: return null
        return runCatching { ScheduleCodec.fromJson(json) }.getOrNull()
    }

    data class SavedSchedule(val schedule: Schedule, val source: String?)
    private fun archiveKey(s: Schedule): String = s.termLabel
    fun savedSchedules(): List<SavedSchedule> {
        val items = LinkedHashMap<String, SavedSchedule>()
        runCatching {
            val arr = org.json.JSONArray(sp.getString(KEY_ARCHIVES, "[]"))
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val sch = ScheduleCodec.fromJsonObject(obj.getJSONObject("schedule"))
                items[archiveKey(sch)] = SavedSchedule(sch, obj.optString("source").ifBlank { null })
            }
        }
        schedule()?.let { items[archiveKey(it)] = SavedSchedule(it, sourceName()) }
        return items.values.sortedByDescending { it.schedule.week1Monday }
    }

    private fun encodeArchives(items: List<SavedSchedule>): String =
        org.json.JSONArray(items.map {
            org.json.JSONObject().put("schedule", ScheduleCodec.toJsonObject(it.schedule))
                .put("source", it.source ?: "")
        }).toString()

    fun saveSchedule(s: Schedule, sourceName: String?) {
        val items = savedSchedules().filter { archiveKey(it.schedule) != archiveKey(s) } +
            SavedSchedule(s, sourceName)
        val ed = sp.edit().putString(KEY_SCHEDULE, ScheduleCodec.toJson(s))
            .putString(KEY_ARCHIVES, encodeArchives(items))
        if (sourceName != null) ed.putString(KEY_SOURCE, sourceName) else ed.remove(KEY_SOURCE)
        ed.apply()
    }

    data class MoveUndo(val before: Schedule, val after: Schedule, val beforeDate: LocalDate)
    fun saveMoveUndo(before: Schedule, after: Schedule, date: LocalDate) {
        val obj = org.json.JSONObject().put("before", ScheduleCodec.toJsonObject(before))
            .put("after", ScheduleCodec.toJsonObject(after)).put("date", date.toString())
        sp.edit().putString(KEY_MOVE_UNDO, obj.toString()).apply()
    }
    fun clearMoveUndo() { sp.edit().remove(KEY_MOVE_UNDO).apply() }
    fun moveUndo(): MoveUndo? {
        val text = sp.getString(KEY_MOVE_UNDO, null) ?: return null
        return runCatching {
            val obj = org.json.JSONObject(text)
            val undo = MoveUndo(ScheduleCodec.fromJsonObject(obj.getJSONObject("before")),
                ScheduleCodec.fromJsonObject(obj.getJSONObject("after")), LocalDate.parse(obj.getString("date")))
            undo.takeIf { it.after == schedule() }
        }.getOrNull()
    }
    fun canUndoMove(): Boolean = moveUndo() != null

    val jilongUnlocked: Boolean get() = sp.getBoolean(KEY_JILONG_UNLOCKED, false)
    fun unlockJilong() {
        sp.edit().putBoolean(KEY_JILONG_UNLOCKED, true).apply()
    }

    var theme: com.coursetable.app.engine.ThemeChoice
        get() = com.coursetable.app.engine.ThemeChoice.restore(
            sp.getString(KEY_THEME, null), sp.getBoolean(KEY_LEGACY_THEME, false), jilongUnlocked
        )
        set(value) {
            if (value in com.coursetable.app.engine.ThemeChoice.available(jilongUnlocked)) {
                sp.edit().putString(KEY_THEME, value.name).apply()
            }
        }

    /** 切换普通主题不会清除衣橱偏好，但只能在专属主题开启时更改。 */
    private fun canDress() = JilongOutfit.canOpen(jilongUnlocked, theme)

    // Share the installation seed across Store instances (views also construct their own Store).
    private fun seed(key: String): Long = synchronized(sp) {
        if (sp.contains(key)) sp.getLong(key, 0L)
        else kotlin.random.Random.nextLong().also { sp.edit().putLong(key, it).apply() }
    }

    private var cachedPick: Pair<LocalDate, JilongRotation.PublicLook>? = null

    private fun automaticLook(date: LocalDate): JilongRotation.PublicLook? {
        if (!dailyOutfit || sp.getLong(KEY_MANUAL_DAY, Long.MIN_VALUE) == date.toEpochDay()) return null
        cachedPick?.let { if (it.first == date) return it.second }
        return JilongRotation.publicPick(date, seed(KEY_ROTATION_SEED)).also { cachedPick = date to it }
    }

    internal fun publicLook(date: LocalDate = LocalDate.now()): JilongRotation.PublicLook {
        automaticLook(date)?.let { return it }
        val fixed = if (jilongUnlocked) JilongOutfit.current(JilongOutfit.restore(sp.getString(KEY_JILONG_OUTFIT, null)))
            else JilongOutfit.SCHOLAR
        return JilongRotation.PublicLook(fixed, preferredAlternate(fixed))
    }

    var dailyOutfit: Boolean
        get() = canDress() && sp.getBoolean(KEY_ROTATE, true)
        set(enabled) {
            if (!canDress() || enabled == dailyOutfit) return
            val editor = sp.edit().putBoolean(KEY_ROTATE, enabled).remove(KEY_MANUAL_DAY)
            if (!enabled) {
                // Pin the image currently on screen, including its original/alternate choice.
                val current = publicLook()
                editor.putString(KEY_JILONG_OUTFIT, current.outfit.name)
                    .putBoolean(variantKey(current.outfit), current.alternate)
            }
            editor.apply()
        }

    var jilongOutfit: JilongOutfit
        get() = publicLook().outfit
        set(value) {
            if (canDress()) sp.edit()
                .putString(KEY_JILONG_OUTFIT, JilongOutfit.current(value).name)
                .putLong(KEY_MANUAL_DAY, LocalDate.now().toEpochDay()).apply()
        }

    // Only the secure dialog asks for this order. Neither the picked slot nor the list is saved.
    internal var localDailyOutfit: Boolean
        get() = canDress() && sp.getBoolean(KEY_LOCAL_ROTATE, true)
        set(enabled) {
            if (canDress()) sp.edit().putBoolean(KEY_LOCAL_ROTATE, enabled).apply()
        }

    internal fun localDailyOrder(imported: List<JilongOutfit>, date: LocalDate = LocalDate.now()) =
        if (!localDailyOutfit || imported.isEmpty()) emptyList()
        else JilongRotation.localOrder(date, seed(KEY_LOCAL_SEED), imported)

    /** Persist only bundled original/alternate choices. Local images are never a saved selection. */
    internal var sessionOutfit: com.coursetable.app.engine.JilongOutfit? = null

    fun jilongPanorama(outfit: com.coursetable.app.engine.JilongOutfit): Boolean =
        sp.getBoolean("jilong_panorama_v1_" + outfit.name, false)

    fun setJilongPanorama(outfit: com.coursetable.app.engine.JilongOutfit, panorama: Boolean) {
        if (outfit in com.coursetable.app.engine.JilongOutfit.selectable() &&
            com.coursetable.app.engine.JilongOutfit.canOpen(jilongUnlocked, theme)) {
            sp.edit().putBoolean("jilong_panorama_v1_" + outfit.name, panorama).apply()
        }
    }

    private fun variantKey(outfit: JilongOutfit) = "jilong_art_alternate_v1_" + outfit.name
    private fun preferredAlternate(outfit: JilongOutfit) =
        outfit != JilongOutfit.TIDE && sp.getBoolean(variantKey(outfit), false)

    fun jilongAlternate(outfit: JilongOutfit): Boolean =
        automaticLook(LocalDate.now())?.takeIf { it.outfit == outfit }?.alternate ?: preferredAlternate(outfit)

    fun setJilongAlternate(outfit: JilongOutfit, alternate: Boolean) {
        if (outfit != JilongOutfit.TIDE && canDress()) {
            val editor = sp.edit().putBoolean(variantKey(outfit), alternate)
            // Previewing a different outfit must not displace today's look.
            if (outfit == jilongOutfit) {
                editor.putString(KEY_JILONG_OUTFIT, outfit.name)
                    .putLong(KEY_MANUAL_DAY, LocalDate.now().toEpochDay())
            }
            editor.apply()
        }
    }

    fun sourceName(): String? = sp.getString(KEY_SOURCE, null)

    fun clearSchedule() {
        clearMoveUndo()
        val current = schedule()
        val remaining = savedSchedules().filter { current == null || archiveKey(it.schedule) != archiveKey(current) }
        sp.edit().remove(KEY_SCHEDULE).remove(KEY_SOURCE).putString(KEY_ARCHIVES, encodeArchives(remaining)).apply()
    }

    var termStart: LocalDate
        get() = runCatching { LocalDate.parse(sp.getString(KEY_TERM_START, DEFAULT_TERM_START)) }
            .getOrDefault(LocalDate.parse(DEFAULT_TERM_START))
        set(v) = sp.edit().putString(KEY_TERM_START, v.toString()).apply()

    /** 无课表时可用的默认周数；有课表时以 schedule.weekCount 为准。 */
    var defaultTermWeeks: Int
        get() = sp.getInt(KEY_DEFAULT_TERM_WEEKS, DEFAULT_WEEK_COUNT)
        set(v) = sp.edit().putInt(KEY_DEFAULT_TERM_WEEKS, v.coerceIn(1, 60)).apply()

    fun activeWeekCount(s: Schedule?): Int = s?.weekCount ?: defaultTermWeeks

    var notifyEnabled: Boolean
        get() = sp.getBoolean(KEY_NOTIFY, !com.coursetable.app.BuildConfig.DEBUG)
        set(v) = sp.edit().putBoolean(KEY_NOTIFY, v).apply()

    /** 每日通知时间(HH:mm)。默认 07:30。 */
    var notifyTime: Pair<Int, Int>
        get() = sp.getInt(KEY_NOTIFY_HOUR, 7) to sp.getInt(KEY_NOTIFY_MIN, 30)
        set(v) = sp.edit().putInt(KEY_NOTIFY_HOUR, v.first.coerceIn(0, 23))
            .putInt(KEY_NOTIFY_MIN, v.second.coerceIn(0, 59)).apply()

    var showWeekend: Boolean
        get() = sp.getBoolean(KEY_WEEKEND, false)
        set(v) = sp.edit().putBoolean(KEY_WEEKEND, v).apply()

    /** 只影响摸鱼计算器，不改变课前提醒。 */
    var travelMinutes: Int
        get() = sp.getInt("break_travel_minutes", 10).coerceIn(0, 60)
        set(v) = sp.edit().putInt("break_travel_minutes", v.coerceIn(0, 60)).apply()

    /** Per-term, per-week one-off animation; does not record attendance. */
    internal fun consumeMoyuVictory(term: String, monday: LocalDate): Boolean {
        val key = "$term|$monday"
        val seen = sp.getStringSet("moyu_victory_v1", emptySet()).orEmpty()
        if (key in seen) return false
        sp.edit().putStringSet("moyu_victory_v1", seen + key).apply()
        return true
    }

    var selectedDate: LocalDate
        get() = runCatching { LocalDate.parse(sp.getString(KEY_SELECTED, LocalDate.now().toString())) }
            .getOrDefault(LocalDate.now())
        set(v) = sp.edit().putString(KEY_SELECTED, v.toString()).apply()

    /** 通知模式：0=每日定时汇总当天课程；1=每节课前提醒。 */
    var notifyMode: Int
        get() = sp.getInt(KEY_NOTIFY_MODE, 0).let { if (it == 1) 1 else 0 }
        set(v) = sp.edit().putInt(KEY_NOTIFY_MODE, if (v == 1) 1 else 0).apply()

    /** 课前提醒提前分钟数（自定义 0-120，默认10分钟；0=上课时提醒）。 */
    var classLeadMin: Int
        get() = sp.getInt(KEY_CLASS_LEAD, 10).let { if (it in 0..120) it else 10 }
        set(v) = sp.edit().putInt(KEY_CLASS_LEAD, v.coerceIn(0, 120)).apply()

    /** 通知方式：0=时钟(自带闹钟)；1=手机日历(同步系统日历)；2=软件消息(应用内通知)。 */
    var notifyVia: Int
        get() = sp.getInt(KEY_NOTIFY_VIA, 0).let { if (it in 0..2) it else 0 }
        set(v) = sp.edit().putInt(KEY_NOTIFY_VIA, if (v in 0..2) v else 0).apply()

    /** 闹钟铃声：""=默认内置；"asset:<文件名>"=内置铃声；"uri:<contentUri>"=自定义铃声。 */
    var alarmRingtone: String
        get() = sp.getString(KEY_RINGTONE, "") ?: ""
        set(v) = sp.edit().putString(KEY_RINGTONE, v).apply()

    /** 自定义铃声的显示名。 */
    var alarmRingtoneName: String
        get() = sp.getString(KEY_RINGTONE_NAME, "") ?: ""
        set(v) = sp.edit().putString(KEY_RINGTONE_NAME, v).apply()

    /** 自动检查更新的日期（每日一次）。 */
    var lastAutoUpdateDay: String
        get() = sp.getString(KEY_AUTO_UPDATE_DAY, "") ?: ""
        set(v) = sp.edit().putString(KEY_AUTO_UPDATE_DAY, v).apply()

    /** 首次使用引导（无课表时仅提示一次）。 */
    var importGuideShown: Boolean
        get() = sp.getBoolean(KEY_GUIDE, false)
        set(v) = sp.edit().putBoolean(KEY_GUIDE, v).apply()
}

