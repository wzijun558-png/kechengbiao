package com.coursetable.app.ui

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.ImageView
import java.time.LocalTime
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.notify.DailyReminder
import com.coursetable.app.util.AlarmRinger
import com.coursetable.app.util.CalendarSync
import com.coursetable.app.util.UpdateChecker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 设置：课程通知（锁屏可见，可选「时钟/手机日历」）、更新检查、学期起点、导入等。 */
class SettingsFragment : Fragment() {

    companion object {
        const val TAG = "settings"
        private const val REQ_CALENDAR = 501
        private const val REQ_RINGTONE = 502
    }

    private var root: View? = null
    private var viaGuard = false

    override fun onDestroyView() {
        // Do not keep a detached local-image drawable in the fragment's former view tree.
        root?.findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork)?.setImageDrawable(null)
        root = null
        super.onDestroyView()
    }

    internal fun refreshOutfit() {
        val act = activity as? MainActivity ?: return
        val v = root ?: return
        JilongLook.active(act.store)?.let { look ->
            v.findViewById<View>(R.id.settingsJilongPanel).visibility=View.VISIBLE
            v.findViewById<ImageView>(R.id.settingsJilongPortrait).apply {
                val portraitRes=look.chibiRes
                setImageResource(portraitRes)
                contentDescription="Q版霁珑 · "+look.outfit.title
                setOnClickListener { act.showJilongArt(portraitRes,"Q版霁珑 · "+look.outfit.title) }
            }
            v.findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork).apply {
                visibility = View.VISIBLE
                if (displayedOutfit != look.outfit || drawable == null) act.bindJilongArtwork(this,look)
                setOnClickListener { act.showSelectedJilongArt(look.outfit) }
            }
            v.findViewById<View>(R.id.settingsJilongWardrobe).setOnClickListener { act.showJilongWardrobe() }
            v.findViewById<TextView>(R.id.settingsJilongGreeting).text =
                JilongGreeting.forHour(LocalTime.now().hour)+"，愿今日学习顺遂。\n"+look.sceneTitle
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val v = inflater.inflate(R.layout.fragment_settings, container, false)
        root = v
        val act = activity as? MainActivity ?: return v
        val store = act.store
        refreshOutfit()

        val swNotify = v.findViewById<MaterialSwitch>(R.id.swNotify)
        val swWeekend = v.findViewById<MaterialSwitch>(R.id.swWeekend)
        val rgVia = v.findViewById<RadioGroup>(R.id.rgVia)
        val rbClock = v.findViewById<RadioButton>(R.id.rbClock)
        val rbCalendar = v.findViewById<RadioButton>(R.id.rbCalendar)
        val rbApp = v.findViewById<RadioButton>(R.id.rbApp)
        val rowViaHint = v.findViewById<TextView>(R.id.rowViaHint)
        val rowClearCalSync = v.findViewById<TextView>(R.id.rowClearCalSync)
        val rowRingtone = v.findViewById<TextView>(R.id.rowRingtone)
        val rowTimingLabel = v.findViewById<TextView>(R.id.rowTimingLabel)
        val rowTime = v.findViewById<TextView>(R.id.rowNotifyTime)
        val rowTerm = v.findViewById<TextView>(R.id.rowTermStart)
        val rowPeriods = v.findViewById<TextView>(R.id.rowPeriods)
        val rowImport = v.findViewById<View>(R.id.rowImport)
        val rowClear = v.findViewById<View>(R.id.rowClear)
        val rowAbout = v.findViewById<View>(R.id.rowAbout)
        val rowLead = v.findViewById<TextView>(R.id.rowLead)
        val rowModeHint = v.findViewById<TextView>(R.id.rowModeHint)
        val rowUpdate = v.findViewById<TextView>(R.id.rowUpdate)
        val rgMode = v.findViewById<RadioGroup>(R.id.rgMode)
        val rbDaily = v.findViewById<RadioButton>(R.id.rbDaily)
        val rbClass = v.findViewById<RadioButton>(R.id.rbClass)

        fun applyModeUi() {
            val via = store.notifyVia
            viaGuard = true
            rbClock.isChecked = via == 0
            rbCalendar.isChecked = via == 1
            rbApp.isChecked = via == 2
            viaGuard = false
            val isCalendar = via == 1
            rowTimingLabel.visibility = if (isCalendar) View.GONE else View.VISIBLE
            rgMode.visibility = if (isCalendar) View.GONE else View.VISIBLE
            rowModeHint.visibility = if (isCalendar) View.GONE else View.VISIBLE
            val mode = store.notifyMode
            rbDaily.isChecked = mode == 0
            rbClass.isChecked = mode == 1
            rowTime.visibility = if (!isCalendar && mode == 0) View.VISIBLE else View.GONE
            rowLead.visibility = if (!isCalendar && mode == 1) View.VISIBLE else View.GONE
            rowLead.text = "课前提醒时间：上课前 ${store.classLeadMin} 分钟（点按自定义 0-120）"
            rowRingtone.visibility = if (via == 0 && store.notifyEnabled) View.VISIBLE else View.GONE
            rowRingtone.text = "闹钟铃声：" +
                AlarmRinger.displayName(requireContext(), store.alarmRingtone, store.alarmRingtoneName) +
                "（点按选择）"
            rowViaHint.text = when (via) {
                1 -> "已选择手机日历：将课程写入系统日历，由日历在每节课前 ${store.classLeadMin} 分钟提醒。"
                2 -> "已选择软件消息：应用内消息通知（不依赖日历与时钟），锁屏可见。"
                else -> "已选择时钟：自带闹钟响铃（内置 20 款铃声，可自定义）；北京时间 24:00 自动清理已发生闹钟。"
            }
            rowModeHint.text = if (mode == 0) {
                "每天在设定时间推送当天全部课程（锁屏可见）。"
            } else {
                "每节课在其开始前 N 分钟单独提醒；课程当天自动生效，含锁屏显示。"
            }
        }

        fun calendarGranted(): Boolean =
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED

        /** 日历模式下显示“消除同步”入口（同步了事件才可见）。 */
        fun refreshCalSyncRow() {
            val count = CalendarSync.syncedEventCount(requireContext())
            val show = store.notifyVia == 1 && count > 0
            rowClearCalSync.visibility = if (show) View.VISIBLE else View.GONE
            rowClearCalSync.text = if (show) "消除日历同步（已同步 $count 条课程事件）" else "消除日历同步"
        }

        /** 按「启用开关 + 通知方式」统一协调：时钟→本机闹钟；手机日历→系统日历。 */
        fun syncNotifications() {
            if (!store.notifyEnabled) {
                DailyReminder.cancel(requireContext())
                Thread { runCatching { CalendarSync.reconcile(act.applicationContext) } }.start()
                refreshCalSyncRow()
                return
            }
            if (store.notifyVia == 1) {
                DailyReminder.cancel(requireContext())
                val s = act.currentSchedule()
                if (s == null) {
                    store.notifyVia = 0
                    applyModeUi()
                    Toast.makeText(requireContext(), "请先导入课表，再选择手机日历提醒", Toast.LENGTH_LONG).show()
                    return
                }
                if (calendarGranted()) runCalendarSync()
                else requestPermissions(
                    arrayOf(Manifest.permission.WRITE_CALENDAR, Manifest.permission.READ_CALENDAR),
                    REQ_CALENDAR
                )
            } else {
                Thread { runCatching { CalendarSync.reconcile(act.applicationContext) } }.start()
                DailyReminder.reschedule(requireContext())
                refreshCalSyncRow()
            }
        }

        fun refreshTexts() {
            val s = act.currentSchedule()
            val info = v.findViewById<TextView>(R.id.settingsScheduleInfo)
            info.text = buildString {
                if (s != null) {
                    append("当前课表：").append(s.termLabel)
                    s.infoLine?.let { append("\n").append(it) }
                    append("\n共 ").append(s.entries.size).append(" 条排课 · ")
                    append(s.weekCount).append(" 周 · 来源：").append(act.store.sourceName() ?: "导入文件")
                } else {
                    append(getString(R.string.no_schedule_hint))
                }
            }
            val (h, m) = store.notifyTime
            rowTime.text = getString(R.string.pref_notify_time) + "（" +
                String.format("%02d:%02d", h, m) + "）"
            rowTerm.text = getString(R.string.pref_term_start) + "（" +
                store.termStart.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) +
                "，周一）"
            applyModeUi()
            rowUpdate.text = "检查更新（当前版本 ${com.coursetable.app.BuildConfig.VERSION_NAME}）"
            refreshCalSyncRow()
        }

        swNotify.isChecked = store.notifyEnabled
        swWeekend.isChecked = store.showWeekend
        applyModeUi()

        swNotify.setOnCheckedChangeListener { _, checked ->
            store.notifyEnabled = checked
            applyModeUi()
            syncNotifications()
        }

        rgVia.setOnCheckedChangeListener { _, checkedId ->
            if (viaGuard) return@setOnCheckedChangeListener
            store.notifyVia = when (checkedId) {
                R.id.rbCalendar -> 1
                R.id.rbApp -> 2
                else -> 0
            }
            applyModeUi()
            syncNotifications()
        }

        rgMode.setOnCheckedChangeListener { _, checkedId ->
            store.notifyMode = if (checkedId == R.id.rbClass) 1 else 0
            applyModeUi()
            if (store.notifyEnabled) DailyReminder.reschedule(requireContext())
        }

        rowLead.setOnClickListener {
            val input = android.widget.EditText(requireContext()).apply {
                setText(store.classLeadMin.toString())
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                hint = "0-120 分钟"
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("课前提醒时间")
                .setMessage("上课前多少分钟提醒？（0-120，0 表示上课时提醒）")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定") { _, _ ->
                    val v = input.text.toString().trim()
                    if (v.isNotEmpty()) {
                        store.classLeadMin = v.toIntOrNull()?.coerceIn(0, 120) ?: store.classLeadMin
                        applyModeUi()
                        if (store.notifyEnabled) {
                            if (store.notifyVia == 1) syncNotifications() else DailyReminder.reschedule(requireContext())
                        }
                    }
                }
                .show()
        }

        rowTime.setOnClickListener {
            val (h, m) = store.notifyTime
            TimePickerDialog(requireContext(), { _, hh, mm ->
                store.notifyTime = hh to mm
                refreshTexts()
                if (store.notifyEnabled) DailyReminder.reschedule(requireContext())
            }, h, m, true).show()
        }

        rowTerm.setOnClickListener {
            val d = store.termStart
            android.app.DatePickerDialog(requireContext(), { _, yy, mm, dd ->
                val newStart = com.coursetable.app.engine.TermDates.mondayOf(LocalDate.of(yy, mm + 1, dd))
                store.termStart = newStart
                refreshTexts()
                val s = act.currentSchedule()
                if (s != null) {
                    val ns = s.copy(week1Monday = newStart)
                    act.store.saveSchedule(ns, act.store.sourceName())
                    act.refreshAll()
                }
                DailyReminder.reschedule(requireContext())
                if (store.notifyEnabled && store.notifyVia == 1) syncNotifications()
            }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        }

        rowPeriods.setOnClickListener {
            val s = act.currentSchedule()
            if (s == null) {
                Toast.makeText(requireContext(), "请先导入课表", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val input = android.widget.EditText(requireContext()).apply {
                setText(com.coursetable.app.engine.TimeText.displayPairs(s.timePairs))
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 6
            }
            val dlg = MaterialAlertDialogBuilder(requireContext())
                .setTitle("核对 / 调整节次时段")
                .setMessage("每行一个时段，如 1-2节 08:20-10:00。使用24小时制；可新增11-12节，无时间可删除对应行。")
                .setView(input).setNegativeButton("取消", null)
                .setPositiveButton("保存", null).create()
            dlg.setOnShowListener {
                dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    val lines = input.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    val pairs = com.coursetable.app.engine.TimeText.parsePairs(lines.joinToString("\n"))
                        .sortedBy { it.label.substringBefore("-").toInt() }
                    val valid = pairs.size == lines.size && pairs.isNotEmpty() &&
                        pairs.zipWithNext().all { (a,b) -> com.coursetable.app.engine.TimeText.toMinutes(a.end) <= com.coursetable.app.engine.TimeText.toMinutes(b.start) }
                    if (!valid) { input.error = "每行一个有效且不重叠的时段"; return@setOnClickListener }
                    store.saveSchedule(s.copy(timePairs = pairs), store.sourceName())
                    act.refreshAll()
                    syncNotifications()
                    dlg.dismiss()
                }
            }
            dlg.show()
        }

        swWeekend.setOnCheckedChangeListener { _, checked ->
            store.showWeekend = checked
            act.refreshAll()
        }

        rowClearCalSync.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("消除日历同步")
                .setMessage("将从系统日历中删除本应用同步的全部课程事件（含历史遗留）。课表数据不受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("消除") { _, _ ->
                    Thread {
                        val removed = CalendarSync.removeAll(requireContext())
                        act.runOnUiThread {
                            refreshCalSyncRow()
                            Toast.makeText(requireContext(), "已消除日历同步（删除 $removed 条事件）", Toast.LENGTH_SHORT).show()
                        }
                    }.start()
                }
                .show()
        }

        rowRingtone.setOnClickListener {
            val builtIn = AlarmRinger.builtInRingtones(requireContext())
            val items = (builtIn + "自定义铃声…").toTypedArray()
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("选择闹钟铃声")
                .setItems(items) { _, which ->
                    if (which < builtIn.size) {
                        act.store.alarmRingtone = "asset:" + builtIn[which]
                        act.store.alarmRingtoneName = builtIn[which]
                        applyModeUi()
                    } else {
                        pickCustomRingtone()
                    }
                }
                .setNegativeButton("取消", null)
                .show()
        }

        rowUpdate.setOnClickListener {
            rowUpdate.text = "正在检查更新…"
            UpdateChecker.checkAsync(requireContext()) { info ->
                rowUpdate.text = "检查更新（当前版本 ${com.coursetable.app.BuildConfig.VERSION_NAME}）"
                if (info == null) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("检查更新")
                        .setMessage(
                            "无法获取更新信息。\n当前版本 v" + com.coursetable.app.BuildConfig.VERSION_NAME +
                                "\n（更新清单地址在源码 UpdateChecker 顶部配置 GitHub 仓库）"
                        )
                        .setPositiveButton("好", null)
                        .show()
                } else if (!info.isNewer()) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("检查更新")
                        .setMessage("已是最新版本 v" + com.coursetable.app.BuildConfig.VERSION_NAME)
                        .setPositiveButton("好", null)
                        .show()
                } else {
                    val builder = MaterialAlertDialogBuilder(requireContext())
                        .setTitle("发现新版本 v${info.versionName}")
                        .setMessage(info.promptText())
                        .setPositiveButton("下载更新") { _, _ ->
                            UpdateChecker.downloadAndInstall(requireContext(), info)
                        }
                        .setNegativeButton("稍后", null)
                    builder.show()
                }
            }
        }

        rowImport.setOnClickListener { act.openImport() }

        rowClear.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pref_clear)
                .setMessage("将删除已导入的全部课程数据（设置保留）。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除") { _, _ -> act.onScheduleCleared() }
                .show()
        }

        v.findViewById<View>(R.id.rowTestNotification).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("通知自检")
                .setMessage("立即发送一条测试提醒，不修改课表或日历。闹铃式测试可能响铃，请先确认周围环境合适。")
                .setItems(arrayOf("普通消息测试", "闹铃式测试")) { _, index ->
                    val ok = DailyReminder.postTest(requireContext(), index == 1)
                    Toast.makeText(requireContext(), if (ok) "已提交测试通知，请下拉查看" else "系统阻止通知，请在应用通知权限中开启对应频道", Toast.LENGTH_LONG).show()
                }.setNegativeButton("取消", null).show()
        }

        rowAbout.setOnClickListener {
            val box = android.widget.LinearLayout(requireContext()).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                val pad = (20 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad / 2, pad, pad)
            }
            val explanation = TextView(requireContext()).apply {
                text = getString(R.string.time_rule)
                textSize = 14f
            }
            val version = TextView(requireContext()).apply {
                text = "课程表 v" + com.coursetable.app.BuildConfig.VERSION_NAME
                textSize = 16f
                setPadding(0, 24, 0, 24)
                isClickable = true
            }
            box.addView(explanation)
            box.addView(version)
            val about = MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pref_about)
                .setView(box)
                .setPositiveButton("好", null).create()
            var taps = 0
            var lastTap = 0L
            version.setOnClickListener {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastTap > 2000L) taps = 0
                lastTap = now
                if (++taps >= 7) {
                    taps = 0
                    about.dismiss()
                    if (store.jilongUnlocked) {
                        Toast.makeText(requireContext(), "星辰图书馆的门已经开启", Toast.LENGTH_SHORT).show()
                    } else {
                        val input = android.widget.EditText(requireContext()).apply {
                            hint = "输入图书馆的约定"
                            inputType = android.text.InputType.TYPE_CLASS_TEXT
                            isSingleLine = true
                        }
                        val secret = MaterialAlertDialogBuilder(requireContext())
                            .setTitle("星辰图书馆 · 访客验证")
                            .setMessage("只有知晓约定的人，才能点亮这盏灯。")
                            .setView(input).setNegativeButton("离开", null)
                            .setPositiveButton("解锁", null).create()
                        secret.setOnShowListener {
                            secret.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                                if (!com.coursetable.app.engine.ThemeChoice.acceptsKey(input.text.toString())) {
                                    input.error = "约定不符，再想一想"
                                } else {
                                    store.unlockJilong()
                                    store.theme = com.coursetable.app.engine.ThemeChoice.JILONG
                                    secret.dismiss()
                                    Toast.makeText(requireContext(), "霁珑已为你留灯", Toast.LENGTH_LONG).show()
                                    act.recreate()
                                }
                            }
                        }
                        secret.show()
                    }
                }
            }
            about.show()
        }

        refreshTexts()
        return v
    }

    /** 把当前课表全部课程写入系统日历（含提醒分钟），完成后 Toast 汇总。 */
    private fun runCalendarSync() {
        val act = activity as? MainActivity ?: return
        val schedule = act.currentSchedule() ?: return
        val rgVia = root?.findViewById<RadioGroup>(R.id.rgVia) ?: return
        rgVia.isEnabled = false
        Toast.makeText(requireContext(), "正在同步到系统日历…", Toast.LENGTH_SHORT).show()
        Thread {
            val msg = runCatching {
                CalendarSync.reconcile(act.applicationContext)
                "已同步 ${CalendarSync.syncedEventCount(requireContext())} 条课程事件到系统日历"
            }.getOrElse { e -> "同步失败：${e.message}" }
            act.runOnUiThread {
                rgVia.isEnabled = true
                val row = root?.findViewById<TextView>(R.id.rowClearCalSync)
                val count = CalendarSync.syncedEventCount(requireContext())
                if (row != null) {
                    val show = act.store.notifyVia == 1 && count > 0
                    row.visibility = if (show) View.VISIBLE else View.GONE
                    row.text = if (show) "消除日历同步（已同步 $count 条课程事件）" else "消除日历同步"
                }
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CALENDAR) {
            val ok = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            val act = activity as? MainActivity ?: return
            if (!ok) {
                act.store.notifyVia = 0
                val v = root ?: return
                viaGuard = true
                v.findViewById<RadioButton>(R.id.rbClock).isChecked = true
                v.findViewById<RadioButton>(R.id.rbCalendar).isChecked = false
                viaGuard = false
                Toast.makeText(requireContext(), "需要日历权限才能使用手机日历提醒，已切回时钟方式", Toast.LENGTH_LONG).show()
                return
            }
            if (act.store.notifyEnabled && act.store.notifyVia == 1) runCalendarSync()
        }
    }

    /** 打开系统文件选择器选自定义铃声。 */
    private fun pickCustomRingtone() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, REQ_RINGTONE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_RINGTONE || resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val act = activity as? MainActivity ?: return
        runCatching {
            requireContext().contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        act.store.alarmRingtone = "uri:" + uri.toString()
        act.store.alarmRingtoneName = queryRingtoneName(uri)
        val row = root?.findViewById<TextView>(R.id.rowRingtone)
        row?.text = "闹钟铃声：" +
            AlarmRinger.displayName(requireContext(), act.store.alarmRingtone, act.store.alarmRingtoneName) +
            "（点按选择）"
        Toast.makeText(requireContext(), "已设置自定义铃声", Toast.LENGTH_SHORT).show()
    }

    private fun queryRingtoneName(uri: Uri): String {
        var name = ""
        runCatching {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx) ?: ""
                }
            }
        }
        return name
    }
}
