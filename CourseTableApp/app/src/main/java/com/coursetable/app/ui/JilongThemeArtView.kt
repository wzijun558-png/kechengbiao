package com.coursetable.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.abs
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
    private var sourceCrop: Rect? = null
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bound = false
    private val mask = Path()
    var displayedSource = JilongArtSource.ORIGINAL
        private set
    var displayedOutfit: com.coursetable.app.engine.JilongOutfit? = null
        private set
    /** Bundled resource selected by this frame, zero when using an authenticated local bitmap. */
    internal var displayedResource: Int = 0
        private set

    internal val focusedAlternate: Boolean
        get() = displayedSource == JilongArtSource.ALTERNATE && sourceCrop != null

    fun bind(look: JilongLook, source: JilongArtSource, privateImage: Bitmap? = null,
             panorama: Boolean = false) {
        val original = context.getDrawable(look.bannerRes) ?: return
        val ratio = original.intrinsicWidth.toFloat() / original.intrinsicHeight.coerceAtLeast(1)
        if (!bound || originalRatio != ratio) {
            originalRatio = ratio.coerceIn(.15f, 12f)
            requestLayout()
        }
        bound = true
        scene = context.getDrawable(look.sceneRes)
        baseColor = look.primary
        sourceCrop = null
        val alternate = if (source == JilongArtSource.ALTERNATE) {
            resolveThemeAlternate(context, look, originalRatio)
        } else null
        when {
            source == JilongArtSource.LOCAL && privateImage != null -> {
                setImageBitmap(privateImage)
                sourceCrop = bannerContent(privateImage, originalRatio)
                displayedSource = JilongArtSource.LOCAL
                displayedResource = 0
            }
            alternate != null -> {
                setImageDrawable(alternate.second)
                val bitmap = (alternate.second as? BitmapDrawable)?.bitmap
                if (!panorama && bitmap != null && alternate.first == look.themeAlternateBanner(context)) {
                    sourceCrop = AlternateFraming.windowFor(look.outfit, bitmap.width, bitmap.height)
                }
                displayedSource = JilongArtSource.ALTERNATE
                displayedResource = alternate.first
            }
            else -> {
                setImageDrawable(original)
                displayedSource = JilongArtSource.ORIGINAL
                displayedResource = look.bannerRes
            }
        }
        val sourceRatio = sourceCrop?.let { it.width().toFloat() / it.height() }
            ?: (drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.coerceAtLeast(1))
        // Placement depends on the aspect ratio, never on where the image was loaded from.
        useSafeArea = abs(sourceRatio - originalRatio) > RATIO_TOLERANCE
        displayedOutfit = look.outfit
        contentDescription = "霁珑 · " + look.outfit.title + " · " + displayedSource.label +
            if (focusedAlternate) "近景" else ""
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
        val src = sourceCrop
        return fitArtwork(width.toFloat(), height.toFloat(), (src?.width() ?: d.intrinsicWidth).toFloat(),
            (src?.height() ?: d.intrinsicHeight).toFloat(), useSafeArea, originalRatio)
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
        drawable?.let { image ->
            val src = sourceCrop
            if (src != null && image is BitmapDrawable) {
                canvas.drawBitmap(image.bitmap, src, artworkRect(), bitmapPaint)
            } else {
                drawAt(canvas, image, artworkRect())
            }
        }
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
        private const val RATIO_TOLERANCE = .02f

        /** Exclude a solid dark export frame only in the banner. The viewer retains the original.
         * First find candidate edges on the centre lines, then verify every excluded pixel. */
        internal fun bannerContent(image: Bitmap, ratio: Float): Rect? {
            val w = image.width
            val h = image.height
            if (image.config == Bitmap.Config.HARDWARE || abs(w.toFloat() / h - ratio) > RATIO_TOLERANCE) return null
            val matte = image.getPixel(0, 0)
            if (Color.alpha(matte) != 255 || maxOf(Color.red(matte), Color.green(matte), Color.blue(matte)) > 64) return null
            if (image.getPixel(w-1, 0) != matte || image.getPixel(0, h-1) != matte ||
                image.getPixel(w-1, h-1) != matte) return null

            val row = IntArray(w)
            val col = IntArray(h)
            image.getPixels(row, 0, w, 0, h/2, w, 1)
            image.getPixels(col, 0, 1, w/2, 0, 1, h)
            val left = row.indexOfFirst { it != matte }
            val right = row.indexOfLast { it != matte } + 1
            val top = col.indexOfFirst { it != matte }
            val bottom = col.indexOfLast { it != matte } + 1
            if (left !in 2..w/6 || w-right !in 2..w/6 || top !in 2..h/6 || h-bottom !in 2..h/6) return null
            if (abs((right-left).toFloat() / (bottom-top) - ratio) > RATIO_TOLERANCE) return null
            for (y in 0 until h) {
                image.getPixels(row, 0, w, 0, y, w, 1)
                if (y < top || y >= bottom) {
                    if (row.any { it != matte }) return null
                } else {
                    for (x in 0 until left) if (row[x] != matte) return null
                    for (x in right until w) if (row[x] != matte) return null
                }
            }
            return Rect(left, top, right, bottom)
        }

        /** Keep the vertical bundled artwork available even if an optional banner is missing or
         * does not match the original canvas. Full-screen gallery never calls this resolver. */
        internal fun resolveThemeAlternate(context: Context, look: JilongLook, originalRatio: Float,
                                           preferred: Int = look.themeAlternateBanner(context)): Pair<Int,Drawable>? {
            fun read(id: Int): Drawable? = if (id == 0) null else runCatching {
                context.getDrawable(id)
            }.getOrNull()?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
            val wide = read(preferred)
            if (wide != null && abs(wide.intrinsicWidth.toFloat() / wide.intrinsicHeight - originalRatio) <= RATIO_TOLERANCE) {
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
            // Exact-ratio sources share one destination. Re-scaling via each source's pixel
            // dimensions introduces small rounding differences across close-up and full art.
            if (!safe && sourceW / sourceH == originalRatio) {
                return RectF((w-logicalWidth)/2f, (h-logicalHeight)/2f,
                    (w+logicalWidth)/2f, (h+logicalHeight)/2f)
            }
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
