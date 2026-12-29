package com.coursetable.app.ui

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/** A deliberate continuous hold; no ordinary long-click listener or retained state. */
internal class JilongGalleryHold(private val target:View,private val action:()->Unit) {
    private val handler=Handler(Looper.getMainLooper())
    private val slop=ViewConfiguration.get(target.context).scaledTouchSlop.toFloat()
    private var armed=false
    private var startX=0f
    private var startY=0f
    private val fire=Runnable {
        if(armed && target.isAttachedToWindow) {
            armed=false
            target.isPressed=false
            action()
        }
    }

    init {
        target.setOnTouchListener { _, event ->
            when(event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancel()
                    armed=true
                    startX=event.x;startY=event.y
                    target.isPressed=true
                    handler.postDelayed(fire,2000L)
                }
                MotionEvent.ACTION_MOVE -> if(event.pointerCount!=1 || hypot(event.x-startX,event.y-startY)>slop)cancel()
                MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP,MotionEvent.ACTION_OUTSIDE -> cancel()
            }
            true
        }
    }
    fun cancel() {
        armed=false
        handler.removeCallbacks(fire)
        target.isPressed=false
    }
}
