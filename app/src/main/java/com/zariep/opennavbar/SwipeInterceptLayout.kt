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
	private var ownGesture = false

	override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
		when (ev.action) {
			MotionEvent.ACTION_DOWN -> {
				swipeStartX = ev.rawX
				startY = ev.rawY
				intercepting = false
				ownGesture = false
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

	override fun onTouchEvent(ev: MotionEvent): Boolean {
		when (ev.action) {
			MotionEvent.ACTION_DOWN -> {
				swipeStartX = ev.rawX
				startY = ev.rawY
				ownGesture = true
				intercepting = false
				return true
			}
			MotionEvent.ACTION_MOVE -> {
				if (ownGesture && !intercepting) {
					val dx = Math.abs(ev.rawX - swipeStartX)
					val dy = Math.abs(ev.rawY - startY)
					if (dx >= swipeThreshold && dx > dy * 1.5f) {
						intercepting = true
					}
				}
			}
			MotionEvent.ACTION_UP -> {
				if (ownGesture && intercepting) {
					intercepting = false
					ownGesture = false
					val fakeUp = MotionEvent.obtain(ev)
					callOnTouchListenerUp(fakeUp)
					fakeUp.recycle()
					return true
				}
				ownGesture = false
				intercepting = false
			}
			MotionEvent.ACTION_CANCEL -> {
				ownGesture = false
				intercepting = false
			}
		}
		return super.onTouchEvent(ev)
	}

	private fun callOnTouchListenerUp(ev: MotionEvent) {
		intercepting = true
		performTouchListenerUp(ev)
		intercepting = false
	}

	var onSwipeUpCallback: ((MotionEvent) -> Unit)? = null

	private fun performTouchListenerUp(ev: MotionEvent) {
		onSwipeUpCallback?.invoke(ev)
	}
}