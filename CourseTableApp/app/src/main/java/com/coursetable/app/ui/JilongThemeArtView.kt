package com.coursetable.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared themed illustration frame. The original artwork defines its aspect ratio; switching files
 * does not change the measured size. An optional pre-composed alternate banner matches that canvas;
 * the untouched vertical gallery image is the fallback, fitted wholly in the right-hand safe area
 * away from the timetable's text/Q overlay. Scene art fills unused space (never a stretched person).
 */
class JilongThemeArtView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {
    private var originalRatio = 1f
    private var scene: Drawable? = null
    private var baseColor: Int = 0
    private var useSafeArea = false
    private var bound = false
    private val mask = Path()
    var displayedSource = JilongArtSource.ORIGINAL
        private set
    var displayedOutfit: com.coursetable.app.engine.JilongOutfit? = null
        private set
    /** Bundled resource selected by this frame, zero when using an authenticated local bitmap. */
    internal var displayedResource: Int = 0
        private set

    fun bind(look: JilongLook, source: JilongArtSource, privateImage: android.graphics.Bitmap? = null) {
        val original = context.getDrawable(look.bannerRes) ?: return
        val ratio = original.intrinsicWidth.toFloat() / original.intrinsicHeight.coerceAtLeast(1)
        if (!bound || originalRatio != ratio) {
            originalRatio = ratio.coerceIn(.15f, 12f)
            requestLayout()
        }
        bound = true
        scene = context.getDrawable(look.sceneRes)
        baseColor = look.primary
        val alternate = if (source == JilongArtSource.ALTERNATE) {
            resolveThemeAlternate(context, look, originalRatio)
        } else null
        when {
            source == JilongArtSource.LOCAL && privateImage != null -> {
                setImageBitmap(privateImage)
                displayedSource = JilongArtSource.LOCAL
                displayedResource = 0
            }
            alternate != null -> {
                setImageDrawable(alternate.second)
                displayedSource = JilongArtSource.ALTERNATE
                displayedResource = alternate.first
            }
            else -> {
                setImageDrawable(original)
                displayedSource = JilongArtSource.ORIGINAL
                displayedResource = look.bannerRes
            }
        }
        val sourceRatio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.coerceAtLeast(1)
        useSafeArea = displayedSource == JilongArtSource.LOCAL ||
            kotlin.math.abs(sourceRatio - originalRatio) > .02f
        displayedOutfit = look.outfit
        contentDescription = "霁珑 · " + look.outfit.title + " · " + displayedSource.label
        invalidate()
    }

    // Original ratio, shared cap and minimum at every surface. The cap leaves the timetable usable
    // on short screens and avoids making a wide landscape display dominate the whole activity.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val den = resources.displayMetrics.density
        val short = resources.configuration.screenHeightDp in 1..480
        val maximum = ((if (short) 120 else 156) * den).roundToInt()
        val minimum = ((if (short) 94 else 104) * den).roundToInt()
        val measuredHeight = (width / originalRatio).roundToInt().coerceIn(minimum, maximum)
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(measuredHeight, heightMeasureSpec))
    }

    internal fun artworkRect(): RectF {
        val d = drawable ?: return RectF()
        return fitArtwork(width.toFloat(), height.toFloat(), d.intrinsicWidth.toFloat(),
            d.intrinsicHeight.toFloat(), useSafeArea, originalRatio)
    }

    override fun onDraw(canvas: Canvas) {
        if (!bound || width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val save = canvas.save()
        mask.reset()
        val radius = 8 * resources.displayMetrics.density
        mask.addRoundRect(RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW)
        canvas.clipPath(mask)
        canvas.drawColor(baseColor)
        scene?.let {
            if (it.intrinsicWidth > 0 && it.intrinsicHeight > 0) {
                val scale = maxOf(w / it.intrinsicWidth, h / it.intrinsicHeight)
                val sw = it.intrinsicWidth * scale
                val sh = it.intrinsicHeight * scale
                drawAt(canvas, it, RectF((w-sw)/2, (h-sh)/2, (w+sw)/2, (h+sh)/2))
            }
        }
        drawable?.let { drawAt(canvas, it, artworkRect()) }
        canvas.restoreToCount(save)
    }

    private fun drawAt(canvas: Canvas, d: Drawable, rect: RectF) {
        if (rect.isEmpty || d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0) return
        val saved = canvas.save()
        canvas.translate(rect.left, rect.top)
        canvas.scale(rect.width() / d.intrinsicWidth, rect.height() / d.intrinsicHeight)
        if (d.bounds.left != 0 || d.bounds.top != 0 ||
            d.bounds.width() != d.intrinsicWidth || d.bounds.height() != d.intrinsicHeight) {
            d.setBounds(0, 0, d.intrinsicWidth, d.intrinsicHeight)
        }
        d.draw(canvas)
        canvas.restoreToCount(saved)
    }

    companion object {
        /** Keep the vertical bundled artwork available even if an optional banner is missing or
         * does not match the original canvas. Full-screen gallery never calls this resolver. */
        internal fun resolveThemeAlternate(context: Context, look: JilongLook, originalRatio: Float,
                                           preferred: Int = look.themeAlternateBanner(context)): Pair<Int,Drawable>? {
            fun read(id: Int): Drawable? = if (id == 0) null else runCatching {
                context.getDrawable(id)
            }.getOrNull()?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
            val wide = read(preferred)
            if (wide != null && kotlin.math.abs(wide.intrinsicWidth.toFloat() / wide.intrinsicHeight - originalRatio) <= .02f) {
                return preferred to wide
            }
            val portrait = look.galleryAlternate(context)
            return read(portrait)?.let { portrait to it }
        }

        internal fun fitArtwork(w: Float, h: Float, sourceW: Float, sourceH: Float,
                                safe: Boolean, originalRatio: Float): RectF {
            if (w <= 0 || h <= 0 || sourceW <= 0 || sourceH <= 0 || originalRatio <= 0) return RectF()
            // The exact original's fitted rectangle is the anchor on every screen, including
            // wide landscape windows where the height cap narrows the original canvas.
            val logicalWidth = min(w, h * originalRatio)
            val logicalHeight = min(h, w / originalRatio)
            val left = if (safe) w * .50f else (w-logicalWidth)/2f
            val right = (w+logicalWidth)/2f - if (safe) logicalWidth*.02f else 0f
            val scale = min((right-left) / sourceW, logicalHeight / sourceH)
            val dw = sourceW * scale
            val dh = sourceH * scale
            val center = (left+right)/2f
            return RectF(center-dw/2f,(h-dh)/2f,center+dw/2f,(h+dh)/2f)
        }
    }
}

enum class JilongArtSource(val label: String) {
    ORIGINAL("原画"), ALTERNATE("异画"), LOCAL("本地图片")
}
