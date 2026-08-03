package com.zariep.opennavbar

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout
import kotlin.math.abs

class SwipeInterceptLayout(context: Context, attrs: AttributeSet? = null) :
	LinearLayout(context, attrs) {

	var swipeThreshold = 40f
	var onHorizontalSwipe: ((String) -> Unit)? = null

	private var startX = 0f
	private var startY = 0f
	private var intercepting = false

	override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
		when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> resetGesture(event)
			MotionEvent.ACTION_MOVE -> {
				if (!intercepting && isHorizontalSwipe(event)) {
					intercepting = true
					return true
				}
			}
			MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> intercepting = false
		}
		return false
	}

	override fun onTouchEvent(event: MotionEvent): Boolean {
		when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				resetGesture(event)
				return true
			}
			MotionEvent.ACTION_MOVE -> {
				if (!intercepting && isHorizontalSwipe(event)) intercepting = true
				return intercepting || super.onTouchEvent(event)
			}
			MotionEvent.ACTION_UP -> {
				if (intercepting) {
					val direction = if (event.rawX < startX) "left" else "right"
					intercepting = false
					performClick()
					onHorizontalSwipe?.invoke(direction)
					return true
				}
			}
			MotionEvent.ACTION_CANCEL -> intercepting = false
		}
		return super.onTouchEvent(event)
	}

	override fun performClick(): Boolean {
		super.performClick()
		return true
	}

	private fun resetGesture(event: MotionEvent) {
		startX = event.rawX
		startY = event.rawY
		intercepting = false
	}

	private fun isHorizontalSwipe(event: MotionEvent): Boolean {
		val dx = abs(event.rawX - startX)
		val dy = abs(event.rawY - startY)
		return dx >= swipeThreshold && dx > dy * 1.5f
	}
}
