package com.coursetable.app.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.ImageView
import kotlin.math.min

/** 原图查看：适配屏幕、双击放大、双指缩放和平移。始终使用已有图像分辨率。 */
class JilongZoomImageView(context: Context): ImageView(context) {
    private val transform=Matrix()
    private var fitScale=1f
    private var zoom=1f
    private var lastX=0f
    private var lastY=0f

    init { scaleType=ScaleType.MATRIX;isClickable=true;isFocusable=true }
    private val scaler=ScaleGestureDetector(context,object: ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            changeZoom((zoom*detector.scaleFactor).coerceIn(1f,4f),detector.focusX,detector.focusY)
            return true
        }
    })
    private val taps=GestureDetector(context,object: GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent)=true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            changeZoom(if(zoom>1.01f) 1f else 2f,e.x,e.y)
            return true
        }
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean=performClick()
    })

    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        super.onSizeChanged(w,h,oldw,oldh); resetFit()
    }

    fun resetFit() {
        val d=drawable ?: return
        if(width<=0||height<=0||d.intrinsicWidth<=0||d.intrinsicHeight<=0)return
        fitScale=min(width.toFloat()/d.intrinsicWidth,height.toFloat()/d.intrinsicHeight)
        zoom=1f
        transform.reset();transform.postScale(fitScale,fitScale)
        transform.postTranslate((width-d.intrinsicWidth*fitScale)/2f,(height-d.intrinsicHeight*fitScale)/2f)
        imageMatrix=transform
    }
    private fun changeZoom(newZoom:Float,x:Float,y:Float) {
        if(newZoom<=1f) { resetFit();return }
        val by=newZoom/zoom;zoom=newZoom
        transform.postScale(by,by,x,y);clamp();imageMatrix=transform
    }
    private fun clamp() {
        val d=drawable?:return
        val b=RectF(0f,0f,d.intrinsicWidth.toFloat(),d.intrinsicHeight.toFloat())
        transform.mapRect(b)
        val dx=when {
            b.width()<=width -> (width-b.width())/2f-b.left
            b.left>0 -> -b.left
            b.right<width -> width-b.right
            else -> 0f
        }
        val dy=when {
            b.height()<=height -> (height-b.height())/2f-b.top
            b.top>0 -> -b.top
            b.bottom<height -> height-b.bottom
            else -> 0f
        }
        transform.postTranslate(dx,dy)
    }
    override fun onTouchEvent(event: MotionEvent):Boolean {
        scaler.onTouchEvent(event);taps.onTouchEvent(event)
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {lastX=event.x;lastY=event.y}
            MotionEvent.ACTION_MOVE -> {
                if(!scaler.isInProgress && event.pointerCount==1 && zoom>1f) {
                    transform.postTranslate(event.x-lastX,event.y-lastY);clamp();imageMatrix=transform
                }
                lastX=event.x;lastY=event.y
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val remain=if(event.actionIndex==0 && event.pointerCount>1) 1 else 0
                lastX=event.getX(remain);lastY=event.getY(remain)
            }
        }
        return true
    }
    override fun performClick():Boolean { super.performClick();return true }
}
