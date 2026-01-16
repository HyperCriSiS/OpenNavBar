package com.zariep.opennavbar

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import android.view.accessibility.AccessibilityWindowInfo
import android.os.VibrationEffect
import android.os.Vibrator

class NavigationOverlayService : AccessibilityService(),
	SharedPreferences.OnSharedPreferenceChangeListener {

	private lateinit var windowManager: WindowManager
	private lateinit var prefs: SharedPreferences
	private lateinit var vibrator: Vibrator

	private var overlayView: View? = null
	private var revealZoneView: View? = null

	private var touchStartY = 0f
	private var touchStartX = 0f
	private val slideThreshold get() = dpToPx(prefs.getInt("slide_threshold", 30))

	private var userWantsAutoHideOff = true

	private var currentOrientation = Configuration.ORIENTATION_PORTRAIT

	private val handler = Handler(Looper.getMainLooper())
	private var autoHideRunnable: Runnable? = null
	private var isHidden = false

	companion object {
		private const val NOTIFICATION_ID = 1001
		private const val CHANNEL_ID = "nav_overlay_channel"
	}

	override fun onServiceConnected() {
		super.onServiceConnected()
		windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
		prefs = PreferenceManager.getDefaultSharedPreferences(this)
		vibrator = getSystemService(Vibrator::class.java)

		// Check if nav_width is already set. If not, set it to screen width.
		if (!prefs.contains("nav_width")) {
			val displayMetrics = resources.displayMetrics
			val screenWidth = displayMetrics.widthPixels
			prefs.edit().putInt("nav_width", screenWidth).apply()
		}

		currentOrientation = resources.configuration.orientation
		prefs.registerOnSharedPreferenceChangeListener(this)

		createNotificationChannel()
		startForeground(NOTIFICATION_ID, createNotification())

		showOverlay()
		showRevealZone()
	}

	private fun performHapticFeedback(duration: Long = 50) {
		if (!prefs.getBoolean("enable_haptic", true)) return
		
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
		} else {
			@Suppress("DEPRECATION")
			vibrator.vibrate(duration)
		}
	}


	override fun onDestroy() {
		super.onDestroy()
		prefs.unregisterOnSharedPreferenceChangeListener(this)
		removeOverlay()
		removeRevealZone()
	}

	override fun onInterrupt() {}

	override fun onAccessibilityEvent(event: AccessibilityEvent?) {
		// Only run logic when windows change (keyboard appearing/disappearing)
		if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
			event?.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
			
			val isKeyboardVisible = checkIsKeyboardVisible()
			handleKeyboardStateChange(isKeyboardVisible)
		}
	}

	private fun handleKeyboardStateChange(isKeyboardVisible: Boolean) {
		val autoHideEnabledInSettings = prefs.getBoolean("auto_hide_enabled", false)
		val hideOnKeyboardEnabled = prefs.getBoolean("hide_on_keyboard", true)

		if (isKeyboardVisible && hideOnKeyboardEnabled) {
			// Keyboard is active and user wants it hidden
			if (!isHidden) {
				hideOverlay()
			}
			if (revealZoneView == null) {
				showRevealZone()
			}
		} else if (!isKeyboardVisible) {
			// Keyboard is gone: Restore state
			if (!autoHideEnabledInSettings) {
				// If they had it "Always On", bring it back permanently
				showOverlayAnimated()
				removeRevealZone()
			} else {
				// If they are using standard Auto-Hide, just let the timer take over
				scheduleAutoHide()
			}
		}
	}

	private fun checkIsKeyboardVisible(): Boolean {
		val windowList = windows
		for (window in windowList) {
			if (window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
				return true
			}
		}
		return false
	}

	override fun onConfigurationChanged(newConfig: Configuration) {
		super.onConfigurationChanged(newConfig)
		if (newConfig.orientation != currentOrientation) {
			currentOrientation = newConfig.orientation
			// Re-draw both to handle gravity/position changes
			updateOverlayLive()
			showRevealZone()
		}
	}

	// ----------------------------------------------------
	// Overlay Management
	// ----------------------------------------------------

	private fun showOverlay() {
		if (overlayView != null) return

		overlayView = LayoutInflater.from(this).inflate(R.layout.navigation_overlay, null, false)

		// Initial layout params
		val params = WindowManager.LayoutParams(
			0, 0, // Will be set in updateOverlayLive
			WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
			WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
			PixelFormat.TRANSLUCENT
		)

		windowManager.addView(overlayView, params)
		updateOverlayLive()
	}

	private fun updateOverlayLive() {
		overlayView?.let { view ->
			val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE
			val container = view.findViewById<LinearLayout>(R.id.navContainer)


			container.orientation = if (isLandscape) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL

			configureOverlayView(view)

			val params = view.layoutParams as WindowManager.LayoutParams

			val screenWidth = resources.displayMetrics.widthPixels
			val prefWidth = prefs.getInt("nav_width", screenWidth)
			val prefHeight = prefs.getInt("nav_height", 100)
			val prefPadding = prefs.getInt("button_padding", 10)

			if (isLandscape) {
				params.width = prefHeight
				params.height = prefWidth
				params.gravity = Gravity.END or Gravity.CENTER_VERTICAL
			} else {
				params.width = prefWidth
				params.height = prefHeight
				params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
			}

			windowManager.updateViewLayout(view, params)

			windowManager.updateViewLayout(view, params)
		}

		isHidden = false
		overlayView?.translationX = 0f
		overlayView?.translationY = 0f
		overlayView?.alpha = 1f
		overlayView?.visibility = View.VISIBLE
		scheduleAutoHide()
	}

	private fun removeOverlay() {
		autoHideRunnable?.let { handler.removeCallbacks(it) }
		overlayView?.let {
			windowManager.removeView(it)
			overlayView = null
		}
	}

	private fun showRevealZone() {
		removeRevealZone()
		val isKeyboardVisible = checkIsKeyboardVisible()
		if (!prefs.getBoolean("auto_hide_enabled", false) && !isKeyboardVisible) return
		
		if (!prefs.getBoolean("auto_hide_enabled", false)) return

		val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE
		val zoneThickness = dpToPx(24)
		val requireSlide = prefs.getBoolean("require_slide_gesture", true)

		revealZoneView = FrameLayout(this).apply {
			setBackgroundColor(Color.TRANSPARENT)
			setOnTouchListener { _, event ->
				when (event.action) {
					android.view.MotionEvent.ACTION_DOWN -> {
						touchStartX = event.rawX
						touchStartY = event.rawY
						true
					}
					android.view.MotionEvent.ACTION_UP -> {
						if (requireSlide) {
							// Calculate slide distance
							val deltaX = event.rawX - touchStartX
							val deltaY = event.rawY - touchStartY
							val slideDistance = if (isLandscape) -deltaX else -deltaY
							
							// Show only if user slid inward far enough
							if (slideDistance >= slideThreshold) {
								showOverlayAnimated()
							}
						} else {
							// Simple tap mode for broken touch screens
							showOverlayAnimated()
						}
						true
					}
					else -> true
				}
			}
		}

		val params = WindowManager.LayoutParams(
			if (isLandscape) zoneThickness else WindowManager.LayoutParams.MATCH_PARENT,
			if (isLandscape) WindowManager.LayoutParams.MATCH_PARENT else zoneThickness,
			WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
			WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
					WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
					WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
			PixelFormat.TRANSLUCENT
		)

		params.gravity = if (isLandscape) Gravity.END else Gravity.BOTTOM
		windowManager.addView(revealZoneView, params)
	}

	private fun removeRevealZone() {
		revealZoneView?.let {
			windowManager.removeView(it)
			revealZoneView = null
		}
	}

	// ----------------------------------------------------
	// Animations and Auto-Hide
	// ----------------------------------------------------

	private fun scheduleAutoHide() {
		if (!prefs.getBoolean("auto_hide_enabled", false)) {
			disableRevealZoneTouch()
			return
		}
		val delay = prefs.getInt("auto_hide_delay", 3000)
		autoHideRunnable?.let { handler.removeCallbacks(it) }
		autoHideRunnable = Runnable { hideOverlay() }
		handler.postDelayed(autoHideRunnable!!, delay.toLong())
	}

	private fun hideOverlay() {
		if (overlayView == null || isHidden) return
		val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE

		overlayView?.animate()
			?.translationY(if (isLandscape) 0f else overlayView!!.height.toFloat())
			?.translationX(if (isLandscape) overlayView!!.width.toFloat() else 0f)
			?.alpha(0f)
			?.setDuration(250)
			?.withEndAction {
				overlayView?.visibility = View.GONE
				isHidden = true
				enableRevealZoneTouch()
			}
			?.start()
	}

	private fun showOverlayAnimated() {
		if (overlayView == null || !isHidden) return
		val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE

		overlayView?.apply {
			visibility = View.VISIBLE
			translationY = if (isLandscape) 0f else height.toFloat()
			translationX = if (isLandscape) width.toFloat() else 0f
			alpha = 0f

			animate()
				.translationY(0f)
				.translationX(0f)
				.alpha(1f)
				.setDuration(200)
				.start()
		}

		isHidden = false
		disableRevealZoneTouch()
		scheduleAutoHide()
	}

	private fun enableRevealZoneTouch() {
		revealZoneView?.let { zone ->
			val params = zone.layoutParams as WindowManager.LayoutParams
			params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
			windowManager.updateViewLayout(zone, params)
		}
	}

	private fun disableRevealZoneTouch() {
		revealZoneView?.let { zone ->
			val params = zone.layoutParams as WindowManager.LayoutParams
			params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
			windowManager.updateViewLayout(zone, params)
		}
	}

	// ----------------------------------------------------
	// View and Clicks
	// ----------------------------------------------------

	private fun handleLongPress(buttonType: String) {
		if (!prefs.getBoolean("enable_long_press", true)) return

		val action = prefs.getString("long_press_$buttonType", "none") ?: "none"

		val globalAction = when (action) {
			"screenshot" -> GLOBAL_ACTION_TAKE_SCREENSHOT
			"notifications" -> GLOBAL_ACTION_NOTIFICATIONS
			"quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
			"power_menu" -> GLOBAL_ACTION_POWER_DIALOG
			"app_menu" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS
			} else GLOBAL_ACTION_RECENTS
			"split_screen" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
				GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
			} else GLOBAL_ACTION_RECENTS
			"lock_screen" -> GLOBAL_ACTION_LOCK_SCREEN
			else -> return
		}

		performHapticFeedback(70)
		performGlobalAction(globalAction)
		scheduleAutoHide()
	}

	private fun configureOverlayView(view: View) {
		val container = view.findViewById<LinearLayout>(R.id.navContainer)
		val backButton = view.findViewById<FrameLayout>(R.id.backButton)
		val homeButton = view.findViewById<FrameLayout>(R.id.homeButton)
		val recentButton = view.findViewById<FrameLayout>(R.id.recentButton)

		val backIcon = view.findViewById<ImageView>(R.id.backIcon)
		val homeIcon = view.findViewById<ImageView>(R.id.homeIcon)
		val recentIcon = view.findViewById<ImageView>(R.id.recentIcon)

		// Load Preferences
		val bgColor = prefs.getInt("background_color", Color.parseColor("#CC000000"))
		val buttonColor = prefs.getInt("button_color", Color.WHITE)
		val swapBackRecent = prefs.getBoolean("swap_back_recent", false)
		val swapInLandscape = prefs.getBoolean("swap_landscape", false)
		val userPaddingDp = prefs.getInt("button_padding", 10)

		val maskEnabled = prefs.getBoolean("mask_custom_images", true)

		val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE
		val shouldSwap = swapBackRecent xor (swapInLandscape && isLandscape)

		container.setBackgroundColor(bgColor)

		listOf(backButton, homeButton, recentButton).forEach { button ->
			val lp = button.layoutParams as LinearLayout.LayoutParams
			if (isLandscape) {
				lp.width = LinearLayout.LayoutParams.MATCH_PARENT
				lp.height = 0
				lp.weight = 1f
				lp.setMargins(0, 2, 0, 2)
			} else {
				lp.width = 0
				lp.height = LinearLayout.LayoutParams.MATCH_PARENT
				lp.weight = 1f
				lp.setMargins(2, 0, 2, 0)
			}
			button.layoutParams = lp
		}

		val finalPaddingPx = dpToPx(userPaddingDp).coerceAtLeast(0)

		val customPaths = mapOf(
			R.id.backIcon to prefs.getString("back_image_path", null),
			R.id.homeIcon to prefs.getString("home_image_path", null),
			R.id.recentIcon to prefs.getString("recent_image_path", null)
		)

		listOf(backIcon, homeIcon, recentIcon).forEach { icon ->
			icon.setPadding(finalPaddingPx, finalPaddingPx, finalPaddingPx, finalPaddingPx)

			val customPath = customPaths[icon.id]
			val isCustom = customPath != null

			if (maskEnabled || !isCustom) {
				icon.setColorFilter(buttonColor)
			} else {
				icon.clearColorFilter()
			}
		}

		// Load the actual Bitmaps or Resource IDs
		loadCustomImages(backIcon, homeIcon, recentIcon)

		container.removeAllViews()
		val orderedViews = if (shouldSwap) {
			listOf(recentButton, homeButton, backButton)
		} else {
			listOf(backButton, homeButton, recentButton)
		}
		orderedViews.forEach { container.addView(it) }

		// Click Listeners
		backButton.setOnClickListener {
			performHapticFeedback()
			performGlobalAction(GLOBAL_ACTION_BACK)
			scheduleAutoHide()
		}

		homeButton.setOnClickListener {
			performHapticFeedback()
			performGlobalAction(GLOBAL_ACTION_HOME)
			scheduleAutoHide()
		}

		recentButton.setOnClickListener {
			performHapticFeedback()
			performGlobalAction(GLOBAL_ACTION_RECENTS)
			scheduleAutoHide()
		}

		// Long Press
		backButton.setOnLongClickListener { handleLongPress("back"); true }
		homeButton.setOnLongClickListener { handleLongPress("home"); true }
		recentButton.setOnLongClickListener { handleLongPress("recent"); true }

		container.setOnTouchListener { _, _ -> if (!isHidden) scheduleAutoHide(); false }
	}

	private fun loadCustomImages(back: ImageView, home: ImageView, recent: ImageView) {
		fun load(icon: ImageView, key: String, defaultDrawable: Int) {
			val path = prefs.getString(key, null)
			if (path != null) {
				BitmapFactory.decodeFile(path)?.let {
					icon.setImageBitmap(it)
				} ?: run {
					icon.setImageResource(defaultDrawable)
				}
			} else {
				icon.setImageResource(defaultDrawable)
			}
		}
		
		load(back, "back_image_path", R.drawable.ic_back)
		load(home, "home_image_path", R.drawable.ic_home)
		load(recent, "recent_image_path", R.drawable.ic_recent)
	}

	private val updateHandler = Handler(Looper.getMainLooper())
	override fun onSharedPreferenceChanged(shred: SharedPreferences, key: String?) {
		updateHandler.removeCallbacksAndMessages(null)
		updateHandler.postDelayed({
			if (key == "auto_hide_enabled" || key == "mask_custom_images") {
				showRevealZone()
			}
			updateOverlayLive()
		}, 50)
	}

	private fun createNotificationChannel() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			val chan = NotificationChannel(CHANNEL_ID, "Nav Overlay", NotificationManager.IMPORTANCE_LOW)
			getSystemService(NotificationManager::class.java).createNotificationChannel(chan)
		}
	}

	private fun createNotification(): Notification {
		return NotificationCompat.Builder(this, CHANNEL_ID)
			.setContentTitle("Navigation Active").setSmallIcon(R.drawable.ic_navigation).build()
	}

	private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}