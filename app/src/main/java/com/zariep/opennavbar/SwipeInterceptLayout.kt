package com.zariep.opennavbar

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout

class SwipeInterceptLayout(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

	var swipeThreshold = 40f
	internal var intercepting = false
	internal var swipeStartX = 0f 

	private var startY = 0f

	override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
		when (ev.action) {
			MotionEvent.ACTION_DOWN -> {
				swipeStartX = ev.rawX 
				startY = ev.rawY
				intercepting = false
			}
			MotionEvent.ACTION_MOVE -> {
				val dx = Math.abs(ev.rawX - swipeStartX)
				val dy = Math.abs(ev.rawY - startY)
				if (!intercepting && dx >= swipeThreshold && dx > dy * 1.5f) {
					intercepting = true
					return true
				}
			}
			MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
				intercepting = false
			}
		}
		return false
	}
}