package com.coursetable.app.ui

import android.net.Uri
import android.app.DatePickerDialog
import com.coursetable.app.engine.TermDates
import java.time.LocalDate
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.model.Schedule
import com.coursetable.app.parser.ImportEngine
import com.google.android.material.button.MaterialButton
import java.io.ByteArrayOutputStream

/** 导入：选择 .xls/.xlsx/.json → 后台解析 → 预览确认 → 替换当前课表。 */
class ImportFragment : Fragment() {

    companion object {
        const val TAG = "import"
        private const val MAX_BYTES = 48L * 1024 * 1024
    }

    private var root: View? = null
    private var pending: Schedule? = null
    private var pendingName: String? = null
    private var pendingNote = ""
    private var dateConfirmed = false

    private fun selectStart(onSelected: (() -> Unit)? = null) {
        val s = pending ?: return
        if (!isAdded) return
        val d = s.week1Monday
        fun accept(monday: LocalDate) {
            pending = s.copy(week1Monday = monday)
            dateConfirmed = true
            root?.findViewById<TextView>(R.id.startLabel)?.text = "第一周周一：$monday（已确认）"
            onSelected?.invoke()
        }
        DatePickerDialog(requireContext(), { _, y, m, day ->
            accept(TermDates.mondayOf(LocalDate.of(y, m + 1, day)))
        }, d.year, d.monthValue - 1, d.dayOfMonth).apply {
            setTitle("核对学期第 1 周周一")
            setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "按今天教学周换算") { _, _ ->
                val input = android.widget.EditText(requireContext()).apply {
                    hint = "今天是第几教学周"
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                    isSingleLine = true
                }
                val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("知道今天是第几周？")
                    .setMessage("以手机今天的日期（" + LocalDate.now() + "）反推第一周周一，仅当今天确实属于这个学期时使用。")
                    .setView(input).setNegativeButton("取消", null)
                    .setPositiveButton("换算并确认", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                        val week = input.text.toString().toIntOrNull()
                        if (week == null || week !in 1..s.weekCount.coerceIn(1,60)) {
                            input.error = "请输入有效教学周（1-" + s.weekCount + "）"
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        accept(TermDates.startFromKnownWeek(LocalDate.now(), week))
                    }
                }
                dialog.show()
            }
        }.show()
    }

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleUri(uri)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val v = inflater.inflate(R.layout.fragment_import, container, false)
        root = v
        v.findViewById<MaterialButton>(R.id.btnPick).setOnClickListener {
            picker.launch(
                arrayOf(
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/x-ole-storage",
                    "application/octet-stream"
                )
            )
        }
        v.findViewById<View>(R.id.btnImportCancel).setOnClickListener {
            (activity as? MainActivity)?.goBackToMain()
        }
        v.findViewById<View>(R.id.btnImportOk).setOnClickListener {
            val s = pending
            val nm = pendingName
            if (s != null && nm != null) {
                if (!dateConfirmed) selectStart {
                    pending?.let { (activity as? MainActivity)?.onScheduleImported(it, nm) }
                } else (activity as? MainActivity)?.onScheduleImported(s, nm)
            }
        }
        v.findViewById<View>(R.id.startLabel).setOnClickListener { selectStart() }
        return v
    }

    override fun onDestroyView() { super.onDestroyView(); root = null }

    private fun handleUri(uri: Uri) {
        val v = root ?: return
        val act = activity as? MainActivity ?: return
        val ctx = requireContext()
        val displayName = queryName(ctx, uri) ?: "课表文件"
        val progress = v.findViewById<ProgressBar>(R.id.progress)
        val loadingArt = v.findViewById<ImageView>(R.id.importJilongLoading)
        val status = v.findViewById<TextView>(R.id.importStatus)
        val preview = v.findViewById<TextView>(R.id.previewBox)
        val confirmRow = v.findViewById<View>(R.id.confirmRow)
        progress.visibility = View.VISIBLE
        JilongLook.active(requireContext())?.let { look ->
            loadingArt.setImageResource(look.chibiRes)
            loadingArt.visibility=View.VISIBLE
        }
        status.text = getString(R.string.import_analyzing)
        preview.visibility = View.GONE
        confirmRow.visibility = View.GONE
        pending = null
        dateConfirmed = false
        v.findViewById<View>(R.id.startLabel).visibility = View.GONE
        v.findViewById<View>(R.id.btnPick).isEnabled = false

        Thread {
            val result = runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        total += r
                        if (total > MAX_BYTES) throw ImportEngine.ImportException("文件过大（>48MB）")
                    }
                    out.toByteArray()
                } ?: throw ImportEngine.ImportException("无法读取所选文件")
                ImportEngine.parse(bytes, displayName, Store(ctx).termStart)
            }
            act.runOnUiThread {
                if (root !== v || !isAdded) return@runOnUiThread
                progress.visibility = View.GONE
                loadingArt.visibility=View.GONE
                loadingArt.setImageDrawable(null)
                v.findViewById<View>(R.id.btnPick).isEnabled = true
                result.onSuccess { outcome ->
                    val old = act.store.savedSchedules().firstOrNull { TermDates.termOf(it.schedule.termLabel) != null && TermDates.termOf(it.schedule.termLabel) == TermDates.termOf(outcome.schedule.termLabel) }?.schedule ?: act.currentSchedule()
                    val suggestion = TermDates.suggest(
                        outcome.schedule.termLabel, old?.termLabel, old?.week1Monday ?: act.store.termStart,
                        sourceText = outcome.schedule.titleLines.joinToString("\n") + "\n" + outcome.schedule.comment
                    )
                    val sameTerm = old != null && TermDates.termOf(old.termLabel) != null &&
                        TermDates.termOf(old.termLabel) == TermDates.termOf(outcome.schedule.termLabel)
                    val hasTimes = com.coursetable.app.engine.TimeText.parsePairs(outcome.schedule.comment).isNotEmpty()
                    val s = outcome.schedule.copy(
                        week1Monday = suggestion.monday,
                        timePairs = if (sameTerm && !hasTimes) old!!.timePairs else outcome.schedule.timePairs
                    )
                    pending = s
                    pendingName = displayName
                    pendingNote = suggestion.note
                    dateConfirmed = !suggestion.needsConfirmation
                    val startLabel = v.findViewById<TextView>(R.id.startLabel)
                    startLabel.text = "第一周周一：${suggestion.monday}（点击核对）\n${suggestion.note}"
                    startLabel.visibility = View.VISIBLE
                    status.text = if (dateConfirmed) "解析成功，可直接导入" else "解析成功，请核对日期"
                    val unparsed = s.entries.count {
                        it.unparsedWeekTokens || (it.hasWeekAnnotation && it.weekSet.isEmpty())
                    }
                    val sb = StringBuilder()
                    sb.append("文件：").append(displayName).append('\n')
                    sb.append("工作表：").append(outcome.usedSheet.ifEmpty { "-" }).append('\n')
                    s.titleLines.forEach { sb.append(it).append('\n') }
                    sb.append("解析：").append(s.entries.size).append(" 条排课（已合并竖向重复），")
                        .append(s.groupByCourse().size).append(" 门课程，")
                        .append(s.weekCount).append(" 周\n")
                    if (s.hasWeekendEntries()) sb.append("包含周末课程\n")
                    if (unparsed > 0) sb.append("⚠ ").append(unparsed).append(" 条周次含无法解析片段（请检查原文及实际周次）\n")
                    sb.append(if (hasTimes) "时间：已识别文件备注，未提供的节次沿用默认时段。\n" else "时间：文件未注明时刻，当前使用学校默认/已保存时段；可在设置中调整。\n")
                    sb.append(com.coursetable.app.engine.TimeText.displayPairs(s.timePairs)).append('\n')
                    if (s.entries.any { it.startSlot % 2 == 0 || it.endSlot() % 2 == 1 })
                        sb.append("单小节课程只显示所属整组时段，需核对具体上下课时刻。\n")
                    if (s.entries.any { com.coursetable.app.engine.TimeText.timeRange(it.startSlot, it.endSlot(), s.timePairs).isEmpty() })
                        sb.append("部分节次没有时刻，需在设置中补充后才可按时提醒。\n")
                    if (outcome.notes.isNotEmpty()) outcome.notes.forEach { sb.append("· ").append(it).append('\n') }
                    sb.append('\n').append(getString(R.string.import_overwrite_hint, s.entries.size))
                    preview.text = sb.toString()
                    preview.visibility = View.VISIBLE
                    confirmRow.visibility = View.VISIBLE
                }
                result.onFailure { t ->
                    val msg = if (t is ImportEngine.ImportException) t.message else "${t.message ?: t.javaClass.simpleName}"
                    status.text = getString(R.string.import_failed, msg)
                    preview.visibility = View.GONE
                    confirmRow.visibility = View.GONE
                }
            }
        }.start()
    }

    private fun queryName(ctx: android.content.Context, uri: Uri): String? {
        var name: String? = null
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (i >= 0) name = c.getString(i)
                }
            }
        }
        return name
    }
}
