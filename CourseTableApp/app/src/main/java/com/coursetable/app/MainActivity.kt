package com.coursetable.app

import android.Manifest
import android.app.Dialog
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.view.WindowManager
import com.coursetable.app.ui.JilongThemeArtView
import com.coursetable.app.ui.JilongArtSource
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.AdapterView
import android.widget.ArrayAdapter
import com.coursetable.app.engine.JilongWardrobeGroup
import com.coursetable.app.ui.JilongZoomImageView
import com.coursetable.app.ui.JilongGalleryHold
import com.coursetable.app.ui.JilongAlternateFiles
import com.coursetable.app.ui.JilongAlternateFiles.BatchMode
import androidx.activity.result.contract.ActivityResultContracts
import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.courseDisplayName
import com.coursetable.app.model.WEEKDAY_SHORT
import com.coursetable.app.engine.TimeText
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import com.coursetable.app.ui.JilongGreeting
import com.coursetable.app.ui.JilongLook
import com.coursetable.app.ui.JilongFrameDrawable
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentTransaction
import com.coursetable.app.data.Store
import com.coursetable.app.engine.TermCalendar
import com.coursetable.app.engine.DailyPlan
import com.coursetable.app.engine.JilongOutfit
import com.coursetable.app.engine.ThemeChoice
import android.widget.ImageView
import android.widget.TextView
import android.widget.RadioGroup
import com.coursetable.app.model.Schedule
import com.coursetable.app.notify.DailyReminder
import com.coursetable.app.ui.DayFragment
import com.coursetable.app.ui.DailySheet
import com.coursetable.app.ui.ImportFragment
import com.coursetable.app.ui.MonthFragment
import com.coursetable.app.ui.OverviewFragment
import com.coursetable.app.ui.SettingsFragment
import com.coursetable.app.ui.WeekFragment
import com.coursetable.app.util.CrashCatcher
import com.coursetable.app.util.CalendarSync
import com.coursetable.app.util.UpdateChecker
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OPEN_DAY = "open_day"
        private const val PERM_NOTIFY = 500
    }

    lateinit var store: Store
    private var mainFragments: MutableMap<String, Fragment> = LinkedHashMap()
    private var currentTag = WeekFragment.TAG
    private var initNavFlag = false
    private var activeSubTag: String? = null

    private var pendingAlternate: JilongOutfit? = null
    private var pendingCredential: JilongOutfit? = null
    // Session-only. Never restore authorization, bitmap, or local selection from saved state.
    private var localAccess: JilongOutfit? = null
    private var localArt: Bitmap? = null
    private var secureForLocal = false
    private var lockGeneration = 0
    private var wardrobeDialog: androidx.appcompat.app.AlertDialog? = null
    private var privateDialog: androidx.appcompat.app.AlertDialog? = null
    private var localViewer: Dialog? = null
    private var wardrobeRefresh: (() -> Unit)? = null

    private val credentialPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val outfit = pendingCredential
        pendingCredential = null
        if (result.resultCode == Activity.RESULT_OK && outfit != null &&
            ::store.isInitialized && JilongLook.active(store)?.outfit == outfit) {
            beginLocalAccess(outfit)
            showLocalManager(outfit)
        }
    }

    private val alternatePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val outfit = pendingAlternate
        pendingAlternate = null
        // Returning from the external picker must not reopen or display a private image.
        if (outfit != null && ::store.isInitialized && JilongLook.active(store) != null && uri != null) {
            val imported = JilongAlternateFiles.importImage(this, outfit, uri)
            Toast.makeText(this, if (imported) "已保存在本机，请重新验证后使用" else "导入失败，旧图片已保留", Toast.LENGTH_SHORT).show()
        }
    }

    private var pendingBatchMode: BatchMode? = null
    private val batchPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val mode = pendingBatchMode
        pendingBatchMode = null
        if (mode != null && uri != null && ::store.isInitialized && JilongLook.active(store) != null) {
            val app = applicationContext
            Toast.makeText(app, "正在检查衣装包…", Toast.LENGTH_SHORT).show()
            kotlin.concurrent.thread(name = "wardrobe-import") {
                val count = JilongAlternateFiles.importBatch(app, uri, mode)
                val message = when (count) {
                    -1 -> "未导入。请选择编号 00–30 的 31 张衣装图，勿选 Q 版包"
                    -2 -> "未全部写入，请检查存储空间后重新导入"
                    else -> if (mode == BatchMode.REPLACE) "已更新 $count 张，请重新验证后使用"
                        else "已导入 $count 张，保留已有 ${31-count} 张。请重新验证后使用"
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        pendingAlternate = savedInstanceState?.getString("pendingAlternate")?.let { JilongOutfit.restore(it) }

        store = Store(this)
        JilongAlternateFiles.migrate(this)
        setTheme(when (store.theme) {
            com.coursetable.app.engine.ThemeChoice.LILAC -> R.style.Theme_CourseTable_Lilac
            com.coursetable.app.engine.ThemeChoice.MINT -> R.style.Theme_CourseTable_Mint
            com.coursetable.app.engine.ThemeChoice.ROSE -> R.style.Theme_CourseTable_Rose
            com.coursetable.app.engine.ThemeChoice.AMBER -> R.style.Theme_CourseTable_Amber
            com.coursetable.app.engine.ThemeChoice.JILONG -> JilongLook.active(store)?.themeRes ?: R.style.Theme_CourseTable
            else -> R.style.Theme_CourseTable
        })
        super.onCreate(savedInstanceState)
        CrashCatcher.install(applicationContext)
        setContentView(R.layout.activity_main)
        val exclusive = JilongOutfit.canOpen(store.jilongUnlocked, store.theme)
        for (id in intArrayOf(R.id.jilongBanner, R.id.jilongScene, R.id.jilongSceneScrim, R.id.jilongSceneBorder)) {
            findViewById<View>(id).visibility = if (exclusive) View.VISIBLE else View.GONE
        }
        if (exclusive) {
            refreshJilongAppearance()
            findViewById<ImageView>(R.id.jilongOrnament).apply {
                setImageResource(R.drawable.jilong_ornament)
                contentDescription = "星辰翡翠吊坠"
                isClickable = true
                isFocusable = true
                setOnClickListener { showJilongWardrobe() }
            }
        }

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(false)
        supportActionBar?.title = getString(R.string.app_name)

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        bottomNav.setOnItemSelectedListener { item ->
            if (initNavFlag) return@setOnItemSelectedListener true
            when (item.itemId) {
                R.id.tab_week -> showMainTab(WeekFragment.TAG)
                R.id.tab_day -> { ensureMainFragment(DayFragment.TAG); showMainTab(DayFragment.TAG) }
                R.id.tab_month -> showMainTab(MonthFragment.TAG)
                else -> return@setOnItemSelectedListener false
            }
            true
        }
        if (savedInstanceState != null) {
            // 重建后丢弃被自动恢复的宿主内 Fragment，避免重复
            val mainTags = setOf(WeekFragment.TAG, DayFragment.TAG, MonthFragment.TAG)
            val ft = supportFragmentManager.beginTransaction()
            for (f in ArrayList(supportFragmentManager.fragments)) {
                if (f.isAdded || mainTags.contains(f.tag)) ft.remove(f)
            }
            ft.commitNowAllowingStateLoss()
        }
        if (savedInstanceState == null) {
            val openDay = intent.getStringExtra(EXTRA_OPEN_DAY)
            if (openDay != null) {
                runCatching { store.selectedDate = LocalDate.parse(openDay) }
            }
        }
        requestNotifPermission()
        DailyReminder.ensureChannel(this)
        DailyReminder.reschedule(this)

        // 恢复或进入默认周视图
        val fromNotif = intent.getStringExtra(EXTRA_OPEN_DAY) != null
        val tag = if (!fromNotif && savedInstanceState != null) {
            savedInstanceState.getString("tag") ?: WeekFragment.TAG
        } else if (fromNotif) {
            DayFragment.TAG
        } else {
            WeekFragment.TAG
        }
        initNavFlag = true
        showMainTab(tag)
        bottomNav.selectedItemId = when (tag) {
            DayFragment.TAG -> R.id.tab_day
            MonthFragment.TAG -> R.id.tab_month
            else -> R.id.tab_week
        }
        initNavFlag = false
        when(savedInstanceState?.getString("subTag")) {
            OverviewFragment.TAG -> openOverview()
            SettingsFragment.TAG -> openSettings()
            ImportFragment.TAG -> openImport()
        }
        // 不弹“欢迎/导入”对话框（避免与课表界面重叠）；导入入口：周课表空白页中央按钮 + ☰ 菜单
        // 联网自检测更新（每日最多一次，仅在有新版本时提示）
        autoCheckUpdate()
        // 崩溃弹窗延后到首帧后再展示，避免与其它界面/弹窗叠加
        val crashText = CrashCatcher.readAndClear(this)
        if (crashText != null) {
            findViewById<View>(android.R.id.content).post {
                if (isFinishing || isDestroyed) return@post
                val max = crashText.length
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("上次启动崩溃（详情已供排查）")
                    .setMessage(crashText.take(6000) + (if (max > 6000) "\n…(截断，共 $max 字符)" else ""))
                    .setPositiveButton("知道了", null)
                    .setNegativeButton("复制到剪贴板") { _, _ ->
                        val cm = getSystemService(android.content.ClipboardManager::class.java)
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("crash", crashText))
                    }
                    .show()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (localAccess != null) { lockLocalArt(); return }
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        if (bottomNav.visibility == android.view.View.GONE) {
            goBackToMain()
            return
        }
        super.onBackPressed()
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERM_NOTIFY)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingAlternate", pendingAlternate?.name)
        outState.putString("tag", currentTag)
        outState.putString("subTag",activeSubTag)
        super.onSaveInstanceState(outState)
    }

    // ---------- navigation ----------

    private fun showMainTab(tag: String) {
        currentTag = tag
        supportActionBar?.setDisplayHomeAsUpEnabled(false)
        findViewById<BottomNavigationView>(R.id.bottom_nav).visibility = View.VISIBLE
        ensureMainFragment(tag)
        // 同步幂等挂载：每个主 Fragment 只 add 一次；未挂载的先同步提交，避免异步时序重复 add
        for ((t, f) in mainFragments) {
            if (!f.isAdded) {
                supportFragmentManager.beginTransaction()
                    .add(R.id.container, f, t)
                    .commitNowAllowingStateLoss()
            }
        }
        val ft = supportFragmentManager.beginTransaction()
        ft.setTransition(FragmentTransaction.TRANSIT_FRAGMENT_FADE)
        for ((t, f) in mainFragments) {
            if (f.isAdded) {
                if (t == tag) ft.show(f) else ft.hide(f)
            }
        }
        ft.commitAllowingStateLoss()
        // 刷新数据型界面
        val current = mainFragments[tag]
        if (currentTag == WeekFragment.TAG) (current as? WeekFragment)?.refreshData()
        if (currentTag == DayFragment.TAG) (current as? DayFragment)?.refreshData()
        if (currentTag == MonthFragment.TAG) (current as? MonthFragment)?.refreshData()
    }

    private fun ensureMainFragment(tag: String) {
        if (mainFragments.containsKey(tag)) return
        val existing = supportFragmentManager.findFragmentByTag(tag)
        if (existing != null) {
            mainFragments[tag] = existing
            return
        }
        val f = when (tag) {
            WeekFragment.TAG -> WeekFragment()
            DayFragment.TAG -> DayFragment()
            MonthFragment.TAG -> MonthFragment()
            else -> WeekFragment()
        }
        mainFragments[tag] = f
    }

    private fun openSub(f: Fragment, tag: String) {
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        findViewById<BottomNavigationView>(R.id.bottom_nav).visibility = View.GONE
        val fm = supportFragmentManager
        val ft = fm.beginTransaction()
        // 先移除仍在容器里的其它子页面/旧主页面，避免重叠残留
        activeSubTag?.let { old ->
            if (old != tag) fm.findFragmentByTag(old)?.let { if (it.isAdded) ft.remove(it) }
        }
        ft.setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
        ft.replace(R.id.container, f, tag)
        ft.commitAllowingStateLoss()
        activeSubTag = tag
    }

    fun openOverview() = openSub(OverviewFragment(), OverviewFragment.TAG)
    fun openImport() = openSub(ImportFragment(), ImportFragment.TAG)
    fun openSettings() = openSub(SettingsFragment(), SettingsFragment.TAG)

    fun goBackToMain() {
        // 退出子页面：先真正移除，避免与主页面重叠
        val fm = supportFragmentManager
        activeSubTag?.let { old ->
            fm.findFragmentByTag(old)?.let { sub ->
                if (sub.isAdded) {
                    fm.beginTransaction().remove(sub).commitNowAllowingStateLoss()
                }
            }
        }
        activeSubTag = null
        showMainTab(currentTag)
        supportActionBar?.setDisplayHomeAsUpEnabled(false)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        bottomNav.visibility = View.VISIBLE
        bottomNav.selectedItemId = when (currentTag) {
            DayFragment.TAG -> R.id.tab_day
            MonthFragment.TAG -> R.id.tab_month
            else -> R.id.tab_week
        }
    }

    fun openDay(date: LocalDate) {
        store.selectedDate = date
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        bottomNav.visibility = android.view.View.VISIBLE
        bottomNav.selectedItemId = R.id.tab_day
        ensureMainFragment(DayFragment.TAG)
        showMainTab(DayFragment.TAG)
    }

    // ---------- data actions ----------

    fun currentSchedule(): Schedule? = store.schedule()

    fun currentCalendar(s: Schedule? = currentSchedule()): TermCalendar =
        if (s != null) TermCalendar(s.week1Monday, s.weekCount)
        else TermCalendar(store.termStart, store.defaultTermWeeks)

    fun onScheduleImported(s: Schedule, sourceName: String) {
        if (store.schedule() != s) store.clearMoveUndo()
        store.saveSchedule(s, sourceName)
        val today = LocalDate.now()
        store.selectedDate = if (TermCalendar(s.week1Monday, s.weekCount).isInTerm(today)) today else s.week1Monday
        if (store.termStart != s.week1Monday) store.termStart = s.week1Monday
        DailyReminder.reschedule(this)
        // 日历模式下重新同步：先彻底清掉旧事件（含标记兜底），再写入新课表
        if (store.notifyEnabled && store.notifyVia == 1) {
            Thread {
                val msg = runCatching {
                    CalendarSync.reconcile(this)
                    "已同步 ${CalendarSync.syncedEventCount(this)} 条课程事件到系统日历"
                }.getOrElse { e -> "日历同步失败：${e.message}" }
                runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }.start()
        }
        refreshAll()
        Toast.makeText(this, "导入成功：${s.entries.size} 条排课", Toast.LENGTH_SHORT).show()
        goBackToMain()
    }

    /** 原课表与预览完全一致才允许写入，避免旧弹窗覆盖后续编辑。 */
    fun applyScheduleEdit(expected: Schedule, updated: Schedule, oldDate: LocalDate, targetDate: LocalDate): Boolean {
        if (currentSchedule() != expected) {
            Toast.makeText(this, "课表已变化，请重新选择", Toast.LENGTH_LONG).show()
            return false
        }
        store.saveSchedule(updated, store.sourceName())
        store.saveMoveUndo(expected, updated, oldDate)
        store.selectedDate = targetDate
        refreshAfterEdit("调课成功，可撤销")
        return true
    }

    fun undoScheduleEdit(): Boolean {
        val undo = store.moveUndo() ?: return false
        store.saveSchedule(undo.before, store.sourceName())
        store.clearMoveUndo()
        store.selectedDate = undo.beforeDate
        refreshAfterEdit("已撤销调课")
        return true
    }

    private fun refreshAfterEdit(message: String) {
        DailyReminder.reschedule(this)
        if (store.notifyEnabled && store.notifyVia == 1) {
            Thread {
                runCatching { CalendarSync.reconcile(this) }.onFailure { e ->
                    runOnUiThread { Toast.makeText(this, "课表已保存，日历同步失败：" + (e.message ?: "请重试"), Toast.LENGTH_LONG).show() }
                }
            }.start()
        }
        refreshAll()
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    fun onScheduleCleared() {
        store.clearSchedule()
        DailyReminder.cancel(this)
        Thread { CalendarSync.reconcile(this) }.start()   // 课表清除时一并清掉系统日历里的同步事件
        refreshAll()
        Toast.makeText(this, "已清除课表", Toast.LENGTH_SHORT).show()
        goBackToMain()
    }

    fun refreshAll() {
        refreshDailyCaption()
        for ((t, f) in mainFragments) {
            if (!f.isAdded) continue
            when (t) {
                WeekFragment.TAG -> (f as WeekFragment).refreshData()
                DayFragment.TAG -> (f as DayFragment).refreshData()
                MonthFragment.TAG -> (f as MonthFragment).refreshData()
            }
        }
    }

    /** 诊断信息：把关键状态拼成文本，供用户复制回报。 */
    private fun autoCheckUpdate() {
        if (com.coursetable.app.BuildConfig.DEBUG) return
        val today = java.time.LocalDate.now().toString()
        if (store.lastAutoUpdateDay == today) return
        store.lastAutoUpdateDay = today
        UpdateChecker.checkAsync(this) { info ->
            if (info == null || !info.isNewer()) return@checkAsync
            MaterialAlertDialogBuilder(this)
                .setTitle("发现新版本 v${info.versionName}")
                .setMessage(info.promptText())
                .setPositiveButton("下载更新") { _, _ ->
                    UpdateChecker.downloadAndInstall(this, info)
                }
                .setNegativeButton("稍后", null)
                .show()
        }
    }

    /** 诊断信息：把关键状态拼成文本，供用户复制回报。 */
    private fun showDiag() {
        val sb = StringBuilder()
        runCatching {
            sb.append("App v").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
            sb.append("设备: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" / Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
                .append(")\n")
            val dm = resources.displayMetrics
            val cfg = resources.configuration
            sb.append("屏幕: ").append(dm.widthPixels).append('x').append(dm.heightPixels)
                .append("px, density ").append(dm.density)
                .append(", 系统字体缩放 fontScale=").append(cfg.fontScale)
                .append(", scaledDensity=").append(dm.scaledDensity).append('\n')
            val s = store.schedule()
            sb.append("课表: ").append(if (s == null) "无(未导入)" else "有")
            if (s != null) {
                sb.append(" 条目=").append(s.entries.size)
                    .append(" 周数=").append(s.weekCount)
                    .append(" 起点=").append(s.week1Monday)
                    .append(" 标题行数=").append(s.titleLines.size)
                sb.append("\n时间样本(名称|星期|节次|跨节|时间):\n")
                val sorted = s.entries.sortedWith(compareBy({ it.day }, { it.startSlot }, { it.endSlot() }, { it.name }))
                for (e in sorted.take(8)) {
                    val (label, range) = com.coursetable.app.engine.TimeText.slotLabelAndRange(e.startSlot, e.slotSpan, s.timePairs)
                    sb.append("  ").append(e.name.take(8)).append(" | 周").append(e.day + 1)
                        .append(" | 节").append(e.startSlot).append("-").append(e.endSlot())
                        .append(" | ").append(label).append(" ").append(range).append('\n')
                }
                sb.append("时间轨样本: ")
                for (slot in intArrayOf(1, 3, 5, 7, 9)) {
                    sb.append(com.coursetable.app.engine.TimeText.timeRange(slot, slot + 1, s.timePairs)).append("  ")
                }
                sb.append('\n')
            }
            sb.append("来源: ").append(store.sourceName() ?: "-")
            sb.append("\n设置: 通知开关=").append(store.notifyEnabled)
                .append(" 时间=").append(store.notifyTime.first).append(':').append(store.notifyTime.second)
                .append(" 显示周末=").append(store.showWeekend)
                .append(" 学期起点=").append(store.termStart)
            sb.append("\n选中日期: ").append(store.selectedDate)
            sb.append("\n当前Tab: ").append(currentTag)
            sb.append("\nFragment: ")
            for ((t, f) in mainFragments) {
                sb.append(t).append('=').append(if (f.isAdded) "已加" else "未加").append(' ')
            }
            sb.append("\n容器子View: ")
            val holder = findViewById<android.view.ViewGroup>(R.id.container)
            for (i in 0 until holder.childCount) {
                val child = holder.getChildAt(i)
                sb.append(child.javaClass.simpleName).append('[').append(child.width).append('x').append(child.height).append("] ")
            }
            sb.append("\n底部栏可见: ").append(findViewById<View>(R.id.bottom_nav).visibility == View.VISIBLE)
            val grid = findViewById<com.coursetable.app.ui.WeekGridView?>(com.coursetable.app.R.id.weekGrid)
            if (grid != null) {
                sb.append("\n周网格: w=").append(grid.width).append(" h=").append(grid.height)
                    .append(" shown=").append(grid.isShown)
            }
        }
        val text = sb.toString()
        MaterialAlertDialogBuilder(this)
            .setTitle("诊断信息（复制发回即可）")
            .setMessage(text)
            .setPositiveButton("知道了", null)
            .setNegativeButton("复制") { _, _ ->
                val cm = getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("diag", text))
            }
            .show()
    }

    // ---------- hidden Jilong wardrobe ----------
    private fun wardrobeImage(outfit: JilongOutfit): Int = JilongLook.of(outfit).bannerRes

    private fun publicArtSource(outfit: JilongOutfit): JilongArtSource =
        if (store.jilongAlternate(outfit)) JilongArtSource.ALTERNATE else JilongArtSource.ORIGINAL

    fun bindJilongArtwork(view: JilongThemeArtView, look: JilongLook) {
        val bitmap = localArt.takeIf { localAccess == look.outfit && store.jilongOutfit == look.outfit }
        view.bind(look, if (bitmap != null) JilongArtSource.LOCAL else publicArtSource(look.outfit), bitmap)
    }

    private fun refreshJilongArtwork() {
        val look = JilongLook.active(store)
        if (look == null) {
            findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)?.setImageDrawable(null)
            findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork)?.setImageDrawable(null)
            return
        }
        findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)?.let { bindJilongArtwork(it, look) }
        findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork)?.let { bindJilongArtwork(it, look) }
        wardrobeRefresh?.invoke()
    }

    private fun choosePublicArt(outfit: JilongOutfit, alternate: Boolean) {
        store.setJilongAlternate(outfit, alternate)
        // Choosing a normal bundled image is an explicit exit from local-image mode.
        if (localAccess == outfit) lockLocalArt() else refreshJilongArtwork()
    }

    @Suppress("DEPRECATION")
    private fun requestLocalAccess(outfit: JilongOutfit) {
        if (JilongLook.active(store)?.outfit != outfit) {
            Toast.makeText(this, "请先确认换装，再打开本地衣橱", Toast.LENGTH_SHORT).show()
            return
        }
        if (localAccess == outfit) { showLocalManager(outfit); return }
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguard.isDeviceSecure) {
            MaterialAlertDialogBuilder(this).setTitle("本地衣橱已锁定")
                .setMessage("请先在系统设置启用屏幕锁定（PIN、图案或密码）。本地图片不会在未验证时显示。")
                .setPositiveButton("知道了", null).show()
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent("本地衣橱", "使用设备锁屏凭据验证")
        if (intent == null) {
            Toast.makeText(this, "设备验证暂不可用，本地衣橱保持锁定", Toast.LENGTH_LONG).show()
            return
        }
        pendingCredential = outfit
        wardrobeDialog?.dismiss()
        try { credentialPicker.launch(intent) } catch (_: Exception) {
            pendingCredential = null
            Toast.makeText(this, "设备验证暂不可用，本地衣橱保持锁定", Toast.LENGTH_LONG).show()
        }
    }

    /** Called only after the device credential succeeds. Separated for deterministic UI tests. */
    private fun beginLocalAccess(outfit: JilongOutfit) {
        if (JilongLook.active(store)?.outfit != outfit) return
        lockGeneration++
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        secureForLocal = true
        localAccess = outfit
    }

    private fun chooseBatchMode(outfit: JilongOutfit) {
        fun pick(mode: BatchMode) {
            if (localAccess != outfit || JilongLook.active(store)?.outfit != outfit) return
            lockLocalArt()
            pendingBatchMode = mode
            try {
                batchPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            } catch (_: Exception) {
                pendingBatchMode = null
                Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show()
            }
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("批量导入本地衣装")
            .setMessage("请选择含 31 张图片的 ZIP，文件名从 00_ 到 30_。\n\n“只补空位”会保留已导入的图片。“全部替换”将覆盖已有的本地图片，无法撤销。原画和异画不受影响。")
            .setPositiveButton("只补空位") { _, _ -> pick(BatchMode.FILL_EMPTY) }
            .setNeutralButton("全部替换") { _, _ -> pick(BatchMode.REPLACE) }
            .setNegativeButton("取消", null)
            .create()
        showPrivateDialog(dialog)
    }

    private fun showPrivateDialog(dialog: androidx.appcompat.app.AlertDialog) {
        privateDialog = dialog
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener { if (privateDialog === dialog) privateDialog = null }
    }

    private fun showLocalManager(outfit: JilongOutfit) {
        if (localAccess != outfit || JilongLook.active(store)?.outfit != outfit) return
        wardrobeDialog?.dismiss()
        privateDialog?.dismiss()
        val has = JilongAlternateFiles.hasImage(this, outfit)
        val labels = listOf(if (has) "在课表中使用本地图片" else "在课表中使用本地图片（未导入）",
            "从本机导入或替换", "删除本地图片", "退出并锁定", "批量导入 ZIP")
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("本地衣橱 · " + outfit.subtitle)
            .setItems(labels.toTypedArray()) { _, index ->
                if (localAccess != outfit) return@setItems
                when(index) {
                    0 -> {
                        val bitmap = JilongAlternateFiles.read(this,outfit)
                        if (bitmap == null) {
                            Toast.makeText(this,"无可用本地图片，继续显示已选原画或异画",Toast.LENGTH_SHORT).show()
                            lockLocalArt()
                        } else {
                            localArt = bitmap
                            refreshJilongArtwork()
                        }
                    }
                    1 -> {
                        pendingAlternate = outfit
                        lockLocalArt()
                        try { alternatePicker.launch("image/*") } catch (_: Exception) {
                            pendingAlternate = null
                            Toast.makeText(this,"无法打开系统图片选择器",Toast.LENGTH_SHORT).show()
                        }
                    }
                    2 -> {
                        val confirm = MaterialAlertDialogBuilder(this)
                            .setTitle("删除此衣装的本地图片？")
                            .setMessage("原画、异画和课表数据不受影响。")
                            .setNegativeButton("取消", null)
                            .setPositiveButton("删除") { _, _ ->
                                if (localAccess == outfit) {
                                    val deleted = JilongAlternateFiles.delete(this, outfit)
                                    lockLocalArt()
                                    Toast.makeText(this, if (deleted) "本地图片已删除" else "删除未完成",Toast.LENGTH_SHORT).show()
                                }
                            }.create()
                        showPrivateDialog(confirm)
                    }
                    3 -> lockLocalArt()
                    4 -> chooseBatchMode(outfit)
                }
            }
            .setNegativeButton("返回", null).create()
        showPrivateDialog(dialog)
    }

    private fun schedulePublicWindow() {
        val generation = ++lockGeneration
        // Keep FLAG_SECURE through the frame replacing local imagery, including recents capture
        // during onPause; unlock only after the next public frames while this activity is resumed.
        val decor = window.decorView
        decor.postOnAnimation {
            decor.postOnAnimation {
                if (generation == lockGeneration && localAccess == null &&
                    lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    secureForLocal = false
                }
            }
        }
    }

    private fun lockLocalArt(allowPublicWindow: Boolean = true) {
        if (localAccess == null && !secureForLocal) return
        localAccess = null
        localArt = null
        lockGeneration++
        // Replace also the live Settings and wardrobe preview before dropping any secure window.
        refreshJilongArtwork()
        localViewer?.let {
            it.findViewById<ImageView>(R.id.jilongFullArtImage)?.setImageDrawable(null)
            it.dismiss()
        }
        localViewer = null
        privateDialog?.dismiss()
        privateDialog = null
        if (secureForLocal) {
            wardrobeDialog?.dismiss()
            if (allowPublicWindow) schedulePublicWindow()
        }
    }

    fun showSelectedJilongArt(outfit: JilongOutfit) {
        if (JilongLook.active(store) == null) return
        val bitmap = localArt.takeIf { localAccess == outfit && store.jilongOutfit == outfit }
        if (bitmap == null) {
            showJilongArt(wardrobeImage(outfit),outfit.title, startAlternate = store.jilongAlternate(outfit))
            return
        }
        val dialog = Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(26,22,33)) }
        val close = Button(this).apply { text = "关闭";setOnClickListener { dialog.dismiss() } }
        val full = JilongZoomImageView(this).apply { id = R.id.jilongFullArtImage;setImageBitmap(bitmap);contentDescription="本地图片" }
        layout.addView(close,LinearLayout.LayoutParams(-1,-2))
        layout.addView(full,LinearLayout.LayoutParams(-1,0,1f))
        dialog.setContentView(layout)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        localViewer = dialog
        dialog.setOnDismissListener {
            full.setImageDrawable(null)
            if (localViewer === dialog) localViewer = null
        }
        dialog.show()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.window?.setLayout(-1,-1)
    }

    /** 背景及边框随衣装更新；全局 Material 颜色由同一套主题资源在重建时应用。 */
    private fun refreshJilongAppearance() {
        val look = JilongLook.active(store) ?: return
        findViewById<View>(R.id.jilongBanner).background=GradientDrawable().apply {
            setColor(look.primary);cornerRadius=10f*resources.displayMetrics.density
            setStroke((resources.displayMetrics.density).toInt().coerceAtLeast(1),look.frame)
        }
        findViewById<View>(R.id.jilongBannerTextPanel).background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(ColorUtils.setAlphaComponent(look.primary,235),ColorUtils.setAlphaComponent(look.primary,180),ColorUtils.setAlphaComponent(look.primary,80))).apply { cornerRadius=6f*resources.displayMetrics.density }
        findViewById<TextView>(R.id.jilongBannerTitle).setTextColor(look.surface)
        findViewById<TextView>(R.id.jilongOutfitCaption).setTextColor(look.surface)
        refreshJilongArtwork()
        findViewById<TextView>(R.id.jilongBannerTitle).text = "✦ 霁珑 · " + look.sceneTitle
        refreshDailyCaption()
        findViewById<ImageView>(R.id.jilongScene).setImageResource(look.sceneRes)
        findViewById<View>(R.id.contentShell).setBackgroundColor(look.surface)
        findViewById<View>(R.id.jilongSceneScrim).background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            if(look==JilongLook.SCHOLAR) intArrayOf(ColorUtils.setAlphaComponent(look.surface,200),
                ColorUtils.setAlphaComponent(look.surface,164),ColorUtils.setAlphaComponent(look.surface,198))
            else intArrayOf(ColorUtils.setAlphaComponent(look.surface,140),
                ColorUtils.setAlphaComponent(look.surface,86),ColorUtils.setAlphaComponent(look.surface,140))
        )
        findViewById<View>(R.id.jilongSceneBorder).background =
            JilongFrameDrawable(look,resources.displayMetrics.density)
        val container = findViewById<View>(R.id.container)
        val inset = (9f * resources.displayMetrics.density + .5f).toInt()
        val lp = container.layoutParams as FrameLayout.LayoutParams
        lp.setMargins(inset,inset,inset,inset)
        container.layoutParams=lp
        findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar).setBackgroundColor(look.primary)
        val nav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        val colors = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),
            intArrayOf(look.primary,look.dimmedInk()))
        nav.itemIconTintList=colors
        nav.itemTextColor=colors
    }

    /** 私人入口只挂在已解锁且正在使用专属主题时可见的翡翠星坠。 */
    fun showJilongWardrobe() {
        if (!JilongOutfit.canOpen(store.jilongUnlocked, store.theme)) return
        val panel = layoutInflater.inflate(R.layout.dialog_jilong_wardrobe, null, false)
        wardrobeDialog?.dismiss()
        val preview = panel.findViewById<JilongThemeArtView>(R.id.wardrobePreview)
        val caption = panel.findViewById<TextView>(R.id.wardrobeCaption)
        val radio = panel.findViewById<RadioGroup>(R.id.wardrobeOptions)
        val scroll=panel.findViewById<ScrollView>(R.id.wardrobeScroll)
        val shortWindow = resources.configuration.screenHeightDp in 1..420
        val safeScrollDp=(resources.configuration.screenHeightDp*.29f).toInt().coerceIn(106,330)
        scroll.layoutParams=scroll.layoutParams.apply { height=if(shortWindow) -2 else (safeScrollDp*resources.displayMetrics.density).toInt() }
        // On very short windows let the whole panel scroll instead of clipping the fixed controls.
        val dialogContent = if(shortWindow) ScrollView(this).apply {
            addView(panel,FrameLayout.LayoutParams(-1,-2))
        } else panel
        var selected = store.jilongOutfit
        val galleryButton = panel.findViewById<TextView>(R.id.wardrobeGalleryButton)
        val gallery = panel.findViewById<View>(R.id.wardrobeGallery)
        val portrait = panel.findViewById<ImageView>(R.id.wardrobePortrait)
        val scenePreview=panel.findViewById<ImageView>(R.id.wardrobeScenePreview)
        val chibi = panel.findViewById<ImageView>(R.id.wardrobeChibi)
        galleryButton.setOnClickListener {
            if (gallery.visibility == View.VISIBLE) {
                gallery.visibility = View.GONE
                portrait.setImageDrawable(null)
                scenePreview.setImageDrawable(null)
                chibi.setImageDrawable(null)
                galleryButton.text = "展开星辰画册"
            } else if (JilongOutfit.canOpen(store.jilongUnlocked, store.theme)) {
                portrait.setImageResource(R.drawable.jilong_portrait)
                val look=JilongLook.of(selected)
                chibi.setImageResource(look.chibiRes)
                scenePreview.setImageResource(look.sceneRes)
                scenePreview.setOnClickListener { val chosen=JilongLook.of(selected);showJilongArt(chosen.sceneRes,chosen.sceneTitle) }
                chibi.setOnClickListener { val chosen=JilongLook.of(selected);showJilongArt(chosen.chibiRes,"Q版霁珑 · "+chosen.outfit.title) }
                portrait.setOnClickListener { showJilongArt(R.drawable.jilong_portrait,"星辰留影") }
                gallery.visibility = View.VISIBLE
                galleryButton.text = "收起星辰画册"
            }
        }
        val options = linkedMapOf(
            R.id.wardrobeScholar to JilongOutfit.SCHOLAR,
            R.id.wardrobeSwimwear to JilongOutfit.SWIMWEAR,
            R.id.wardrobePreppy to JilongOutfit.PREPPY,
            R.id.wardrobeGown to JilongOutfit.GOWN,
            R.id.wardrobeMaid to JilongOutfit.MAID,
            R.id.wardrobeQipao to JilongOutfit.QIPAO,
            R.id.wardrobeKimono to JilongOutfit.KIMONO,
            R.id.wardrobeKnight to JilongOutfit.KNIGHT,
            R.id.wardrobeWeddingWhite to JilongOutfit.WEDDING_WHITE,
            R.id.wardrobeWeddingChinese to JilongOutfit.WEDDING_CHINESE,
            R.id.wardrobeWeddingStar to JilongOutfit.WEDDING_STAR,
            R.id.wardrobeWeddingBlack to JilongOutfit.WEDDING_BLACK
        )
        // 后续扩展衣装只需增加枚举及对应资源，列表会自动包含新选项。
        JilongOutfit.selectable().filterNot { it in options.values }.forEach { outfit ->
            val button=android.widget.RadioButton(this).apply {
                id=View.generateViewId(); text=outfit.title
                minHeight=(48f*resources.displayMetrics.density).toInt()
                buttonTintList=ColorStateList.valueOf(com.google.android.material.color.MaterialColors.getColor(this@MainActivity,com.google.android.material.R.attr.colorPrimary,Color.BLACK))
            }
            radio.addView(button,RadioGroup.LayoutParams(-1,-2));options[button.id]=outfit
        }
        options.forEach { (id,outfit) -> panel.findViewById<TextView>(id).text = outfit.title }
        val previewFrame=panel.findViewById<View>(R.id.wardrobePreviewFrame)
        val originalButton=panel.findViewById<Button>(R.id.wardrobeOriginalButton)
        val alternateButton=panel.findViewById<Button>(R.id.wardrobeLightButton)
        val privateButton=panel.findViewById<Button>(R.id.wardrobePrivateButton)
        fun updatePreview(outfit: JilongOutfit) {
            val look=JilongLook.of(outfit)
            bindJilongArtwork(preview,look)
            originalButton.text=if(preview.displayedSource==JilongArtSource.ORIGINAL) "原画 ✓" else "原画"
            alternateButton.text=if(preview.displayedSource==JilongArtSource.ALTERNATE) "异画 ✓" else "异画"
            alternateButton.isEnabled=look.galleryAlternate(this)!=0
            privateButton.text=if(preview.displayedSource==JilongArtSource.LOCAL) "本地衣橱 ✓" else "本地衣橱"
            if(gallery.visibility==View.VISIBLE) {
                chibi.setImageResource(look.chibiRes)
                scenePreview.setImageResource(look.sceneRes)
            }
            caption.text = outfit.description + "\n主题场景：" + look.sceneTitle
            previewFrame.background=GradientDrawable().apply {
                setColor(look.surface)
                setStroke((1.5f*resources.displayMetrics.density).toInt().coerceAtLeast(1),look.frame)
                cornerRadius=8f*resources.displayMetrics.density
            }
        }
        val category=panel.findViewById<Spinner>(R.id.wardrobeCategory)
        val groups=JilongWardrobeGroup.values()
        val labels=groups.map { group -> group.label+" · "+JilongOutfit.selectable().count(group::includes)+" 套" }
        category.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_item,labels).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        var filter=JilongWardrobeGroup.ALL
        category.onItemSelectedListener=object: AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?,view: View?,position:Int,id:Long) {
                val group=groups[position]
                if(group==filter)return
                filter=group
                options.forEach { (id,outfit) -> panel.findViewById<View>(id).visibility=if(group.includes(outfit)) View.VISIBLE else View.GONE }
                scroll.post { scroll.smoothScrollTo(0,0) }
            }
        }
        radio.check(options.entries.first { it.value == selected }.key)
        if (!shortWindow) scroll.post { radio.findViewById<View>(radio.checkedRadioButtonId)?.let { scroll.smoothScrollTo(0,it.top) } }
        updatePreview(selected)
        wardrobeRefresh = { updatePreview(selected) }
        preview.setOnClickListener { showSelectedJilongArt(selected) }
        originalButton.setOnClickListener { choosePublicArt(selected,false) }
        alternateButton.setOnClickListener { choosePublicArt(selected,true) }
        privateButton.setOnClickListener { requestLocalAccess(selected) }
        radio.setOnCheckedChangeListener { _, id ->
            options[id]?.let { selected = it; updatePreview(it) }
        }
        val wardrobe = MaterialAlertDialogBuilder(this)
            .setTitle("✦ 霁珑的私人衣橱")
            .setView(dialogContent)
            .setNegativeButton("取消", null)
            .setPositiveButton("确认换装") { _, _ ->
                if (JilongOutfit.canOpen(store.jilongUnlocked, store.theme)) {
                    if(store.jilongOutfit != selected) {
                        lockLocalArt()
                        store.jilongOutfit = selected
                        refreshJilongAppearance()
                        Toast.makeText(this, "已换装 · " + selected.subtitle, Toast.LENGTH_SHORT).show()
                        recreate()
                    }
                }
            }.create()
        wardrobeDialog = wardrobe
        if (secureForLocal) wardrobe.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        wardrobe.show()
        if (secureForLocal) wardrobe.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        wardrobe.setOnDismissListener {
            preview.setImageDrawable(null)
            if (wardrobeDialog === wardrobe) {
                wardrobeRefresh = null
                wardrobeDialog = null
            }
        }
    }

    /** 仅已解锁的专属主题可打开原尺寸画作查看器，不生成额外图片或联网。 */
    fun showJilongArt(res: Int,title: String, startAlternate: Boolean = false) {
        if (JilongLook.active(store)==null) return
        val dialog=Dialog(this,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(26,22,33))
        }
        val close=Button(this).apply {
            text="关闭"
            contentDescription="关闭 · "+title
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(72,59,85))
            setOnClickListener { dialog.dismiss() }
        }
        val bar=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        bar.addView(close,LinearLayout.LayoutParams(0,-2,1f))
        root.addView(bar,LinearLayout.LayoutParams(-1,-2))
        val full=JilongZoomImageView(this).apply {
            id=R.id.jilongFullArtImage
            setImageResource(res)
            contentDescription=title
        }
        val chosenLook = JilongLook.values().firstOrNull { it.bannerRes == res && it.outfit in JilongOutfit.selectable() }
        if(chosenLook != null) {
            val alternateRes = chosenLook.galleryAlternate(this)
            val toggle = Button(this).apply {
                id = R.id.jilongArtVariant
                text = "异画"
                isEnabled = alternateRes != 0
            }
            bar.addView(toggle, LinearLayout.LayoutParams(-2,-2))

            val jade=ImageView(this).apply {
                id=R.id.jilongGalleryJade
                setImageResource(R.drawable.jilong_ornament)
                contentDescription="翡翠饰坠"
                scaleType=ImageView.ScaleType.FIT_CENTER
                isClickable=true;isFocusable=true
            }
            val dp=(48f*resources.displayMetrics.density).toInt()
            bar.addView(jade,LinearLayout.LayoutParams(dp,dp))
            var alternate=toggle.isEnabled && (startAlternate || store.jilongAlternate(chosenLook.outfit))
            fun renderVariant() {
                if (!alternate) full.setImageResource(res) else full.setImageResource(alternateRes)
                full.contentDescription = title + if (alternate) " · 异画" else " · 原画"
                toggle.text = if (alternate) "原画" else "异画"
                full.resetFit()
            }
            renderVariant()
            fun switchVariant() {
                if (!dialog.isShowing || JilongLook.active(store)==null || !toggle.isEnabled) return
                alternate = !alternate
                renderVariant()
                choosePublicArt(chosenLook.outfit,alternate)
            }
            toggle.setOnClickListener { switchVariant() }
            val hold=JilongGalleryHold(jade) { switchVariant() }
            dialog.setOnDismissListener { hold.cancel() }
        }
        root.addView(full,LinearLayout.LayoutParams(-1,0,1f))
        dialog.setContentView(root)
        dialog.show()
        dialog.window?.setLayout(-1,-1)
    }

    /** 日视图/总览点击课程卡，显示原排课信息；专属主题才附带当前衣装的 Q 版。 */
    fun showCourseDetail(entry: CourseEntry,date: LocalDate? = null) {
        val panel=layoutInflater.inflate(R.layout.dialog_course_detail,null,false)
        val art=panel.findViewById<ImageView>(R.id.courseDetailJilong)
        JilongLook.active(store)?.let { look ->
            art.setImageResource(look.chibiRes)
            art.visibility=View.VISIBLE
            art.contentDescription="Q版霁珑 · "+look.outfit.title
            art.setOnClickListener { showJilongArt(look.chibiRes,look.outfit.title) }
        }
        val (slot,range)=TimeText.slotLabelAndRange(entry.startSlot,entry.slotSpan,currentSchedule()?.timePairs ?: com.coursetable.app.model.DEFAULT_TIME_PAIRS)
        panel.findViewById<TextView>(R.id.courseDetailInfo).text=buildString {
            if(date!=null) append("日期：").append(date).append('\n')
            append("星期：").append(WEEKDAY_SHORT.getOrElse(entry.day) { "" }).append('\n')
            append("节次：").append(slot)
            if(range.isNotEmpty()) append("  ").append(range)
            if(entry.teacher.isNotBlank()) append("\n教师：").append(entry.teacher.trim())
            if(entry.room.isNotBlank()) append("\n教室：").append(entry.room.trim())
            if(entry.weeksText.isNotBlank()) append("\n周次：").append(entry.weeksText)
        }
        MaterialAlertDialogBuilder(this).setTitle(courseDisplayName(entry))
            .setView(panel).setPositiveButton("关闭",null).show()
    }

    private val dayChanged = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) = refreshAll()
    }
    private var watchingDay = false

    override fun onStart() {
        super.onStart()
        if (JilongLook.active(store) != null) {
            val changes = android.content.IntentFilter(android.content.Intent.ACTION_DATE_CHANGED).apply {
                addAction(android.content.Intent.ACTION_TIME_CHANGED)
                addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(this, dayChanged, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
            watchingDay = true
        }
    }

    override fun onStop() {
        if (watchingDay) {
            unregisterReceiver(dayChanged)
            watchingDay = false
        }
        super.onStop()
    }

    override fun onPause() {
        if (::store.isInitialized) lockLocalArt(false)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (secureForLocal && localAccess == null) schedulePublicWindow()
        refreshDailyCaption()
    }

    internal fun refreshDailyCaption(now: java.time.LocalDateTime = java.time.LocalDateTime.now()) {
        val active = JilongLook.active(store) ?: return
        val earlyMonday = now.dayOfWeek == java.time.DayOfWeek.MONDAY &&
            DailyPlan(currentSchedule()).at(now).mondayEarly
        val greeting = if (earlyMonday) "周一受难日" else JilongGreeting.forHour(now.hour)
        findViewById<TextView>(R.id.jilongOutfitCaption).text = greeting + " · " + active.outfit.subtitle
        val art = if (earlyMonday) R.drawable.jilong_chibi_sleep else active.chibiRes
        val title = "Q版霁珑 · " + if (earlyMonday) greeting else active.outfit.title
        findViewById<ImageView>(R.id.jilongHeaderChibi).apply {
            setImageResource(art)
            contentDescription = title
            setOnClickListener { showJilongArt(art, title) }
            setOnLongClickListener { DailySheet.open(this@MainActivity, agenda = true); true }
        }
    }

    // ---------- menu ----------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        menu.findItem(R.id.action_daily)?.actionView?.setOnClickListener { DailySheet.open(this) }
        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        toolbar.overflowIcon?.mutate()?.setTint(com.google.android.material.color.MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorOnPrimary, android.graphics.Color.WHITE))
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                goBackToMain()
                true
            }
            R.id.action_overview -> { openOverview(); true }
            R.id.action_daily -> { DailySheet.open(this); true }
            R.id.action_import -> { openImport(); true }
            R.id.action_schedules -> {
                val saved = store.savedSchedules()
                if (saved.isEmpty()) openImport()
                else MaterialAlertDialogBuilder(this)
                    .setTitle("已导入的课表")
                    .setItems(saved.map { "${it.schedule.termLabel} · ${it.schedule.week1Monday}" }.toTypedArray()) { _, i ->
                        val item = saved[i]
                        onScheduleImported(item.schedule, item.source ?: "已保存课表")
                    }
                    .setNeutralButton("导入新课表") { _, _ -> openImport() }
                    .setNegativeButton("取消", null).show()
                true
            }
            R.id.action_settings -> { openSettings(); true }
            R.id.action_theme -> {
                val choices = com.coursetable.app.engine.ThemeChoice.available(store.jilongUnlocked)
                MaterialAlertDialogBuilder(this)
                    .setTitle("外观主题")
                    .setSingleChoiceItems(choices.map { it.label }.toTypedArray(), choices.indexOf(store.theme)) { d, index ->
                        d.dismiss()
                        val chosen = choices[index]
                        if (store.theme != chosen) { store.theme = chosen; recreate() }
                    }.setNegativeButton("取消", null).show()
                true
            }
            R.id.action_about -> {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.pref_about)
                    .setMessage("课程按节次排列；单小节只显示整组时间。\n" + com.coursetable.app.engine.TimeText.displayPairs(currentSchedule()?.timePairs ?: com.coursetable.app.model.DEFAULT_TIME_PAIRS))
                    .setPositiveButton("好", null)
                    .show()
                true
            }
            R.id.action_diag -> {
                showDiag()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}

