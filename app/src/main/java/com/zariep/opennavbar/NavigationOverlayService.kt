package com.zariep.opennavbar

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.view.accessibility.AccessibilityWindowInfo
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.PowerManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.view.MotionEvent
import android.widget.Toast
import android.media.AudioManager
import android.util.Log

class NavigationOverlayService : AccessibilityService(),
	SharedPreferences.OnSharedPreferenceChangeListener {

	private lateinit var powerManager: PowerManager
	private val recentAppPackages = ArrayDeque<String>()
	private var currentForegroundPackage: String? = null
	private var pendingCyclePackage: String? = null
	private lateinit var windowManager: WindowManager
	private lateinit var prefs: SharedPreferences
	private lateinit var vibrator: Vibrator
	private var lastKeyboardState = false
	private var keyboardButton: View? = null

	private var overlayView: View? = null
	private var revealZoneView: View? = null

	private var touchStartY = 0f
	private var touchStartX = 0f
	private val slideThreshold get() = dpToPx(prefs.getInt("slide_threshold", 30))

	private var currentOrientation = Configuration.ORIENTATION_PORTRAIT
	private var currentRotation = android.view.Surface.ROTATION_0
	// Orientation whose rotate_* action ran last, so each orientation change runs its action once.
	private var actedOrientation = Configuration.ORIENTATION_UNDEFINED

	private val handler = Handler(Looper.getMainLooper())
	private var autoHideRunnable: Runnable? = null
	private var isHidden = false
	private var isRotating = false
	private val rotationSettleRunnable = Runnable {
		isRotating = false
		reconcileWindowState()
	}
	private val rotationActionRunnable = Runnable { runRotationAction() }
	private var isFullscreenHidden = false
	private var isHiding = false
	// Set by the "hide_navbar" action so the self-healing check does not undo an explicit hide.
	private var isManuallyHidden = false

	private var insetsDebounce: Runnable? = null

	companion object {
		fun keyboardIconRes(style: String?) = when (style) {
			"keyboard" -> R.drawable.ic_keyboard
			"keyboard_outline" -> R.drawable.ic_keyboard_outline
			else -> R.drawable.ic_keyboard_globe
		}

		private const val TAG = "OpenNavBar"
		private const val NOTIFICATION_ID = 1001
		private const val CHANNEL_ID = "nav_overlay_channel"
		// Written by the restart entry points; the service recreates its windows when it changes.
		const val RESTART_REQUEST_KEY = "restart_request"
	}

	// Hide navbar on AOD
	private lateinit var keyguardManager: android.app.KeyguardManager
		private var isLockHidden = false

		private val powerSaveReceiver = object : BroadcastReceiver() {
			override fun onReceive(context: Context?, intent: Intent?) {
				if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
					handler.post {
						updateOverlayBackground()
						updateOverlayButtonColor()
					}
				}
			}
		}

		private val screenStateReceiver = object : android.content.BroadcastReceiver() {
			override fun onReceive(context: Context?, intent: Intent?) {
				when (intent?.action) {
					Intent.ACTION_SCREEN_OFF -> applyLockVisibility(false)
					Intent.ACTION_SCREEN_ON -> applyLockVisibility(!keyguardManager.isKeyguardLocked)
					Intent.ACTION_USER_PRESENT -> applyLockVisibility(true)
				}
			}
		}

		private fun applyLockVisibility(visible: Boolean) {
			isLockHidden = !visible
			if (visible) {
				currentOrientation = resources.configuration.orientation
				currentRotation = getScreenRotation()
				if (overlayView == null) showOverlay() else updateOverlayLive()
				if (revealZoneView == null) showRevealZone()
				// Run a rotate action that was skipped while the screen was locked, once the app's
				// orientation has settled, so the lock screen's orientation does not trigger one.
				handler.removeCallbacks(rotationActionRunnable)
				handler.postDelayed(rotationActionRunnable, 500)
			} else {
				removeOverlay()
				removeRevealZone()
			}
		}
		//

	override fun onServiceConnected() {
		super.onServiceConnected()
		windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
		prefs = PreferenceManager.getDefaultSharedPreferences(this)
		vibrator = getSystemService(Vibrator::class.java)
		powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager

		keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
		registerReceiver(screenStateReceiver, android.content.IntentFilter().apply {
			addAction(Intent.ACTION_SCREEN_OFF)
			addAction(Intent.ACTION_SCREEN_ON)
			addAction(Intent.ACTION_USER_PRESENT)
		})
		registerReceiver(powerSaveReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))

		if (!prefs.contains("nav_width")) {
			val displayMetrics = resources.displayMetrics
			prefs.edit().putInt("nav_width", displayMetrics.widthPixels).apply()
		}

		currentOrientation = resources.configuration.orientation
		actedOrientation = currentOrientation
		prefs.registerOnSharedPreferenceChangeListener(this)

		createNotificationChannel()
		try {
			startForeground(NOTIFICATION_ID, createNotification())
		} catch (e: Exception) {
			// The overlay does not depend on the foreground state; keep running without it.
			Log.w(TAG, "Could not start foreground", e)
		}

		applyLockVisibility(powerManager.isInteractive && !keyguardManager.isKeyguardLocked)
	}

	private fun performHapticFeedback(duration: Long = 50) {
		if (!prefs.getBoolean("enable_haptic", true)) return

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			val effect = VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
			vibrator.vibrate(effect)
		} else {
			@Suppress("DEPRECATION")
			vibrator.vibrate(duration)
		}
	}

	override fun onDestroy() {
		try {
			prefs.unregisterOnSharedPreferenceChangeListener(this)
		} catch (_: Exception) {}

		try {
			unregisterReceiver(screenStateReceiver)
		} catch (_: Exception) {}

		try {
			unregisterReceiver(powerSaveReceiver)
		} catch (_: Exception) {}

		handler.removeCallbacksAndMessages(null)
		removeOverlay()
		removeRevealZone()
		super.onDestroy()
	}

	override fun onInterrupt() {}

	private var navBarCheckRunnable: Runnable? = null

	override fun onAccessibilityEvent(event: AccessibilityEvent?) {
		val eventType = event?.eventType ?: return

		if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
			recordForegroundPackage(event.packageName?.toString())
		}

		if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
			eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
			eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
			// Content changes arrive in bursts: throttle them through the delayed check below
			// instead of resetting it, so a constantly updating app cannot starve it.
			if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
				if (navBarCheckRunnable != null) return
			} else {
				reconcileWindowState(settled = false)
			}

			// IME and floating voice-input windows can disappear before the accessibility
			// window list/insets have settled. Re-check once after the transition so a
			// temporary system navbar cannot leave OpenNavBar stuck hidden.
			navBarCheckRunnable?.let { handler.removeCallbacks(it) }
			navBarCheckRunnable = Runnable {
				navBarCheckRunnable = null
				reconcileWindowState()
			}
			handler.postDelayed(navBarCheckRunnable!!, 350)
		}
	}

	// settled = false for the immediate check on an event: a keyboard that just vanished then
	// still counts as open until the delayed check, so switching keyboards does not flash the bar.
	private fun reconcileWindowState(settled: Boolean = true) {
		if (isLockHidden || overlayView == null) {
			// Recover when the unlock broadcast was missed or the overlay could not be added.
			if (!powerManager.isInteractive || keyguardManager.isKeyguardLocked) return
			applyLockVisibility(true)
			if (overlayView == null) return
		}

		// A 180 degree flip keeps the orientation and may not deliver a configuration change.
		if (getScreenRotation() != currentRotation) handleDisplayChange(resources.configuration.orientation)

		val keyboardVisible = checkIsKeyboardVisible() || (!settled && lastKeyboardState)
		handleKeyboardStateChange(keyboardVisible)

		if (!prefs.getBoolean("hide_on_fullscreen", true)) {
			isFullscreenHidden = false
		} else if (!isRotating) {
			val navBarVisible = isSystemNavBarVisible()
			if (!navBarVisible && !isFullscreenHidden) {
				// Also mark a bar that is already hidden (for example for the keyboard), so the
				// safety net below does not flash it when the keyboard closes in fullscreen.
				isFullscreenHidden = true
				if (!isHidden) scheduleTemporaryHide(prefs.getInt("auto_hide_delay", 3000).toLong())
			} else if (navBarVisible) {
				isFullscreenHidden = false
			}
		}

		// Level-triggered safety net: when no reason to hide remains, cancel any pending
		// temporary hide and make sure the bar is visible. Without this, a short fullscreen
		// phase could leave the bar hidden until a setting was changed.
		val autoHide = prefs.getBoolean("auto_hide_enabled", false)
		val keyboardHides = keyboardVisible && prefs.getBoolean("hide_on_keyboard", true)
		if (!autoHide && !keyboardHides && !isFullscreenHidden && !isManuallyHidden) {
			autoHideRunnable?.let { handler.removeCallbacks(it) }
			showOverlayAnimated()
		}

		if (isHidden) {
			if (revealZoneView == null) showRevealZone() else setRevealZoneTouchable(true)
		}
	}

	private fun recordForegroundPackage(packageName: String?) {
		if (packageName.isNullOrBlank()) return
		if (packageName == this.packageName || packageName == "com.android.systemui") return

		if (packageName == pendingCyclePackage) {
			currentForegroundPackage = packageName
			pendingCyclePackage = null
			return
		}
		if (packageName == currentForegroundPackage) return
		// On the home screen no app is current, so "last app" returns to the newest one.
		if (packageName == getHomePackage()) currentForegroundPackage = null
		// Only track launchable apps: skip the keyboard, the launcher and helper windows.
		if (packageManager.getLaunchIntentForPackage(packageName) == null ||
			packageName == getHomePackage() || packageName == getInputMethodPackage()) return
		// A cycle launch that never arrived must not swallow a later real switch.
		pendingCyclePackage = null

		currentForegroundPackage = packageName
		recentAppPackages.remove(packageName)
		recentAppPackages.addFirst(packageName)
		while (recentAppPackages.size > 8) recentAppPackages.removeLast()
	}

	private fun getHomePackage(): String? {
		val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
		return packageManager.resolveActivity(home, 0)?.activityInfo?.packageName
	}

	private fun getInputMethodPackage(): String? {
		return android.provider.Settings.Secure.getString(
			contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD
		)?.substringBefore('/')
	}

	// Switches to the app used before the current one; using it again switches back.
	private fun toggleLastApp() {
		// The current app may have been reached by stepping, which keeps the order: make it the newest.
		currentForegroundPackage?.let { if (recentAppPackages.remove(it)) recentAppPackages.addFirst(it) }
		for (target in recentAppPackages.toList()) {
			if (target != currentForegroundPackage && launchRecentApp(target, keepOrder = false)) return
		}
		performGlobalAction(GLOBAL_ACTION_RECENTS)
	}

	// Steps through the recent apps without reordering them, so stepping back and forth is stable.
	private fun stepRecentApp(older: Boolean) {
		val packages = recentAppPackages.toList()
		// Count from a launch that has not arrived yet, so quick repeated steps keep moving.
		val index = packages.indexOf(pendingCyclePackage ?: currentForegroundPackage)
		val targets = if (older) (index + 1 until packages.size) else (index - 1 downTo 0)
		for (i in targets) {
			if (launchRecentApp(packages[i], keepOrder = true)) return
		}
	}

	// Toggles between the two keyboards chosen in the settings, or cycles through all enabled ones.
	private fun switchKeyboard() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
		val enabled = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
			.enabledInputMethodList.map { it.id }
		val pair = listOf("keyboard_a", "keyboard_b").mapNotNull { prefs.getString(it, null) }
			.filter { it in enabled }.distinct()
		val choices = if (pair.size == 2) pair else enabled
		if (choices.size < 2) return
		val current = android.provider.Settings.Secure.getString(
			contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD
		)
		softKeyboardController.switchToInputMethod(choices[(choices.indexOf(current) + 1) % choices.size])
	}

	private fun launchRecentApp(target: String, keepOrder: Boolean): Boolean {
		val launchIntent = packageManager.getLaunchIntentForPackage(target) ?: return false
		launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
		return try {
			pendingCyclePackage = if (keepOrder) target else null
			startActivity(launchIntent)
			scheduleAutoHide()
			true
		} catch (_: Exception) {
			pendingCyclePackage = null
			false
		}
	}

	private fun isSystemNavBarVisible(): Boolean {
		return try {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				val insets = windowManager.currentWindowMetrics.windowInsets
				val type = android.view.WindowInsets.Type.navigationBars()
				// No navigation bar at all (for example while its host restarts) is not fullscreen.
				insets.isVisible(type) || insets.getInsetsIgnoringVisibility(type) == android.graphics.Insets.NONE
			} else {
				ViewCompat.getRootWindowInsets(overlayView ?: return true)
					?.isVisible(WindowInsetsCompat.Type.navigationBars()) ?: true
			}
		} catch (_: Exception) {
			true
		}
	}

	private fun handleKeyboardStateChange(isKeyboardVisible: Boolean) {
		// Before the early return: a rebuilt button may be out of step with an unchanged state.
		keyboardButton?.visibility = if (isKeyboardVisible) View.VISIBLE else View.INVISIBLE
		if (isKeyboardVisible == lastKeyboardState) return
		lastKeyboardState = isKeyboardVisible

		val autoHideInSettings = prefs.getBoolean("auto_hide_enabled", false)
		val hideOnKeyboard = prefs.getBoolean("hide_on_keyboard", true)

		if (isKeyboardVisible) {
			// Hide at once: the system bar takes over while typing, and waiting the auto-hide
			// delay here made every keyboard (and every keyboard switch) feel slow.
			if (hideOnKeyboard) {
				autoHideRunnable?.let { handler.removeCallbacks(it) }
				hideOverlay()
			}
		} else if (autoHideInSettings && !isHidden) {
			scheduleAutoHide()
		}
		// Without auto-hide, the safety net in reconcileWindowState() shows the bar again.
	}

	private fun scheduleTemporaryHide(delayMs: Long) {
		autoHideRunnable?.let { handler.removeCallbacks(it) }
		autoHideRunnable = Runnable { hideOverlay() }
		handler.postDelayed(autoHideRunnable!!, delayMs)
	}

	private fun checkIsKeyboardVisible(): Boolean {
		return try {
			val bounds = android.graphics.Rect()
			windows.any {
				it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD &&
					!bounds.also(it::getBoundsInScreen).isEmpty
			}
		} catch (e: Exception) {
			false
		}
	}

	override fun onConfigurationChanged(newConfig: Configuration) {
		super.onConfigurationChanged(newConfig)
		// Can arrive before onServiceConnected() has initialized the preferences.
		if (!::prefs.isInitialized) return
		handleDisplayChange(newConfig.orientation)
	}

	private fun handleDisplayChange(orientation: Int) {
		val rotation = getScreenRotation()
		if (orientation == currentOrientation && rotation == currentRotation) return
		currentOrientation = orientation
		currentRotation = rotation

		isRotating = true
		handler.removeCallbacks(rotationSettleRunnable)
		handler.postDelayed(rotationSettleRunnable, 500)

		updateOverlayLive()
		showRevealZone()
		runRotationAction()
	}

	private fun runRotationAction() {
		// While locked the overlay is gone; applyLockVisibility(true) runs the action on unlock.
		if (isLockHidden || overlayView == null || currentOrientation == actedOrientation) return
		actedOrientation = currentOrientation
		when (currentOrientation) {
			Configuration.ORIENTATION_LANDSCAPE -> executeAction("rotate_landscape", 40)
			Configuration.ORIENTATION_PORTRAIT -> executeAction("rotate_portrait", 40)
			else -> {}
		}
	}

	private fun showOverlay() {
		if (overlayView != null) return

		val view = LayoutInflater.from(this).inflate(R.layout.navigation_overlay, null, false)

		// Keep fullscreen/IME state synchronized with display inset changes.
		ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
			insetsDebounce?.let { handler.removeCallbacks(it) }
			insetsDebounce = Runnable { reconcileWindowState() }
			handler.postDelayed(insetsDebounce!!, 200)
			insets
		}

		var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
					WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
					WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
					WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

		// Attempt to fix Android12- not overlaying system navbar
		val params = WindowManager.LayoutParams(
			0, 0,
			WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
			flags,
			PixelFormat.TRANSLUCENT
		)

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			params.fitInsetsTypes = 0
			params.fitInsetsSides = 0
		}

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
			params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
		}

		try {
			windowManager.addView(view, params)
		} catch (e: Exception) {
			// Retried by reconcileWindowState() on the next window event.
			Log.w(TAG, "Could not add overlay", e)
			return
		}
		overlayView = view
		updateOverlayLive()
	}

	private fun getScreenRotation(): Int {
		return try {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				@Suppress("DEPRECATION")
				overlayView?.display?.rotation
					?: windowManager.defaultDisplay?.rotation
					?: android.view.Surface.ROTATION_0
			} else {
				@Suppress("DEPRECATION")
				windowManager.defaultDisplay.rotation
			}
		} catch (e: Exception) {
			android.view.Surface.ROTATION_0
		}
	}

	private fun isLandscapeInverted(): Boolean {
		return getScreenRotation() == android.view.Surface.ROTATION_270
	}

	private fun getColorPreference(colorKey: String, useMonetKey: String, defaultStatic: String): Int {
		val useMonet = prefs.getBoolean(useMonetKey, false)

		if (useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
			val monetTag = prefs.getString("${colorKey}_monet_tag", MonetColors.MONET_SURFACE)
			val monetColor = MonetColors.getColorFromTag(this, monetTag)
			if (monetColor != null) return monetColor
		}

		return prefs.getInt(colorKey, Color.parseColor(defaultStatic))
	}

	private fun getCurrentBackgroundColor(): Int {
		val isPowerSave = powerManager.isPowerSaveMode
		return if (isPowerSave) {
			getColorPreference("background_color_powersave", "use_monet_background_color_powersave", "#FFFF0100")
		} else {
			getColorPreference("background_color", "use_monet_background_color", "#CC000000")
		}
	}

	private fun getCurrentButtonColor(): Int {
		val isPowerSave = powerManager.isPowerSaveMode

		return if (isPowerSave) {
			getColorPreference("button_color_powersave", "use_monet_button_color_powersave", "#FFFFFFFF")
		} else {
			getColorPreference("button_color","use_monet_button_color","#FFFFFF")
		}
	}

	private fun resolvePosition(): String {
		val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
		return if (isLandscape) {
			// Same default as preferences_layout.xml.
			val pref = prefs.getString("nav_position_landscape", "right") ?: "right"
			when (pref) {
				"natural" -> if (isLandscapeInverted()) "left" else "right"
				"rotated" -> if (isLandscapeInverted()) "right" else "left"
				else -> pref // "bottom", "left", "right" used as-is
			}
		} else {
			prefs.getString("nav_position_portrait", "bottom") ?: "bottom"
		}
	}

	private fun getSystemNavBarThickness(position: String): Int {
		val fallback = dpToPx(prefs.getInt("nav_height", 60))
		if (!prefs.getBoolean("auto_nav_height", true)) return fallback

		return try {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				val insets = windowManager.currentWindowMetrics.windowInsets
					.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars())
				val thickness = maxOf(insets.left, insets.top, insets.right, insets.bottom)
				if (thickness > 0) thickness else fallback
			} else {
				val resourceName = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
					"navigation_bar_height_landscape" else "navigation_bar_height"
				val id = resources.getIdentifier(resourceName, "dimen", "android")
				if (id != 0) resources.getDimensionPixelSize(id) else fallback
			}
		} catch (_: Exception) {
			fallback
		}
	}

	private fun updateOverlayLive() {
// 		if (isLockHidden) return
		val view = overlayView ?: return
		val position = resolvePosition() // "bottom" | "left" | "right"

		// LinearLayout orientation of the inside the bar
		val isVerticalBar = position == "left" || position == "right"
		configureOverlayView(view)

		val params = view.layoutParams as WindowManager.LayoutParams
		val screenWidth = resources.displayMetrics.widthPixels
		val screenHeight = resources.displayMetrics.heightPixels
		val prefWidth = prefs.getInt("nav_width", screenWidth)
		val prefHeight = getSystemNavBarThickness(position)
		val offsetX = prefs.getInt("nav_offset_x", 0)
		val offsetY = prefs.getInt("nav_offset_y", 0)

		when (position) {
			"bottom" -> {
				params.width = minOf(prefWidth, screenWidth)
				params.height = prefHeight
				params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
			}
			"left" -> {
				params.width = prefHeight
				params.height = if (prefWidth >= screenHeight) WindowManager.LayoutParams.MATCH_PARENT
				else prefWidth
					params.gravity = Gravity.START or Gravity.CENTER_VERTICAL
			}
			"right" -> {
				params.width = prefHeight
				params.height = if (prefWidth >= screenHeight) WindowManager.LayoutParams.MATCH_PARENT
				else prefWidth
					params.gravity = Gravity.END or Gravity.CENTER_VERTICAL
			}
		}

		// Apply offsets: WindowManager uses x/y directly when gravity is set
		params.x = offsetX
		params.y = offsetY

		try {
			windowManager.updateViewLayout(view, params)
		} catch (e: Exception) {
			// The window is gone; drop it so reconcileWindowState() recreates it.
			Log.w(TAG, "Could not update overlay", e)
			removeOverlay()
			return
		}
		// Stop a running hide animation so its end action cannot hide the bar again.
		view.animate().cancel()
		isHiding = false
		isHidden = false
		// Re-evaluate fullscreen on the next event, so the bar hides again if still fullscreen.
		isFullscreenHidden = false
		isManuallyHidden = false
		// Treat an open keyboard as new, so the bar hides for it again after being forced visible.
		lastKeyboardState = false
		setRevealZoneTouchable(false)
		view.visibility = View.VISIBLE
		view.alpha = 1f
		view.translationX = 0f
		view.translationY = 0f

		if (prefs.getBoolean("auto_hide_enabled", false)) {
			scheduleAutoHide()
		}
	}

	private fun removeOverlay() {
		autoHideRunnable?.let { handler.removeCallbacks(it) }
		overlayView?.let {
			it.animate().cancel()
			try {
				windowManager.removeView(it)
			} catch (_: Exception) {}
			overlayView = null
		}
		setRevealZoneTouchable(false)
		isHiding = false
		isHidden = false
		isFullscreenHidden = false
		isManuallyHidden = false
	}

	private fun showRevealZone() {
		removeRevealZone()
		if (isLockHidden) return

		val position = resolvePosition() // "bottom" | "left" | "right"
		val isVerticalBar = position == "left" || position == "right"
		val thicknessPref = prefs.getInt("reveal_zone_thickness", 5)
		val zoneThickness = dpToPx(thicknessPref)

		val zone = FrameLayout(this).apply {
			setBackgroundColor(Color.TRANSPARENT)
			setOnTouchListener { _, event ->
				when (event.action) {
					MotionEvent.ACTION_DOWN -> {
						touchStartX = event.rawX
						touchStartY = event.rawY
						true
					}
					MotionEvent.ACTION_UP -> {
						val requireSlide = prefs.getBoolean("require_slide_gesture", true)
						val position = resolvePosition()

						val deltaX = event.rawX - touchStartX
						val deltaY = touchStartY - event.rawY

						val slideDistance = when (position) {
							"left" -> deltaX
							"right" -> -deltaX
							else -> deltaY
						}

						if (!requireSlide || slideDistance >= slideThreshold) {
							showOverlayAnimated()
							if (checkIsKeyboardVisible() && prefs.getBoolean("auto_hide_enabled", false)) {
								autoHideRunnable?.let { handler.removeCallbacks(it) }
								autoHideRunnable = Runnable { hideOverlay() }
								handler.postDelayed(autoHideRunnable!!, prefs.getInt("auto_hide_delay", 3000).toLong())
							}
						}
						true
					}
					else -> true
				}
			}
		}

		val params = WindowManager.LayoutParams(
			if (isVerticalBar) zoneThickness else WindowManager.LayoutParams.MATCH_PARENT,
				if (isVerticalBar) WindowManager.LayoutParams.MATCH_PARENT else zoneThickness,
					WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
					WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
						WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
					PixelFormat.TRANSLUCENT
		)

		// Same frame rules as the bar, so the zone sits at the screen edge where the bar was.
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			params.fitInsetsTypes = 0
			params.fitInsetsSides = 0
		}

		params.gravity = when (position) {
			"left" -> Gravity.START
			"right" -> Gravity.END
			else -> Gravity.BOTTOM
		}

		if (!isHidden) {
			params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
		}

		try {
			windowManager.addView(zone, params)
			revealZoneView = zone
		} catch (e: Exception) {
			Log.w(TAG, "Could not add reveal zone", e)
		}
	}

	private fun removeRevealZone() {
		revealZoneView?.let {
			try {
				windowManager.removeView(it)
			} catch (e: Exception) { /* Ignore if already removed to prevent crashes */ }
			revealZoneView = null
		}
	}

	private fun scheduleAutoHide() {
		if (!prefs.getBoolean("auto_hide_enabled", false)) {
			return
		}
		val delay = prefs.getInt("auto_hide_delay", 3000)
		autoHideRunnable?.let { handler.removeCallbacks(it) }
		autoHideRunnable = Runnable { hideOverlay() }
		handler.postDelayed(autoHideRunnable!!, delay.toLong())
	}

	private fun hideOverlay(manual: Boolean = false) {
		val view = overlayView ?: return
		if (manual) isManuallyHidden = true
		if (isHidden) return
		val position = resolvePosition()

		val tx = when (position) {
			"left" -> -view.width.toFloat()
			"right" -> view.width.toFloat()
			else -> 0f
		}
		val ty = when (position) {
			"bottom" -> view.height.toFloat()
			else -> 0f
		}

		isHiding = true
		view.animate()
			.translationX(tx)
			.translationY(ty)
			.alpha(0f)
			.setDuration(250)
			.withEndAction {
				// The overlay may have been recreated (lock/unlock) while animating.
				if (overlayView !== view) return@withEndAction
				isHiding = false
				view.visibility = View.GONE
				isHidden = true
				setRevealZoneTouchable(true)
			}
			.start()
	}

	private fun showOverlayAnimated() {
		val view = overlayView ?: return
		isManuallyHidden = false
		// A hide animation that is still running counts as hidden: cancel it and show again.
		if (!isHidden && !isHiding) return

		view.animate().cancel()
		isHiding = false
		view.visibility = View.VISIBLE
		view.animate()
			.translationY(0f)
			.translationX(0f)
			.alpha(1f)
			.setDuration(200)
			.start()

		isHidden = false
		// Re-evaluate fullscreen on the next event, so a bar revealed in fullscreen hides again.
		isFullscreenHidden = false
		setRevealZoneTouchable(false)

		if (prefs.getBoolean("auto_hide_enabled", false) && !checkIsKeyboardVisible()) {
			scheduleAutoHide()
		}
	}

	private fun setRevealZoneTouchable(touchable: Boolean) {
		val zone = revealZoneView ?: return
		val params = zone.layoutParams as? WindowManager.LayoutParams ?: return
		val notTouchable = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
		val flags = if (touchable) params.flags and notTouchable.inv() else params.flags or notTouchable
		if (flags == params.flags) return
		params.flags = flags
		try {
			windowManager.updateViewLayout(zone, params)
		} catch (e: Exception) {
			Log.w(TAG, "Could not update reveal zone", e)
		}
	}

	private fun updateOverlayBackground() {
		val view = overlayView ?: return
		val container = view.findViewById<LinearLayout>(R.id.navContainer)
		container.setBackgroundColor(getCurrentBackgroundColor())
	}

	private fun updateOverlayButtonColor() {
	val view = overlayView ?: return

	val backIcon = view.findViewById<ImageView>(R.id.backIcon)
	val homeIcon = view.findViewById<ImageView>(R.id.homeIcon)
	val recentIcon = view.findViewById<ImageView>(R.id.recentIcon)

	val buttonColor = getCurrentButtonColor()

		listOfNotNull(backIcon, homeIcon, recentIcon, keyboardButton as? ImageView).forEach {
			if (prefs.getBoolean("mask_custom_images", true)) {
				it.setColorFilter(buttonColor)
			} else {
				it.clearColorFilter()
			}
		}
	}

	private fun getOverrideAction(buttonType: String): String {
		return prefs.getString("override_$buttonType", "default") ?: "default"
	}

	private fun isButtonDisabled(buttonType: String): Boolean {
		return getOverrideAction(buttonType) == "none_and_disable"
	}

	private fun isButtonHidden(buttonType: String): Boolean {
		return getOverrideAction(buttonType) == "none_and_hide"
	}

	private fun resolveSinglePressAction(buttonType: String): String? {

		val override = getOverrideAction(buttonType)

		return when (override) {
			"default" -> buttonType
			"none" -> null
			"none_and_disable" -> null
			else -> override
		}
	}

	private fun executeActionDirect(actionString: String, hapticDuration: Long, buttonType: String) {
		if (actionString == "none") return

		if (prefs.getBoolean("enable_haptic", true)) {
			performHapticFeedback(hapticDuration)
		}

		if (actionString == "hide_navbar") {
			hideOverlay(manual = true)
			return
		}
		if (actionString == "show_navbar") {
			showOverlayAnimated()
			return
		}

		if (actionString == "custom_activity") {
			executeCustomActivity("override_$buttonType")
			return
		}

		when (actionString) {
			"cycle_recent_apps" -> { toggleLastApp(); return }
			"previous_app" -> { stepRecentApp(older = true); return }
			"next_app" -> { stepRecentApp(older = false); return }
			"switch_keyboard" -> { switchKeyboard(); return }
		}

		if (actionString == "gesture_swipe_up" || actionString == "gesture_swipe_down") {
			performSwipeGesture("override_$buttonType", if (actionString == "gesture_swipe_up") "up" else "down")
			return
		}

		val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
		when (actionString) {
			"volume_panel" -> {
				am.adjustVolume(AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
				scheduleAutoHide()
				return
			}
			"volume_up" -> {
				am.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
				scheduleAutoHide()
				return
			}
			"volume_down" -> {
				am.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
				scheduleAutoHide()
				return
			}
		}

		val actionId = getGlobalActionId(actionString)
		if (actionId != null) {
			performGlobalAction(actionId)
			scheduleAutoHide()
		}
	}

	// The size for all icons times the size for this button, both in percent.
	private fun applyIconScale(icon: ImageView, type: String) {
		val scale = prefs.getInt("icon_scale", 100) / 100f * prefs.getInt("${type}_icon_scale", 100) / 100f
		icon.scaleX = scale
		icon.scaleY = scale
	}

	// Puts a keyboard switch button in the free space after the last button, like the system bar. Two equal
	// spacers keep the three main buttons centered. It only shows while a keyboard is open.
	private fun addKeyboardButton(container: LinearLayout, isVerticalBar: Boolean, padding: Int, color: Int) {
		fun weighted(view: View, weight: Float) = view.apply {
			layoutParams = if (isVerticalBar) LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, weight)
				else LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight)
		}
		// A square as thick as the bar, so the icon matches the size of the main button icons.
		val size = getSystemNavBarThickness(resolvePosition())
		val button = ImageView(this).apply {
			applyIconScale(this, "keyboard")
			val custom = prefs.getString("keyboard_image_path", null)?.let { decodeButtonImage(it) }
			if (custom != null) setImageBitmap(custom)
			else setImageResource(keyboardIconRes(prefs.getString("keyboard_button_icon", null)))
			scaleType = ImageView.ScaleType.FIT_CENTER
			setPadding(padding, padding, padding, padding)
			if (prefs.getBoolean("mask_custom_images", true)) setColorFilter(color) else clearColorFilter()
			setBackgroundResource(R.drawable.ripple_borderless)
			contentDescription = getString(R.string.keyboard_button_description)
			visibility = if (checkIsKeyboardVisible()) View.VISIBLE else View.INVISIBLE
			setOnClickListener { executeActionDirect("switch_keyboard", 50, "keyboard") }
		}
		// Within the free space, the position (0 to 100) splits the room before and after the button.
		// Below 0 it moves past the free space toward the last button, by up to its own size.
		val setting = prefs.getInt("keyboard_button_position", 50).coerceIn(-100, 100)
		val position = setting.coerceAtLeast(0).toFloat()
		val end = weighted(LinearLayout(this), 1f) as LinearLayout
		val shift = minOf(setting, 0) / 100f * size
		val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
		if (isVerticalBar) end.translationY = shift else end.translationX = if (rtl) -shift else shift
		end.orientation = if (isVerticalBar) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
		end.addView(weighted(View(this), position))
		end.addView(button, if (isVerticalBar) LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, size)
			else LinearLayout.LayoutParams(size, LinearLayout.LayoutParams.MATCH_PARENT))
		end.addView(weighted(View(this), 100f - position))
		container.addView(weighted(View(this), 1f), 0)
		container.addView(end)
		keyboardButton = button
	}

	private fun handleBarSwipe(direction: String) {
		if (!prefs.getBoolean("enable_bar_swipe", false)) return
		// "left" -> "bar_swipe_left" | "right" -> "bar_swipe_right"
		executeAction("bar_swipe_$direction", 55)
	}

	private fun configureOverlayView(view: View) {
		val container = view.findViewById<SwipeInterceptLayout>(R.id.navContainer)
		val backButton = view.findViewById<FrameLayout>(R.id.backButton)
		val homeButton = view.findViewById<FrameLayout>(R.id.homeButton)
		val recentButton = view.findViewById<FrameLayout>(R.id.recentButton)

		val backIcon = view.findViewById<ImageView>(R.id.backIcon)
		val homeIcon = view.findViewById<ImageView>(R.id.homeIcon)
		val recentIcon = view.findViewById<ImageView>(R.id.recentIcon)

		val bgColor = getCurrentBackgroundColor()
		val buttonColor = getCurrentButtonColor()
// 		val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE
		val position = resolvePosition()
		val isVerticalBar = position == "left" || position == "right"
		val shouldSwap = prefs.getBoolean("swap_back_recent", false) xor (prefs.getBoolean("swap_landscape", false) && isVerticalBar)
		val separation = dpToPx(prefs.getInt("icon_separation", 10))
		val hitboxSize = dpToPx(prefs.getInt("button_hitbox_size", 100))

		container.isClickable = true
		container.isFocusable = true
		container.setBackgroundColor(bgColor)
			container.orientation = if (position == "left" || position == "right") LinearLayout.VERTICAL
				else LinearLayout.HORIZONTAL
		container.gravity = Gravity.CENTER

		val iconPadding = dpToPx(prefs.getInt("button_padding", 10))
		mapOf("back" to backIcon, "home" to homeIcon, "recent" to recentIcon).forEach { (type, it) ->
			it.setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
			if (prefs.getBoolean("mask_custom_images", true)) it.setColorFilter(buttonColor) else it.clearColorFilter()
			applyIconScale(it, type)
		}

		loadCustomImages(backIcon, homeIcon, recentIcon)

		container.removeAllViews()
		val order = if (shouldSwap) listOf(recentButton, homeButton, backButton) else listOf(backButton, homeButton, recentButton)

		order.forEachIndexed { index, frame ->
			val lp = LinearLayout.LayoutParams(
				if (isVerticalBar) LinearLayout.LayoutParams.MATCH_PARENT else hitboxSize,
				if (isVerticalBar) hitboxSize else LinearLayout.LayoutParams.MATCH_PARENT,
				0f
			)

			if (index < order.size - 1) {
				if (isVerticalBar) lp.bottomMargin = separation else lp.marginEnd = separation
			}

			frame.layoutParams = lp
			container.addView(frame)
		}

		keyboardButton = null
		if (prefs.getBoolean("show_keyboard_button", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			addKeyboardButton(container, isVerticalBar, iconPadding, buttonColor)
		}

		val buttonMap = mapOf("back" to backButton, "home" to homeButton, "recent" to recentButton)

		buttonMap.forEach { (type, frame) ->

			val override = getOverrideAction(type)
			val icon = when (type) {
				"back" -> backIcon
				"home" -> homeIcon
				else -> recentIcon
			}

			when (override) {
				"none_and_hide" -> {
					frame.visibility = View.GONE
					frame.isClickable = false
					frame.isLongClickable = false
					frame.setOnTouchListener(null)
					return@forEach
				}

				"none_and_disable" -> {
					frame.visibility = View.VISIBLE
					frame.isClickable = false
					frame.isLongClickable = false
					frame.setOnTouchListener(null)
					icon.visibility = View.INVISIBLE
					frame.alpha = 0f
					return@forEach
				}

				else -> {
					frame.visibility = View.VISIBLE
					frame.isClickable = true
					frame.isLongClickable = true
					icon.visibility = View.VISIBLE
					frame.alpha = 1f
				}
			}

			var startX = 0f
			var startY = 0f
			var slideTriggered = false

			frame.setOnTouchListener { _, event ->

				if (isButtonDisabled(type) || isButtonHidden(type))
					return@setOnTouchListener true

				when (event.action) {

					MotionEvent.ACTION_DOWN -> {
						startX = event.rawX
						startY = event.rawY
						slideTriggered = false
						false
					}

					MotionEvent.ACTION_MOVE -> {
						if (slideTriggered) return@setOnTouchListener true
						if (prefs.getBoolean("enable_slide_actions", true)) {
							// Slide away from the screen edge the bar is attached to.
							val distance = when (position) {
								"left" -> event.rawX - startX
								"right" -> startX - event.rawX
								else -> startY - event.rawY
							}
							if (distance > dpToPx(prefs.getInt("slide_action_threshold", 50))) {
								slideTriggered = true
								// The slide replaces the tap and the long press of this touch.
								frame.cancelLongPress()
								frame.isPressed = false
								handleSlideAction(type)
								return@setOnTouchListener true
							}
						}
						false
					}

					// Consume the release of a slide so it does not also click.
					MotionEvent.ACTION_UP -> slideTriggered

					else -> false
				}
			}

			// Single Press Actions
			frame.setOnClickListener {
				if (isButtonDisabled(type)) return@setOnClickListener
				updateOverlayBackground()
				updateOverlayButtonColor()

				val action = resolveSinglePressAction(type) ?: return@setOnClickListener
				executeActionDirect(action, 50, type)
			}

			// Long Press Actions
			frame.setOnLongClickListener {
				handleLongPress(type)
				true
			}
		}

		// Full-bar horizontal swipe detection via SwipeInterceptLayout
		// onInterceptTouchEvent steals the gesture before children can fire click/longclick
		// Only steal touches from the buttons when a swipe would actually do something.
		val swipeActions = listOf("bar_swipe_left", "bar_swipe_right").map { prefs.getString(it, "none") }
		if (prefs.getBoolean("enable_bar_swipe", false) && swipeActions.any { isKnownAction(it) }) {
			container.swipeThreshold = dpToPx(prefs.getInt("bar_swipe_threshold", 40)).toFloat()
			// Along a vertical bar, up counts as "left" and down as "right".
			container.onSwipe = { forward ->
				val requireVisible = prefs.getBoolean("bar_swipe_require_visible", true)
				if (!requireVisible || !isHidden) handleBarSwipe(if (forward) "right" else "left")
			}
		} else {
			container.onSwipe = null
			container.swipeThreshold = Float.MAX_VALUE
		}
	}

	private fun isKnownAction(action: String?): Boolean =
		action != null && action != "none" && action in resources.getStringArray(R.array.long_press_values)

	private fun getGlobalActionId(action: String?): Int? {
		if (action == null || action == "none") return null

		return when (action) {
			"back" -> GLOBAL_ACTION_BACK
			"home" -> GLOBAL_ACTION_HOME
			"recents" -> GLOBAL_ACTION_RECENTS
			"recent" -> GLOBAL_ACTION_RECENTS 
			"notifications" -> GLOBAL_ACTION_NOTIFICATIONS
			"quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
			"power_menu" -> GLOBAL_ACTION_POWER_DIALOG
			"split_screen" -> GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
			// Android 9+
			"lock_screen" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_LOCK_SCREEN else null
			"screenshot" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else null
			// Android 12+
			"all_apps" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 14 else null
			// Android 15+
			"media_play_pause" -> if (Build.VERSION.SDK_INT >= 35) 22 else null
			"system_menu" -> if (Build.VERSION.SDK_INT >= 35) 21 else null
			// Other
			"volume_panel" -> -1 // Sentinel: not a real global action
			else -> null
		}
	}

	private fun executeCustomActivity(prefKey: String) {
		val componentString = prefs.getString("${prefKey}_custom_target", null)
		if (componentString == null) {
			Toast.makeText(this, R.string.toast_custom_activity_missing, Toast.LENGTH_SHORT).show()
			return
		}

		try {
			val intent = if (componentString.contains("/")) {
				val parts = componentString.split("/")
				Intent().setClassName(parts[0], parts[1])
			} else {
				// manual string/package name
				packageManager.getLaunchIntentForPackage(componentString) ?: Intent(componentString)
			}

			intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
				val options = android.app.ActivityOptions.makeBasic()
				options.setPendingIntentBackgroundActivityStartMode(
					android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
				)
				startActivity(intent, options.toBundle())
			} else {
				startActivity(intent)
			}
		} catch (e: Exception) {
			Log.w(TAG, "Could not launch custom activity", e)
			Toast.makeText(this, getString(R.string.toast_custom_activity_failed, componentString), Toast.LENGTH_SHORT).show()
		}
	}

	private fun executeAction(prefKey: String, hapticDuration: Long) {
		val actionString = prefs.getString(prefKey, "none") ?: "none"

		if (actionString == "none") return

		if (prefs.getBoolean("enable_haptic", true)) {
			performHapticFeedback(hapticDuration)
		}

		when (actionString) {
			"hide_navbar" -> { hideOverlay(manual = true); return }
			"show_navbar" -> { showOverlayAnimated(); return }
			"custom_activity" -> { executeCustomActivity(prefKey); return }
			"cycle_recent_apps" -> { toggleLastApp(); return }
			"previous_app" -> { stepRecentApp(older = true); return }
			"next_app" -> { stepRecentApp(older = false); return }
			"switch_keyboard" -> { switchKeyboard(); return }
			"gesture_swipe_up" -> { performSwipeGesture(prefKey, "up"); return }
			"gesture_swipe_down" -> { performSwipeGesture(prefKey, "down"); return }
			"volume_panel" -> {
				val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
				am.adjustVolume(AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
				scheduleAutoHide()
				return
			}
			"volume_up" -> {
				val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
				am.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
				scheduleAutoHide()
				return
			}
			"volume_down" -> {
				val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
				am.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
				scheduleAutoHide()
				return
			}
		}

		val actionId = getGlobalActionId(actionString)
		if (actionId != null) {
			performGlobalAction(actionId)
			scheduleAutoHide()
		}
	}

	private fun handleLongPress(buttonType: String) {
		if (isButtonDisabled(buttonType)) return
		if (isButtonHidden(buttonType)) return
		if (!prefs.getBoolean("enable_long_press", true)) return
		executeAction("long_press_$buttonType", 70)
	}

	private fun handleSlideAction(buttonType: String) {
		if (!prefs.getBoolean("enable_slide_actions", true)) return
		executeAction("slide_$buttonType", 60)
	}

	private fun loadCustomImages(back: ImageView, home: ImageView, recent: ImageView) {
		fun load(icon: ImageView, key: String, defaultRes: Int) {
			val bitmap = prefs.getString(key, null)?.let { decodeButtonImage(it) }
			if (bitmap != null) icon.setImageBitmap(bitmap) else icon.setImageResource(defaultRes)
		}
		load(back, "back_image_path", R.drawable.ic_back)
		load(home, "home_image_path", R.drawable.ic_home)
		load(recent, "recent_image_path", R.drawable.ic_recent)
	}

	// Decoded button images by path, so updates do not decode the files again.
	private val imageCache = HashMap<String, Pair<String, android.graphics.Bitmap>>()

	private fun decodeButtonImage(path: String): android.graphics.Bitmap? {
		val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
		BitmapFactory.decodeFile(path, bounds)
		if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

		// Downsample large pictures to about the button size instead of decoding them in full.
		val target = dpToPx(prefs.getInt("button_hitbox_size", 100)).coerceAtLeast(1)
		var sample = 1
		while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) sample *= 2

		val signature = "${java.io.File(path).lastModified()}/$sample"
		imageCache[path]?.let { if (it.first == signature) return it.second }
		val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
			?: return null
		imageCache[path] = signature to bitmap
		return bitmap
	}

	// Coalesces a burst of changes (for example an import) into one update.
	private var revealZoneDirty = false
	private val applyPreferencesRunnable = Runnable {
		if (revealZoneDirty) {
			revealZoneDirty = false
			showRevealZone()
		}
		updateOverlayLive()
	}

	override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
		when (key) {
			RESTART_REQUEST_KEY -> {
				handler.post { restartOverlay() }
				return
			}
			"auto_hide_enabled", "require_slide_gesture", "hide_on_keyboard", "reveal_zone_thickness" ->
				revealZoneDirty = true
		}
		handler.removeCallbacks(applyPreferencesRunnable)
		handler.post(applyPreferencesRunnable)
	}

	// Recreates the overlay windows in place, without killing the process.
	private fun restartOverlay() {
		removeOverlay()
		removeRevealZone()
		applyLockVisibility(powerManager.isInteractive && !keyguardManager.isKeyguardLocked)
	}

	private fun createNotificationChannel() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			val chan = NotificationChannel(CHANNEL_ID, "Nav Overlay", NotificationManager.IMPORTANCE_LOW)
			getSystemService(NotificationManager::class.java).createNotificationChannel(chan)
		}
	}

	private fun createNotification(): Notification {
		return NotificationCompat.Builder(this, CHANNEL_ID)
			.setContentTitle(getString(R.string.navigation_active))
			.setSmallIcon(R.drawable.ic_navigation)
			.build()
	}

	private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()


	private fun performSwipeGesture(prefKey: String, direction: String) {
		val forceDp = prefs.getInt("${prefKey}_swipe_force", 40)
		val distancePx = dpToPx(forceDp).toFloat()
		val metrics = resources.displayMetrics
		val centerX = metrics.widthPixels / 2f
		val centerY = metrics.heightPixels / 2f

		val startY = if (direction == "up") centerY + distancePx / 2 else centerY - distancePx / 2
		val endY = if (direction == "up") centerY - distancePx / 2 else centerY + distancePx / 2

		val path = android.graphics.Path().apply {
			moveTo(centerX, startY)
			lineTo(centerX, endY)
		}

		val gesture = android.accessibilityservice.GestureDescription.Builder()
		.addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 300))
		.build()

		dispatchGesture(gesture, null, null)
	}
}