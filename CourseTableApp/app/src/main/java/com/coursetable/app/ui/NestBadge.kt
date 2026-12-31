package com.coursetable.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.coursetable.app.R
import com.coursetable.app.engine.JilongNest
import kotlin.math.roundToInt

/** One non-course illustration, clipped to its own free cells. Reuse the bundled wardrobe art. */
internal class NestBadge(context: Context, val nest: JilongNest, private val look: JilongLook) {
    private val d = context.resources.displayMetrics.density
    private val art = ContextCompat.getDrawable(context,
        JilongPoses.pick(if (nest.kind == JilongNest.Kind.NAP) look.freeDayChibiRes else look.chibiRes)
    )?.mutate()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paper = Path()
    private val shelfColors = intArrayOf(look.frame, look.primary, 0xff37796b.toInt(), 0xffad5c57.toInt())

    fun draw(canvas: Canvas, area: RectF) {
        val w = area.width()
        val h = area.height()
        if (w <= 6*d || h <= 6*d) return
        val saved = canvas.save()
        canvas.clipRect(area)
        canvas.translate(area.centerX(), area.top)
        val single = nest.height == 1
        val side = minOf(w - 2*d, h - (if (single) 4 else 27)*d, 76*d)
        val cy = h/2 - (if (single) 1 else 5)*d
        val half = side/2
        ink.color = ColorUtils.setAlphaComponent(look.surface, 224)
        canvas.drawCircle(0f, cy, half, ink)
        ink.color = ColorUtils.setAlphaComponent(look.primary, 50)
        canvas.drawOval(-half*.9f, cy+half*.76f, half*.9f, cy+half, ink)
        if (nest.kind == JilongNest.Kind.LIBRARY) {
            // Two shelves of little cloth-bound books behind the reading nook.
            for (row in 0..1) {
                val bottom = cy - half - 2*d - row*10*d
                if (bottom < 8*d) break
                val unit = minOf(half / 5, 5*d)
                for (i in -4..3) {
                    ink.color = shelfColors[(i + 4 + row) % shelfColors.size]
                    val x = (i + .5f)*unit
                    val top = bottom - (5 + (i+4+row)%4)*d
                    canvas.drawRoundRect(x-unit*.42f, top, x+unit*.42f, bottom, d, d, ink)
                }
                ink.color = look.frame
                canvas.drawRoundRect(-4.6f*unit, bottom, 4.6f*unit, bottom+1.5f*d, d, d, ink)
            }
        }
        art?.apply {
            setBounds((-half).roundToInt(), (cy-half).roundToInt(), half.roundToInt(), (cy+half).roundToInt())
            draw(canvas)
        }
        ink.textAlign = Paint.Align.CENTER
        ink.isFakeBoldText = true
        if (nest.kind == JilongNest.Kind.NAP) {
            ink.color = look.primary
            ink.textSize = 12*d
            canvas.drawText("z Z", half*.4f, cy-half*.8f, ink)
        } else {
            val bottom = cy + half
            val page = minOf(half*.54f, 13*d)
            paper.reset()
            paper.moveTo(0f, bottom)
            paper.lineTo(-page, bottom - 2*d)
            paper.lineTo(-page, bottom - 9*d)
            paper.lineTo(0f, bottom - 7*d)
            paper.lineTo(page, bottom - 9*d)
            paper.lineTo(page, bottom - 2*d)
            paper.close()
            ink.color = look.primary
            canvas.drawPath(paper, ink)
            ink.color = look.accent
            ink.strokeWidth = 1.4f*d
            canvas.drawLine(0f, bottom-7*d, 0f, bottom, ink)
        }
        if (!single) {
            val label = nest.kind.label
            ink.textSize = minOf(10*d, (w-6*d) / label.length)
            val y = cy + half + 3*d
            val radius = ink.measureText(label)/2 + 3*d
            ink.color = look.primary
            canvas.drawRoundRect(-radius, y, radius, y+15*d, 6*d, 6*d, ink)
            ink.color = look.surface
            canvas.drawText(label, 0f, y+11*d, ink)
        }
        canvas.restoreToCount(saved)
    }
}
