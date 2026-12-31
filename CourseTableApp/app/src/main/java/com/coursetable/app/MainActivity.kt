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
import com.coursetable.app.ui.LocalWardrobeDialog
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
import com.coursetable.app.ui.JilongPoses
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
    private var localManager: LocalWardrobeDialog? = null
    private var privateDialog: androidx.appcompat.app.AlertDialog? = null
    private var localViewer: Dialog? = null
    private var wardrobeRefresh: (() -> Unit)? = null
    private var appearanceDay = LocalDate.now()
    private var themedOutfit: JilongOutfit? = null

    private val credentialPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val outfit = pendingCredential
        pendingCredential = null
        if (result.resultCode == Activity.RESULT_OK && outfit != null &&
            ::store.isInitialized && JilongLook.active(store) != null && outfit in JilongOutfit.selectable()) {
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
            if (imported) offerReturn(outfit, "已保存在本机")
            else Toast.makeText(this, "导入失败，旧图片已保留", Toast.LENGTH_SHORT).show()
        }
    }

    private var pendingBatchOutfit: JilongOutfit? = null
    private var pendingBatchMode: BatchMode? = null
    private val batchPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val mode = pendingBatchMode
        val selected = pendingBatchOutfit
        pendingBatchOutfit = null
        pendingBatchMode = null
        if (mode != null && uri != null && ::store.isInitialized && JilongLook.active(store) != null) {
            val app = applicationContext
            Toast.makeText(app, "正在检查衣装包…", Toast.LENGTH_SHORT).show()
            kotlin.concurrent.thread(name = "wardrobe-import") {
                val count = JilongAlternateFiles.importBatch(app, uri, mode)
                val message = when (count) {
                    -1 -> "未导入。请选择编号 00–30 的 31 张衣装图，勿选 Q 版包"
                    -2 -> "未全部写入，请检查存储空间后重新导入"
                    else -> if (mode == BatchMode.REPLACE) "已更新 $count 张"
                        else "已导入 $count 张，保留已有 ${31-count} 张"
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (isFinishing || isDestroyed ||
                        !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return@post
                    if (count >= 0 && selected != null) offerReturn(selected, message)
                    else Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        pendingAlternate = savedInstanceState?.getString("pendingAlternate")?.let { JilongOutfit.restore(it) }

        store = Store(this)
        appearanceDay = LocalDate.now()
        themedOutfit = JilongLook.active(store)?.outfit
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
            findViewById<JilongThemeArtView>(R.id.jilongHeaderImage).apply {
                setOnClickListener {
                    JilongLook.active(store)?.let { showSelectedJilongArt(it.outfit) }
                }
                setOnLongClickListener {
                    val outfit = JilongLook.active(store)?.outfit ?: return@setOnLongClickListener false
                    if (localAccess != null) lockLocalArt()
                    else choosePublicArt(outfit, !store.jilongAlternate(outfit))
                    true
                }
            }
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
        val bitmap = localArt.takeIf { localAccess == look.outfit && store.sessionOutfit == look.outfit && JilongLook.active(store) == look }
        view.bind(look, if (bitmap != null) JilongArtSource.LOCAL else publicArtSource(look.outfit), bitmap, store.jilongPanorama(look.outfit))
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
        if (localAccess != null) lockLocalArt() else refreshJilongArtwork()
    }

    @Suppress("DEPRECATION")
    private fun requestLocalAccess(outfit: JilongOutfit) {
        if (outfit !in JilongOutfit.selectable() || JilongLook.active(store) == null ||
            pendingCredential != null || isFinishing || isDestroyed) return
        if (localAccess != null) { showLocalManager(outfit); return }
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguard.isDeviceSecure) {
            MaterialAlertDialogBuilder(this).setTitle("需要设备锁屏")
                .setMessage("请先在系统设置启用屏幕锁定（PIN、图案或密码）。本地图片不会在未验证时显示。")
                .setPositiveButton("知道了", null).show()
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent("验证身份", "使用设备锁屏凭据继续")
        if (intent == null) {
            Toast.makeText(this, "设备验证暂不可用，已保持锁定", Toast.LENGTH_LONG).show()
            return
        }
        pendingCredential = outfit
        wardrobeDialog?.dismiss()
        try { credentialPicker.launch(intent) } catch (_: Exception) {
            pendingCredential = null
            Toast.makeText(this, "设备验证暂不可用，已保持锁定", Toast.LENGTH_LONG).show()
        }
    }

    /** Called only after the device credential succeeds. Separated for deterministic UI tests. */
    private fun beginLocalAccess(outfit: JilongOutfit) {
        if (JilongLook.active(store) == null || outfit !in JilongOutfit.selectable()) return
        lockGeneration++
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        secureForLocal = true
        localAccess = outfit
    }

    private fun chooseBatchMode(outfit: JilongOutfit) {
        fun pick(mode: BatchMode) {
            if (!canUseLocal() || outfit !in JilongOutfit.selectable()) return
            lockLocalArt()
            pendingBatchOutfit = outfit
            pendingBatchMode = mode
            try {
                batchPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            } catch (_: Exception) {
                pendingBatchOutfit = null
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

    private fun offerReturn(outfit: JilongOutfit, message: String) {
        // A file picker always ends the session. Returning to the app never displays an image.
        if (JilongLook.active(store) == null) return
        com.google.android.material.snackbar.Snackbar.make(findViewById(android.R.id.content),
            message, com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
            .setAction("继续") { requestLocalAccess(outfit) }.show()
    }

    private fun showPrivateDialog(dialog: androidx.appcompat.app.AlertDialog) {
        if (!canUseLocal()) return
        privateDialog?.dismiss()
        privateDialog = dialog
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener { if (privateDialog === dialog) privateDialog = null }
    }

    private fun canUseLocal(): Boolean = localAccess != null && secureForLocal &&
        !isFinishing && !isDestroyed && JilongLook.active(store) != null

    private fun showLocalManager(outfit: JilongOutfit) {
        if (!canUseLocal() || outfit !in JilongOutfit.selectable()) return
        wardrobeDialog?.dismiss()
        privateDialog?.dismiss()
        val newSession = localManager == null && store.sessionOutfit == null
        localManager?.close()
        val manager = LocalWardrobeDialog(this, store,
            allowed = ::canUseLocal,
            showAction = ::showPrivateDialog,
            onUse = { selected, bitmap ->
                if (canUseLocal()) {
                    localAccess = selected
                    localArt = bitmap
                    store.sessionOutfit = selected
                    localManager = null
                    refreshSessionLook()
                }
            },
            onZoom = ::showLocalImage,
            onImport = { selected ->
                pendingAlternate = selected
                lockLocalArt()
                try { alternatePicker.launch("image/*") } catch (_: Exception) {
                    pendingAlternate = null
                    Toast.makeText(this, "无法打开系统图片选择器", Toast.LENGTH_SHORT).show()
                }
            },
            onBatch = ::chooseBatchMode,
            onDelete = { selected ->
                showPrivateDialog(MaterialAlertDialogBuilder(this)
                    .setTitle("删除「" + selected.subtitle + "」的本地图片？")
                    .setMessage("原画、异画和课表数据不受影响。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除") { _, _ ->
                        if (canUseLocal()) {
                            val deleted = JilongAlternateFiles.delete(this, selected)
                            if (deleted) {
                                if (store.sessionOutfit == selected) {
                                    store.sessionOutfit = null
                                    localArt = null
                                    refreshSessionLook()
                                }
                                showLocalManager(selected)
                            } else Toast.makeText(this, "删除未完成", Toast.LENGTH_SHORT).show()
                        }
                    }.create())
            },
            onLock = { lockLocalArt() })
        localManager = manager
        manager.show(outfit, newSession)
    }

    private fun refreshSessionLook() {
        if (JilongLook.active(store) == null) { refreshJilongArtwork(); return }
        refreshJilongAppearance()
        (supportFragmentManager.findFragmentByTag(SettingsFragment.TAG) as? SettingsFragment)?.refreshOutfit()
        val active = JilongLook.active(store) ?: return
        findViewById<ImageView>(R.id.overviewJilong)?.let { JilongPoses.bind(it, active.chibiRes) }
        refreshAll()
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
        val wasApplied = store.sessionOutfit != null
        localAccess = null
        localArt = null
        store.sessionOutfit = null
        lockGeneration++
        localManager?.close()
        localManager = null
        // Replace all images before dropping any secure window.
        if (wasApplied) refreshSessionLook() else refreshJilongArtwork()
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
        val bitmap = localArt.takeIf { canUseLocal() && localAccess == outfit && store.sessionOutfit == outfit }
        if (bitmap == null) {
            showJilongArt(wardrobeImage(outfit),outfit.title, startAlternate = store.jilongAlternate(outfit))
            return
        }
        showLocalImage(bitmap)
    }

    private fun showLocalImage(bitmap: Bitmap) {
        if (!canUseLocal()) return
        localViewer?.dismiss()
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

    /** Public outfit chooser. Local controls are created only inside an authenticated dialog. */
    fun showJilongWardrobe() {
        if (!JilongOutfit.canOpen(store.jilongUnlocked, store.theme)) return
        if (canUseLocal()) {
            localAccess?.let { showLocalManager(it) }
            return
        }
        val panel = layoutInflater.inflate(R.layout.dialog_jilong_wardrobe, null, false)
        val title = layoutInflater.inflate(R.layout.wardrobe_title, null, false)
        wardrobeDialog?.dismiss()
        val preview = panel.findViewById<JilongThemeArtView>(R.id.wardrobePreview)
        val caption = panel.findViewById<TextView>(R.id.wardrobeCaption)
        val radio = panel.findViewById<RadioGroup>(R.id.wardrobeOptions)
        val scroll=panel.findViewById<ScrollView>(R.id.wardrobeScroll)
        val shortWindow = resources.configuration.screenHeightDp in 1..480
        val safeScrollDp=(resources.configuration.screenHeightDp*.29f).toInt().coerceIn(106,330)
        scroll.layoutParams=scroll.layoutParams.apply { height=if(shortWindow) -2 else (safeScrollDp*resources.displayMetrics.density).toInt() }
        // On very short windows let the whole panel scroll instead of clipping the fixed controls.
        val dialogContent = if(shortWindow) ScrollView(this).apply {
            addView(panel,FrameLayout.LayoutParams(-1,-2))
        } else panel
        var selected = store.jilongOutfit
        val daily = title.findViewById<android.widget.CheckBox>(R.id.wardrobeDaily)
        daily.isChecked = store.dailyOutfit
        daily.setOnCheckedChangeListener { _, checked ->
            val message = if (checked) "确认后每天随机选一张原画或异画" else "确认后固定所选衣装和画面"
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
        val galleryButton = panel.findViewById<TextView>(R.id.wardrobeGalleryButton)
        val gallery = panel.findViewById<View>(R.id.wardrobeGallery)
        val portrait = panel.findViewById<ImageView>(R.id.wardrobePortrait)
        val scenePreview=panel.findViewById<ImageView>(R.id.wardrobeScenePreview)
        val chibi = panel.findViewById<ImageView>(R.id.wardrobeChibi)
        fun bindGalleryChibi(look: JilongLook) {
            val shown = JilongPoses.bind(chibi, look.chibiRes, newAppearance = false)
            val description = "Q版霁珑 · " + look.outfit.title
            chibi.contentDescription = description
            chibi.setOnClickListener { showJilongArt(shown, description) }
        }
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
                bindGalleryChibi(look)
                scenePreview.setImageResource(look.sceneRes)
                scenePreview.setOnClickListener { val chosen=JilongLook.of(selected);showJilongArt(chosen.sceneRes,chosen.sceneTitle) }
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
        val framing = panel.findViewById<Button>(R.id.wardrobeFraming)
        fun updatePreview(outfit: JilongOutfit) {
            val look=JilongLook.of(outfit)
            bindJilongArtwork(preview,look)
            originalButton.text=if(preview.displayedSource==JilongArtSource.ORIGINAL) "原画 ✓" else "原画"
            alternateButton.text=if(preview.displayedSource==JilongArtSource.ALTERNATE) "异画 ✓" else "异画"
            alternateButton.isEnabled=look.galleryAlternate(this)!=0
            val isAlternate = preview.displayedSource == JilongArtSource.ALTERNATE
            framing.visibility = if (isAlternate && preview.displayedResource == look.themeAlternateBanner(this))
                View.VISIBLE else View.GONE
            framing.text = if (preview.focusedAlternate) "切全景" else "切近景"
            for (button in listOf(originalButton, alternateButton)) {
                val chosen = if (isAlternate) button === alternateButton else button === originalButton
                button.isSelected = chosen
                button.backgroundTintList = ColorStateList.valueOf(if (chosen) look.primary else Color.TRANSPARENT)
                button.setTextColor(if (chosen) look.surface else look.dimmedInk())
            }
            if(gallery.visibility==View.VISIBLE) {
                bindGalleryChibi(look)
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
        framing.setOnClickListener {
            store.setJilongPanorama(selected, !store.jilongPanorama(selected))
            refreshJilongArtwork()
        }
        title.findViewById<View>(R.id.wardrobeStar).setOnLongClickListener {
            if (wardrobeDialog?.isShowing != true) return@setOnLongClickListener false
            requestLocalAccess(selected)
            true
        }
        radio.setOnCheckedChangeListener { _, id ->
            options[id]?.let { selected = it; updatePreview(it) }
        }
        val wardrobe = MaterialAlertDialogBuilder(this)
            .setCustomTitle(title)
            .setView(dialogContent)
            .setNegativeButton("取消", null)
            .setPositiveButton("确认换装") { _, _ ->
                if (JilongOutfit.canOpen(store.jilongUnlocked, store.theme)) {
                    val before = store.publicLook()
                    val changedMode = store.dailyOutfit != daily.isChecked
                    store.dailyOutfit = daily.isChecked
                    if (selected != before.outfit) store.jilongOutfit = selected
                    val after = store.publicLook()
                    if (changedMode || after != before) {
                        refreshJilongAppearance()
                        val prefix = if (!daily.isChecked) "已固定" else if (selected != before.outfit)
                            "今天穿这套，明天继续随机" else "每日随机"
                        Toast.makeText(this, prefix + " · " + after.outfit.subtitle, Toast.LENGTH_SHORT).show()
                        if (before.outfit != after.outfit) recreate()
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
            val shown = JilongPoses.bind(art, look.chibiRes)
            art.visibility=View.VISIBLE
            art.contentDescription="Q版霁珑 · "+look.outfit.title
            art.setOnClickListener { showJilongArt(shown,look.outfit.title) }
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

    // Use the phone's calendar day on both a foreground midnight and a return from background.
    private fun rollWardrobeDay(): Boolean {
        val today = LocalDate.now()
        if (today == appearanceDay || JilongLook.active(store) == null) return false
        appearanceDay = today
        // Never swap a private picture onto the screen automatically.
        lockLocalArt()
        wardrobeDialog?.dismiss()
        if (themedOutfit != store.jilongOutfit) {
            recreate()
            return true
        }
        refreshJilongArtwork()
        return false
    }

    private val midnightRefresh = Runnable {
        if (JilongLook.active(store) != null && !rollWardrobeDay()) {
            refreshAll()
            scheduleNextDay()
        }
    }

    private fun scheduleNextDay() {
        val now = java.time.ZonedDateTime.now()
        val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val delay = java.time.Duration.between(now, next).toMillis() + 100L
        findViewById<View>(R.id.jilongBanner).postDelayed(midnightRefresh, delay)
    }

    override fun onPause() {
        findViewById<View>(R.id.jilongBanner)?.removeCallbacks(midnightRefresh)
        if (::store.isInitialized) lockLocalArt(false)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (secureForLocal && localAccess == null) schedulePublicWindow()
        if (rollWardrobeDay()) return
        refreshDailyCaption(newAppearance = true)
        if (JilongLook.active(store) != null) scheduleNextDay()
    }

    internal fun refreshDailyCaption(now: java.time.LocalDateTime = java.time.LocalDateTime.now(),
                                     newAppearance: Boolean = false) {
        val active = JilongLook.active(store) ?: return
        val earlyMonday = now.dayOfWeek == java.time.DayOfWeek.MONDAY &&
            DailyPlan(currentSchedule()).at(now).mondayEarly
        val greeting = if (earlyMonday) "周一受难日" else JilongGreeting.forHour(now.hour)
        findViewById<TextView>(R.id.jilongOutfitCaption).text = greeting + " · " + active.outfit.subtitle
        val base = if (earlyMonday) active.freeDayChibiRes else active.chibiRes
        val title = "Q版霁珑 · " + if (earlyMonday) greeting else active.outfit.title
        findViewById<ImageView>(R.id.jilongHeaderChibi).apply {
            val art = JilongPoses.bind(this, base, newAppearance)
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
