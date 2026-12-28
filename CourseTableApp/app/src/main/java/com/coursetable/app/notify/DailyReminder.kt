package com.coursetable.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.TermCalendar
import com.coursetable.app.engine.ReminderPlanner
import com.coursetable.app.engine.TimeText
import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.WEEKDAY_SHORT
import com.coursetable.app.model.courseDisplayName
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 课程通知中心：
 *  - 锁屏可显示的高优先级通知频道；
 *  - 模式0：每天定时汇总当天课程；
 *  - 模式1：每节课前 N 分钟单独提醒（逐节精确闹钟，滚动 7 天窗口，开机/时区变更自动恢复）。
 */
object DailyReminder {

    const val CHANNEL_ID = "course_reminders"
    const val CHANNEL_MSG_ID = "course_messages"
    const val ACTION_DAILY = "com.coursetable.app.action.DAILY_FIRE"
    const val ACTION_CLASS = "com.coursetable.app.action.CLASS_FIRE"
    const val ACTION_REPLAN = "com.coursetable.app.action.REPLAN"
    const val ACTION_MIDNIGHT = "com.coursetable.app.action.MIDNIGHT_CLEANUP"
    private const val RC_DAILY = 1024
    private const val RC_BASE = 3000
    private const val RC_MIDNIGHT = 4096
    private const val KEY_CODES = "class_alarm_codes"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // 已创建的频道尊重用户在系统设置中的重要级别和锁屏权限。
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val ch = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.lesson_notification_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.lesson_notification_channel_desc)
                enableVibration(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC   // 锁屏可显示内容
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setShowBadge(false)
                }
            }
            nm.createNotificationChannel(ch)
        }
    }

    /** 软件消息频道：应用内消息通知（不依赖日历与时钟），锁屏可见。 */
    fun ensureMessageChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // 已创建的频道尊重用户在系统设置中的重要级别和锁屏权限。
            if (nm.getNotificationChannel(CHANNEL_MSG_ID) != null) return
            val ch = NotificationChannel(
                CHANNEL_MSG_ID,
                context.getString(R.string.lesson_message_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.lesson_message_channel_desc)
                enableVibration(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC   // 锁屏可显示内容
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setShowBadge(false)
                }
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** 依设置重新调度：模式0=每日汇总；模式1=逐节课前提醒。 */
    fun reschedule(context: Context) {
        ensureChannel(context)
        ensureMessageChannel(context)
        val store = Store(context)
        cancelAll(context)
        val schedule = store.schedule() ?: return
        if (!store.notifyEnabled) return
        if (store.notifyVia == 1) return   // 手机日历模式：由系统日历负责提醒，不排本机闹钟
        armMidnightCleanup(context)        // 北京时间 24:00 自动清理已发生闹钟
        when (store.notifyMode) {
            1 -> planClassAlarms(context, store, schedule)
            else -> planDailyAlarm(context, store)
        }
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(dailyPending(context))
        am.cancel(midnightPending(context))
        val codes = loadCodes(context)
        for (code in codes) {
            am.cancel(classPending(context, code, null))
        }
        clearCodes(context)
    }

    fun cancel(context: Context) = cancelAll(context)

    // ---------------- 模式0：每日定时汇总 ----------------
    private fun planDailyAlarm(context: Context, store: Store) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val (h, m) = store.notifyTime
        val next = ReminderPlanner.nextDaily(LocalDateTime.now(), LocalTime.of(h, m))
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        setAlarm(am, at, dailyPending(context), store.notifyVia != 2)   // 软件消息用非精确闹钟
    }

    private fun dailyPending(context: Context): PendingIntent {
        val i = Intent(context, DailySummaryReceiver::class.java).setAction(ACTION_DAILY)
        return PendingIntent.getBroadcast(
            context, RC_DAILY, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // ---------------- 模式1：每节课前提醒（滚动 7 天窗口） ----------------
    private fun planClassAlarms(context: Context, store: Store, schedule: Schedule) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val codes = ArrayList<Int>()
        val now = LocalDateTime.now()
        for (group in ReminderPlanner.groupedAlerts(schedule, now, store.classLeadMin)) {
            val first = group.first()
            val at = first.fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (at <= System.currentTimeMillis()) continue
            val code = RC_BASE + codes.size
            val extra = courseExtras(first.course, first.date, schedule).apply {
                putInt("notificationId", 10000 + (first.fireAt.hashCode() and 0x0fffffff))
                if (group.size > 1) {
                    putString("group", group.joinToString("\n\n") { alert ->
                        val e = alert.course
                        val (label, range) = TimeText.slotLabelAndRange(e.startSlot, e.slotSpan, schedule.timePairs)
                        courseDisplayName(e) + " · " + label + " " + range +
                            (if (e.room.isNotBlank()) "\n教室：" + e.room else "")
                    })
                    putInt("groupSize", group.size)
                }
            }
            setAlarm(am, at, classPending(context, code, extra), store.notifyVia != 2)
            codes.add(code)
        }
        clearCodes(context)
        storeCodes(context, codes)
    }

    private fun courseExtras(e: CourseEntry, date: LocalDate, schedule: Schedule): Bundle {
        val (label, range) = TimeText.slotLabelAndRange(e.startSlot, e.slotSpan, schedule.timePairs)
        return Bundle().apply {
            putString("name", courseDisplayName(e))
            putString("label", label)
            putString("range", range)
            putString("teacher", e.teacher.trim())
            putString("room", e.room.trim())
            putString("date", date.toString())
            putString("weeks", e.weeksText.trim())
        }
    }

    private fun setAlarm(am: AlarmManager, at: Long, pi: PendingIntent, exact: Boolean) {
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (se: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun classPending(context: Context, code: Int, extra: Bundle?): PendingIntent {
        val i = Intent(context, ClassReminderReceiver::class.java).setAction(ACTION_CLASS)
        if (extra != null) i.putExtras(extra)
        return PendingIntent.getBroadcast(
            context, code, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun storeCodes(context: Context, codes: List<Int>) {
        val arr = JSONArray()
        codes.forEach { arr.put(it) }
        context.getSharedPreferences("coursetable", Context.MODE_PRIVATE)
            .edit().putString(KEY_CODES, arr.toString()).apply()
    }

    private fun loadCodes(context: Context): List<Int> {
        val s = context.getSharedPreferences("coursetable", Context.MODE_PRIVATE)
            .getString(KEY_CODES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(s)
            (0 until arr.length()).map { arr.getInt(it) }
        }.getOrDefault(emptyList())
    }

    private fun clearCodes(context: Context) {
        context.getSharedPreferences("coursetable", Context.MODE_PRIVATE)
            .edit().remove(KEY_CODES).apply()
    }

    // ---------------- 北京时间 24:00 清理已发生闹钟 ----------------
    /** 午夜清理：取消全部已发生闹钟，并重排后续滚动窗口。 */
    fun midnightCleanup(context: Context) {
        cancelAll(context)
        reschedule(context)
    }

    private fun armMidnightCleanup(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val zone = ZoneId.of("Asia/Shanghai")
        val at = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, midnightPending(context))
        } catch (se: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, midnightPending(context))
        }
    }

    private fun midnightPending(context: Context): PendingIntent {
        val i = Intent(context, MidnightCleanupReceiver::class.java).setAction(ACTION_MIDNIGHT)
        return PendingIntent.getBroadcast(
            context, RC_MIDNIGHT, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 是否“软件消息”方式（via=2）：消息风格、非闹铃风格。 */
    private fun isMessage(context: Context): Boolean = Store(context).notifyVia == 2

    // ---------------- 通知构建与发送 ----------------
    fun openDayIntent(context: Context, date: String?): PendingIntent {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (date != null) putExtra(MainActivity.EXTRA_OPEN_DAY, date)
        }
        return PendingIntent.getActivity(
            context, date?.hashCode() ?: 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun postDaily(context: Context) {
        ensureChannel(context)
        if (!hasPermission(context)) return
        val store = Store(context)
        if (!store.notifyEnabled || store.notifyVia == 1 || store.notifyMode != 0) return
        ensureMessageChannel(context)
        val schedule = store.schedule() ?: return
        val today = LocalDate.now()
        val body = buildSummary(context, schedule, today)
        val fmt = DateTimeFormatter.ofPattern("M月d日")
        val dayName = WEEKDAY_SHORT[TermCalendar.indexOfDay(today.dayOfWeek)]
        val cal = TermCalendar(schedule.week1Monday, schedule.weekCount)
        val week = cal.weekOf(today)
        val title = if (week != null) {
            context.getString(R.string.notify_title, "$dayName ${today.format(fmt)} · 第${week}周")
        } else context.getString(R.string.notify_title, dayName + today.format(fmt))
        notify(
            context, 2001, title,
            body ?: context.getString(R.string.notify_no_class),
            openDayIntent(context, today.toString()), !isMessage(context)
        )
    }

    fun postClass(context: Context, extra: Bundle?) {
        ensureChannel(context)
        ensureMessageChannel(context)
        if (!hasPermission(context)) return
        val store = Store(context)
        if (!store.notifyEnabled || store.notifyVia == 1 || store.notifyMode != 1) return
        val group = extra?.getString("group")
        val id = extra?.getInt("notificationId", 2002) ?: 2002
        if (!group.isNullOrEmpty()) {
            notify(context, id, "课程提醒 · " + extra?.getInt("groupSize", 2) + " 门课",
                group, openDayIntent(context, extra?.getString("date")), !isMessage(context))
            return
        }
        val name = extra?.getString("name") ?: "课程"
        val label = extra?.getString("label") ?: ""
        val range = extra?.getString("range") ?: ""
        val teacher = extra?.getString("teacher") ?: ""
        val room = extra?.getString("room") ?: ""
        val weeks = extra?.getString("weeks") ?: ""
        val date = extra?.getString("date")
        val title = "上课提醒 · $name"
        val sb = StringBuilder("即将上课：$name")
        if (label.isNotEmpty() || range.isNotEmpty()) sb.append("\n[$label ${range.trim()}]")
        if (teacher.isNotEmpty()) sb.append("\n教师：").append(teacher)
        if (room.isNotEmpty()) sb.append("\n教室：").append(room)
        if (weeks.isNotEmpty()) sb.append("\n周次：").append(weeks)
        notify(context, id, title, sb.toString(), openDayIntent(context, date), !isMessage(context))
    }

    /** 用户主动点击设置中的测试按钮；不修改课表、不写日历、不启动课程调度。 */
    fun postTest(context: Context, alarmStyle: Boolean = false): Boolean {
        ensureChannel(context)
        ensureMessageChannel(context)
        if (!hasPermission(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = nm.getNotificationChannel(if (alarmStyle) CHANNEL_ID else CHANNEL_MSG_ID)
        if (ch?.importance == NotificationManager.IMPORTANCE_NONE) return false
        return notify(context, 2099, "课程表 · 测试提醒",
            "这是一条由你发起的测试提醒，不是真实课程。", openDayIntent(context, LocalDate.now().toString()), alarmStyle)
    }

    private fun notify(
        context: Context,
        id: Int,
        title: String,
        content: String,
        contentIntent: PendingIntent,
        alarmStyle: Boolean
    ): Boolean {
        val channel = if (alarmStyle) CHANNEL_ID else CHANNEL_MSG_ID
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(content.lines().firstOrNull() ?: content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (alarmStyle) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (alarmStyle && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                // 自带时钟：全屏响铃界面（循环播放所选铃声）
                b.setFullScreenIntent(alarmRingPending(context, title, content), true)
            } catch (ignored: Throwable) {
            }
        }
        return try {
            NotificationManagerCompat.from(context).notify(id, b.build())
            true
        } catch (se: SecurityException) {
            false
        }
    }

    private fun alarmRingPending(context: Context, title: String, text: String): PendingIntent {
        val i = Intent(context, com.coursetable.app.ui.AlarmRingActivity::class.java).apply {
            putExtra(com.coursetable.app.ui.AlarmRingActivity.EXTRA_TITLE, title)
            putExtra(com.coursetable.app.ui.AlarmRingActivity.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 2003, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showToastIfDenied(context: Context) {
        if (!hasPermission(context)) {
            Toast.makeText(context, R.string.notify_permission_hint, Toast.LENGTH_LONG).show()
        }
    }

    fun buildSummary(context: Context, schedule: Schedule, date: LocalDate): String? {
        val cal = TermCalendar(schedule.week1Monday, schedule.weekCount)
        val week = cal.weekOf(date) ?: return null
        val dayIdx = TermCalendar.indexOfDay(date.dayOfWeek)
        val list = schedule.entriesOn(week, dayIdx)
        if (list.isEmpty()) return null
        val sb = StringBuilder()
        for (e in list) {
            val (label, range) = TimeText.slotLabelAndRange(e.startSlot, e.slotSpan, schedule.timePairs)
            if (sb.isNotEmpty()) sb.append("\n")
            sb.append("[$label ${range.trim()}] ").append(courseDisplayName(e))
            val det = mutableListOf<String>()
            if (e.teacher.isNotBlank()) det.add(e.teacher.trim())
            if (e.room.isNotBlank()) det.add(e.room.trim())
            if (det.isNotEmpty()) sb.append("\n").append(det.joinToString(" · "))
        }
        return sb.toString()
    }
}

private typealias Bundle = android.os.Bundle

/** 每日汇总到点触发。 */
class DailySummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DailyReminder.ACTION_DAILY) {
            DailyReminder.postDaily(context)
            DailyReminder.reschedule(context) // 续排次日
        }
    }
}

/** 每节课前提醒到点触发（并滚动续排窗口）。 */
class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DailyReminder.ACTION_CLASS) {
            DailyReminder.postClass(context, intent.extras)
            DailyReminder.reschedule(context)
        }
    }
}

/** 开机/升级/时区变化/日期变化后恢复调度。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> DailyReminder.reschedule(context)
        }
    }
}

/** 北京时间 24:00：消去已发生闹钟，并重排后续提醒。 */
class MidnightCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DailyReminder.ACTION_MIDNIGHT) {
            DailyReminder.midnightCleanup(context)
        }
    }
}
