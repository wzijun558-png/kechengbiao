package com.coursetable.app.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import com.coursetable.app.data.Store
import com.coursetable.app.engine.TermDates
import com.coursetable.app.engine.TermCalendar
import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Android 32 framework simulation: actual production notification construction and AlarmManager registration. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class AndroidNotificationTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val nm get() = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Test fun explicitTestMessageAndAlarmUseSeparateChannels() {
        assertTrue(DailyReminder.postTest(ctx, false))
        val msg = nm.activeNotifications.first { it.id == 2099 }.notification
        assertEquals(DailyReminder.CHANNEL_MSG_ID, msg.channelId)
        assertEquals("课程表 · 测试提醒", msg.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(Notification.CATEGORY_REMINDER, msg.category)
        assertNotNull(msg.contentIntent)
        assertTrue(DailyReminder.postTest(ctx, true))
        val alarm = nm.activeNotifications.first { it.id == 2099 }.notification
        assertEquals(DailyReminder.CHANNEL_ID, alarm.channelId)
        assertEquals(Notification.CATEGORY_ALARM, alarm.category)
        assertNotNull(alarm.fullScreenIntent)
        assertNotNull(alarm.contentIntent)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(DailyReminder.CHANNEL_MSG_ID).importance)
    }

    @Test fun actualDailyAndClassReceiversUseScheduleAndPreference() {
        val date = LocalDate.now()
        val entry = CourseEntry(TermCalendar.indexOfDay(date.dayOfWeek), "模拟课程", "模拟教师",
            "", emptySet(), false, false, "模拟教室", 1, 2, "模拟课程")
        val store = Store(ctx)
        store.saveSchedule(Schedule(listOf("合成测试课表"), TermDates.mondayOf(date),
            4, "", DEFAULT_WEEKDAY_NAMES, listOf(entry)), "test")
        store.notifyVia = 2
        store.notifyEnabled = true
        store.notifyMode = 0
        DailySummaryReceiver().onReceive(ctx, android.content.Intent(DailyReminder.ACTION_DAILY))
        val daily = nm.activeNotifications.first { it.id == 2001 }.notification
        assertEquals(DailyReminder.CHANNEL_MSG_ID, daily.channelId)
        assertTrue(daily.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().contains("模拟课程"))
        val alarmManager = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        assertTrue(Shadows.shadowOf(alarmManager).scheduledAlarms.isNotEmpty())
        store.notifyMode = 1
        val extra = Bundle().apply { putString("name","模拟课程"); putInt("notificationId", 7301) }
        ClassReminderReceiver().onReceive(ctx, android.content.Intent(DailyReminder.ACTION_CLASS).putExtras(extra))
        val lesson = nm.activeNotifications.first { it.id == 7301 }.notification
        assertTrue(lesson.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("模拟课程"))
        store.notifyEnabled = false
        DailyReminder.reschedule(ctx)
        assertTrue(Shadows.shadowOf(alarmManager).scheduledAlarms.isEmpty())
        ClassReminderReceiver().onReceive(ctx, android.content.Intent(DailyReminder.ACTION_CLASS).putExtra("notificationId", 7302))
        assertFalse(nm.activeNotifications.any { it.id == 7302 })
    }
}
