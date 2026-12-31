package com.coursetable.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.JilongOutfit
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Only constructed after the system credential succeeds. No thumbnail cache or saved state. */
internal class LocalWardrobeDialog(
    private val context: Context,
    private val store: Store,
    private val allowed: () -> Boolean,
    private val showAction: (AlertDialog) -> Unit,
    private val onUse: (JilongOutfit, Bitmap) -> Unit,
    private val onZoom: (Bitmap) -> Unit,
    private val onImport: (JilongOutfit) -> Unit,
    private val onBatch: (JilongOutfit) -> Unit,
    private val onDelete: (JilongOutfit) -> Unit,
    private val onLock: () -> Unit
) {
    private val options = JilongOutfit.selectable()
    private val available = options.filter { JilongAlternateFiles.hasImage(context, it) }
    private val panel = LayoutInflater.from(context).inflate(R.layout.dialog_local_wardrobe, null, false)
    private val preview = panel.findViewById<JilongThemeArtView>(R.id.localPreview)
    private val status = panel.findViewById<TextView>(R.id.localStatus)
    private val previous = panel.findViewById<View>(R.id.localPrevious)
    private val next = panel.findViewById<View>(R.id.localNext)
    private val select = panel.findViewById<TextView>(R.id.localChoose)
    private val add = panel.findViewById<Button>(R.id.localImport)
    private val remove = panel.findViewById<View>(R.id.localDelete)
    private val decoder = Executors.newSingleThreadExecutor()
    private var task: Future<*>? = null
    private var request = 0
    private var loaded: Bitmap? = null
    private lateinit var selected: JilongOutfit
    private val dialog = MaterialAlertDialogBuilder(context)
        .setTitle("私密衣橱")
        .setView(panel)
        .setPositiveButton("使用这张", null)
        .setNegativeButton("退出并锁定") { _, _ -> onLock() }
        .create()

    private fun ready() = dialog.isShowing && allowed()

    fun show(initial: JilongOutfit, newSession: Boolean) {
        if (!allowed()) return
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnCancelListener { onLock() }
        dialog.setOnDismissListener { clear() }
        dialog.show()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val count = panel.findViewById<TextView>(R.id.localCount)
        count.text = "已导入 ${available.size} / ${options.size} 套 · 点名称选衣装"
        previous.setOnClickListener { step(-1) }
        next.setOnClickListener { step(1) }
        select.setOnClickListener {
            if (!ready()) return@setOnClickListener
            val names = options.mapIndexed { i, outfit ->
                val mark = if (outfit in available) "  ✓" else ""
                i.toString().padStart(2, '0') + "   " + outfit.subtitle + mark
            }
            showAction(MaterialAlertDialogBuilder(context).setTitle("选择衣装")
                .setSingleChoiceItems(names.toTypedArray(), options.indexOf(selected)) { d, index ->
                    d.dismiss()
                    if (ready()) selectSlot(options[index])
                }.setNegativeButton("取消", null).create())
        }
        preview.setOnClickListener { if (ready()) loaded?.let(onZoom) }
        add.setOnClickListener { if (ready()) onImport(selected) }
        panel.findViewById<View>(R.id.localBatch).setOnClickListener { if (ready()) onBatch(selected) }
        remove.setOnClickListener { if (ready()) onDelete(selected) }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (!ready()) return@setOnClickListener
            val image = loaded ?: return@setOnClickListener
            onUse(selected, image)
            close()
        }
        val daily = panel.findViewById<CheckBox>(R.id.localDaily)
        daily.isChecked = store.localDailyOutfit
        daily.setOnCheckedChangeListener { _, enabled ->
            if (!ready()) return@setOnCheckedChangeListener
            store.localDailyOutfit = enabled
            if (enabled) selectDaily(initial)
        }
        if (newSession && daily.isChecked) selectDaily(initial) else selectSlot(initial)
    }

    private fun selectDaily(fallback: JilongOutfit) {
        if (!ready()) return
        val order = store.localDailyOrder(available)
        selectSlot(order.firstOrNull() ?: fallback, order.drop(1))
    }

    private fun step(direction: Int) {
        if (!ready() || available.isEmpty()) return
        val index = options.indexOf(selected)
        for (offset in 1..options.size) {
            val candidate = options[Math.floorMod(index + direction * offset, options.size)]
            if (candidate in available) {
                selectSlot(candidate)
                return
            }
        }
    }

    private fun selectSlot(outfit: JilongOutfit, remaining: List<JilongOutfit> = emptyList()) {
        val serial = ++request
        task?.cancel(true)
        selected = outfit
        loaded = null
        preview.setImageDrawable(null)
        preview.isVisible = false
        val has = outfit in available
        select.text = outfit.subtitle + "  ▾"
        previous.isEnabled = available.any { it != outfit }
        next.isEnabled = previous.isEnabled
        add.text = if (has) "替换单张" else "导入单张"
        remove.isVisible = has
        val apply = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        apply.isEnabled = false
        status.isVisible = true
        status.text = if (has) "正在加载…" else "这套还没有图片\n可单张导入，也可一次导入整包"
        if (!has) return
        task = decoder.submit {
            val image = JilongAlternateFiles.read(context.applicationContext, outfit)
            // Rapid paging, locking or leaving the app invalidates every outstanding decode.
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (serial != request || !ready()) {
                    image?.recycle()
                    return@post
                }
                if (image == null) {
                    if (remaining.isNotEmpty() && store.localDailyOutfit) {
                        selectSlot(remaining.first(), remaining.drop(1))
                        return@post
                    }
                    status.text = "图片无法读取，请重新导入"
                    return@post
                }
                loaded = image
                preview.bind(JilongLook.of(outfit), JilongArtSource.LOCAL, image)
                status.isVisible = false
                preview.isVisible = true
                apply.isEnabled = true
            }
        }
    }

    private fun clear() {
        request++
        task?.cancel(true)
        decoder.shutdownNow()
        loaded = null
        preview.setImageDrawable(null)
    }

    fun close() {
        clear()
        dialog.dismiss()
    }
}
