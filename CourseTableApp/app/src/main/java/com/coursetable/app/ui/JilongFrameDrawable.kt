package com.coursetable.app.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.sin

/** 各衣装的双线花边：仅在 9dp 预留边带内绘制，不覆盖课程格或触摸目标。 */
class JilongFrameDrawable(val look: JilongLook, private val density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var opacity = 255
    private fun dp(n: Float) = n * density
    private fun ink(color: Int, alpha: Int = 255) {
        paint.color = ColorUtils.setAlphaComponent(color, alpha * opacity / 255)
    }
    override fun draw(canvas: Canvas) {
        val b = RectF(bounds)
        if (b.width() < dp(20f) || b.height() < dp(20f)) return
        paint.style = Paint.Style.FILL
        // 花边底色只画四条边带，中央保持完全透明。
        ink(look.surface, 222)
        val inset = dp(8f)
        canvas.drawRect(b.left,b.top,b.right,b.top+inset,paint)
        canvas.drawRect(b.left,b.bottom-inset,b.right,b.bottom,paint)
        canvas.drawRect(b.left,b.top+inset,b.left+inset,b.bottom-inset,paint)
        canvas.drawRect(b.right-inset,b.top+inset,b.right,b.bottom-inset,paint)
        paint.style = Paint.Style.STROKE
        ink(look.frame, 230)
        paint.strokeWidth = dp(1.15f)
        val outer = RectF(b).apply { inset(dp(1.3f),dp(1.3f)) }
        canvas.drawRoundRect(outer,dp(7f),dp(7f),paint)
        ink(look.accent, 205)
        paint.strokeWidth = dp(.65f)
        val inner = RectF(b).apply { inset(dp(7.5f),dp(7.5f)) }
        canvas.drawRoundRect(inner,dp(5f),dp(5f),paint)
        val left = b.left+dp(4.4f)
        val right = b.right-dp(4.4f)
        val top = b.top+dp(4.4f)
        val bottom = b.bottom-dp(4.4f)
        val step = dp(25f)
        var x = b.left+dp(15f)
        while (x < b.right-dp(13f)) {
            motif(canvas,x,top,0f)
            motif(canvas,x,bottom,180f)
            x += step
        }
        var y = b.top+dp(15f)
        while (y < b.bottom-dp(13f)) {
            motif(canvas,left,y,-90f)
            motif(canvas,right,y,90f)
            y += step
        }
        motif(canvas,left,top,0f); motif(canvas,right,top,90f)
        motif(canvas,right,bottom,180f); motif(canvas,left,bottom,270f)
    }

    private fun motif(canvas: Canvas, x: Float, y: Float, rotation: Float) {
        canvas.save()
        canvas.translate(x,y); canvas.rotate(rotation); canvas.scale(density,density)
        paint.strokeWidth = .65f
        paint.style = Paint.Style.STROKE
        ink(look.frame, 230)
        val path = Path()
        when(look.motif) {
            JilongLook.Motif.STAR -> {
                path.moveTo(0f,-3.0f);path.lineTo(.8f,-.8f);path.lineTo(3f,0f);path.lineTo(.8f,.8f)
                path.lineTo(0f,3f);path.lineTo(-.8f,.8f);path.lineTo(-3f,0f);path.lineTo(-.8f,-.8f);path.close()
                canvas.drawPath(path,paint)
            }
            JilongLook.Motif.WAVE -> {
                path.moveTo(-3.4f,.4f);path.cubicTo(-1.5f,-2.3f,.2f,2.5f,2.9f,-.6f)
                canvas.drawPath(path,paint)
                canvas.drawCircle(2.8f,-1.7f,.55f,paint)
            }
            JilongLook.Motif.SAKURA -> {
                for (i in 0 until 5) {
                    val t = i * Math.PI * 2 / 5
                    canvas.drawCircle((cos(t)*1.65).toFloat(),(sin(t)*1.65).toFloat(),1.1f,paint)
                }
                paint.style = Paint.Style.FILL; ink(look.accent);canvas.drawCircle(0f,0f,.6f,paint)
            }
            JilongLook.Motif.ROSE -> {
                canvas.drawCircle(0f,0f,2.5f,paint)
                path.moveTo(1.5f,-1f);path.cubicTo(-2f,-2f,-2f,1.7f,.5f,1.1f)
                path.cubicTo(2.1f,.4f,-.3f,-1.4f,-.6f,0f)
                canvas.drawPath(path,paint)
            }
            JilongLook.Motif.LACE -> {
                for (i in -1..1) canvas.drawArc(i*2f-1.1f,-2.2f,i*2f+1.1f,.8f,0f,180f,false,paint)
                paint.style = Paint.Style.FILL;ink(look.accent);canvas.drawCircle(0f,-1.1f,.55f,paint)
            }
            JilongLook.Motif.BAMBOO -> {
                canvas.drawLine(-2.6f,2.1f,2.7f,-2.1f,paint)
                canvas.drawLine(-1.2f,.8f,-2.3f,-1.9f,paint)
                canvas.drawLine(.6f,-.5f,2.8f,1.7f,paint)
            }
            JilongLook.Motif.CRANE -> {
                path.moveTo(-3f,-.9f);path.lineTo(0f,.1f);path.lineTo(3f,-.9f);path.lineTo(.7f,2f)
                path.lineTo(0f,.1f);path.lineTo(-.7f,2f);path.close()
                canvas.drawPath(path,paint)
            }
            JilongLook.Motif.LILY -> {
                path.moveTo(0f,2.5f);path.quadTo(-4f,-.8f,-.5f,-2.7f)
                path.quadTo(0f,-1.5f,.5f,-2.7f);path.quadTo(4f,-.8f,0f,2.5f);path.close()
                canvas.drawPath(path,paint);canvas.drawLine(0f,-.6f,0f,2f,paint)
            }
            JilongLook.Motif.KNOT -> {
                path.moveTo(-2.6f,0f);path.lineTo(0f,-2.6f);path.lineTo(2.6f,0f);path.lineTo(0f,2.6f);path.close()
                canvas.drawPath(path,paint);canvas.drawLine(-1.1f,-1.1f,1.1f,1.1f,paint)
                canvas.drawLine(-1.1f,1.1f,1.1f,-1.1f,paint)
            }
            JilongLook.Motif.COMET -> {
                canvas.drawCircle(1.4f,-.5f,1.35f,paint)
                canvas.drawLine(-3f,1.3f,.15f,.2f,paint);canvas.drawLine(-2.6f,-.9f,-.1f,-.6f,paint)
            }
            JilongLook.Motif.GOTHIC -> {
                path.moveTo(-2.6f,2f);path.quadTo(-2.5f,-1.5f,0f,-2.8f)
                path.quadTo(2.5f,-1.5f,2.6f,2f);path.close();canvas.drawPath(path,paint)
                canvas.drawLine(0f,-1.3f,0f,1.4f,paint)
            }
            JilongLook.Motif.PEARL -> {
                for(i in -1..1) canvas.drawCircle(i*2.1f,0f,1f,paint)
                paint.style=Paint.Style.FILL;ink(look.accent);canvas.drawCircle(0f,0f,.55f,paint)
            }
            JilongLook.Motif.MOON -> {
                path.moveTo(1.5f,-2.5f);path.cubicTo(-3.5f,-2.8f,-3.5f,3f,1.5f,2.5f)
                path.cubicTo(-.2f,1.5f,-.5f,-1f,1.5f,-2.5f);path.close();canvas.drawPath(path,paint)
                canvas.drawCircle(2.4f,-1.5f,.5f,paint)
            }
            JilongLook.Motif.FLAME -> {
                path.moveTo(-1.8f,2.2f);path.cubicTo(-3f,0f,-.8f,-.6f,0f,-2.9f)
                path.cubicTo(1f,-1f,3f,1.5f,1.5f,2.2f);path.close();canvas.drawPath(path,paint)
            }
            JilongLook.Motif.JADENODE -> {
                canvas.drawCircle(0f,0f,2.3f,paint);canvas.drawCircle(0f,0f,.95f,paint)
                canvas.drawLine(-3f,0f,-2.3f,0f,paint);canvas.drawLine(2.3f,0f,3f,0f,paint)
            }
            JilongLook.Motif.TEA -> {
                path.moveTo(-2.3f,-1f);path.lineTo(-1.7f,1.8f);path.quadTo(0f,2.6f,1.7f,1.8f);path.lineTo(2.3f,-1f);path.close()
                canvas.drawPath(path,paint);canvas.drawArc(1.5f,-.8f,3.2f,1.2f,-90f,180f,false,paint)
                canvas.drawLine(-.5f,-1.5f,.2f,-2.7f,paint)
            }
            JilongLook.Motif.RIBBON -> {
                path.moveTo(0f,0f);path.quadTo(-3.3f,-3.2f,-2.8f,.8f);path.quadTo(-1.5f,1.3f,0f,0f)
                path.quadTo(3.3f,-3.2f,2.8f,.8f);path.quadTo(1.5f,1.3f,0f,0f)
                canvas.drawPath(path,paint);canvas.drawLine(0f,0f,-1.2f,2.3f,paint);canvas.drawLine(0f,0f,1.2f,2.3f,paint)
            }
            JilongLook.Motif.MUSIC -> {
                canvas.drawOval(-2.5f,.4f,-.2f,2.2f,paint);canvas.drawLine(-.2f,1.1f,-.2f,-2.7f,paint)
                canvas.drawLine(-.2f,-2.7f,2.8f,-1.5f,paint);canvas.drawLine(2.8f,-1.5f,2.8f,-.4f,paint)
            }
            JilongLook.Motif.CLOUD -> {
                path.moveTo(-3f,.9f);path.cubicTo(-2.6f,-2.1f,-1.1f,-1.9f,0f,-.6f)
                path.cubicTo(1.2f,-2.6f,3f,-1.7f,3f,.9f);path.close();canvas.drawPath(path,paint)
            }
            JilongLook.Motif.GEAR -> {
                canvas.drawCircle(0f,0f,1.8f,paint);canvas.drawCircle(0f,0f,.65f,paint)
                for(i in 0..7) { val t=i*Math.PI/4;canvas.drawLine((1.8*cos(t)).toFloat(),(1.8*sin(t)).toFloat(),(2.8*cos(t)).toFloat(),(2.8*sin(t)).toFloat(),paint) }
            }
            JilongLook.Motif.ORBIT -> {
                canvas.drawCircle(0f,0f,1.3f,paint);canvas.save();canvas.rotate(-30f)
                canvas.drawOval(-3f,-.8f,3f,.8f,paint);canvas.restore()
            }
            JilongLook.Motif.SNOWFLAKE -> {
                for(i in 0..5) { canvas.save();canvas.rotate(i*60f);canvas.drawLine(0f,0f,0f,-2.9f,paint)
                    canvas.drawLine(0f,-1.7f,-.7f,-2.3f,paint);canvas.restore() }
            }
            JilongLook.Motif.SHELL -> {
                path.moveTo(0f,2.5f);path.quadTo(-3.7f,.6f,-2.6f,-1.6f);path.quadTo(0f,-3.2f,2.6f,-1.6f);path.quadTo(3.7f,.6f,0f,2.5f);path.close()
                canvas.drawPath(path,paint);canvas.drawLine(0f,2.5f,-1.3f,-1.9f,paint);canvas.drawLine(0f,2.5f,1.3f,-1.9f,paint)
            }
            JilongLook.Motif.LEAF -> {
                path.moveTo(-2.7f,2f);path.quadTo(-3f,-1.5f,2.6f,-2.4f);path.quadTo(3f,1.5f,-2.7f,2f);path.close()
                canvas.drawPath(path,paint);canvas.drawLine(-2.5f,1.8f,1.9f,-1.9f,paint)
            }
            JilongLook.Motif.SHIELD -> {
                path.moveTo(-2f,-2.3f);path.lineTo(2f,-2.3f);path.lineTo(1.7f,1.1f)
                path.lineTo(0f,2.8f);path.lineTo(-1.7f,1.1f);path.close()
                canvas.drawPath(path,paint);canvas.drawLine(0f,-1.3f,0f,1.4f,paint)
            }
        }
        canvas.restore()
    }
    override fun setAlpha(alpha: Int) { opacity=alpha.coerceIn(0,255); invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter=filter; invalidateSelf() }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
