package com.zariep.opennavbar

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout
import kotlin.math.abs

// Detects a swipe along the bar, whether it starts on a button or in the gap between buttons.
class SwipeInterceptLayout(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

	var swipeThreshold = Float.MAX_VALUE
	// Called once per swipe with true for right (or down on a vertical bar).
	var onSwipe: ((forward: Boolean) -> Unit)? = null

	private var startX = 0f
	private var startY = 0f
	private var swiping = false

	private fun along(ev: MotionEvent) = if (orientation == VERTICAL) ev.rawY - startY else ev.rawX - startX
	private fun across(ev: MotionEvent) = if (orientation == VERTICAL) ev.rawX - startX else ev.rawY - startY

	private fun isSwipe(ev: MotionEvent): Boolean {
		val distance = abs(along(ev))
		return distance >= swipeThreshold && distance > abs(across(ev)) * 1.5f
	}

	override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
		when (ev.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				startX = ev.rawX
				startY = ev.rawY
				swiping = false
			}
			MotionEvent.ACTION_MOVE -> if (!swiping && isSwipe(ev)) {
				swiping = true
				return true
			}
		}
		return false
	}

	override fun onTouchEvent(ev: MotionEvent): Boolean {
		when (ev.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				startX = ev.rawX
				startY = ev.rawY
				swiping = false
				return true
			}
			MotionEvent.ACTION_MOVE -> if (!swiping && isSwipe(ev)) swiping = true
			MotionEvent.ACTION_UP -> if (swiping) {
				swiping = false
				onSwipe?.invoke(along(ev) > 0)
				return true
			}
			MotionEvent.ACTION_CANCEL -> swiping = false
		}
		return super.onTouchEvent(ev)
	}
}
