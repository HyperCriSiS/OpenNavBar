package com.zariep.opennavbar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.zariep.opennavbar.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

	private lateinit var binding: ActivityMainBinding

	private val overlayPermissionLauncher = registerForActivityResult(
		ActivityResultContracts.StartActivityForResult()
	) {
		checkPermissions()
	}

	private val notificationPermissionLauncher = registerForActivityResult(
		ActivityResultContracts.RequestPermission()
	) { granted ->
		if (granted) {
			checkPermissions()
		}
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		if (intent?.action == Intent.ACTION_APPLICATION_PREFERENCES) {
			startActivity(Intent(this, SettingsActivity::class.java))
			finish()
			return
		}

		// Apply theme based on preferences
		val prefs = PreferenceManager.getDefaultSharedPreferences(this)
		val themeMode = prefs.getString("theme_mode", "system")
		when (themeMode) {
			"light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
			"dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
			else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
		}

		binding = ActivityMainBinding.inflate(layoutInflater)
		setContentView(binding.root)

		setupUI()
		checkPermissions()
	}

	private fun setupUI() {
		binding.settingsButton.setOnClickListener {
			startActivity(Intent(this, SettingsActivity::class.java))
		}

		binding.enableServiceButton.setOnClickListener {
			openAccessibilitySettings()
		}

		binding.grantOverlayButton.setOnClickListener {
			requestOverlayPermission()
		}

		binding.grantNotificationButton.setOnClickListener {
			requestNotificationPermission()
		}

		binding.appInfoButton.setOnClickListener {
			openAppInfo()
		}
	}

	private fun openAppInfo() {
		try {
			val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
				data = Uri.parse("package:$packageName")
				flags = Intent.FLAG_ACTIVITY_NEW_TASK
			}
			startActivity(intent)
		} catch (e: Exception) {
			// Fallback for devices where the above doesn't work
			try {
				val intent = Intent(Settings.ACTION_SETTINGS)
				startActivity(intent)
			} catch (e2: Exception) {
				Toast.makeText(
					this,
					getString(R.string.error_open_settings),
					Toast.LENGTH_SHORT
				).show()
			}
		}
	}

	private fun checkPermissions() {
		val hasOverlay = Settings.canDrawOverlays(this)
		val hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
		} else true
		val hasAccessibility = isAccessibilityServiceEnabled()

		fun formatStatus(granted: Boolean) = if (granted) {
			getString(R.string.status_active)
		} else {
			getString(R.string.status_required)
		}

		binding.overlayStatus.text = formatStatus(hasOverlay)
		binding.notificationStatus.text = formatStatus(hasNotification)
		binding.accessibilityStatus.text = formatStatus(hasAccessibility)

		binding.grantOverlayButton.isEnabled = !hasOverlay
		binding.grantNotificationButton.isEnabled = !hasNotification
		binding.enableServiceButton.isEnabled = !hasAccessibility

		if (hasOverlay && hasNotification && hasAccessibility) {
			binding.statusText.text = getString(R.string.status_operational)
			binding.statusText.alpha = 1.0f
		} else {
			binding.statusText.text = getString(R.string.status_config_required)
			binding.statusText.alpha = 0.6f
		}
	}

	private fun requestOverlayPermission() {
		if (!Settings.canDrawOverlays(this)) {
			val intent = Intent(
				Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
				Uri.parse("package:$packageName")
			)
			overlayPermissionLauncher.launch(intent)
		}
	}

	private fun requestNotificationPermission() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
		}
	}

	private fun openAccessibilitySettings() {
		try {
			val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
			startActivity(intent)
			Toast.makeText(
				this,
				getString(R.string.msg_accessibility_hint),
				Toast.LENGTH_LONG
			).show()
		} catch (e: Exception) {
			Toast.makeText(this, getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
		}
	}

	private fun isAccessibilityServiceEnabled(): Boolean {
		val accessibilityManager =
			getSystemService(ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager

		val enabledServices =
			accessibilityManager.getEnabledAccessibilityServiceList(
				android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
			)

		val expectedComponentName = android.content.ComponentName(
			this,
			NavigationOverlayService::class.java
		)

		for (service in enabledServices) {
			val enabledComponentName = android.content.ComponentName(
				service.resolveInfo.serviceInfo.packageName,
				service.resolveInfo.serviceInfo.name
			)

			if (enabledComponentName == expectedComponentName) {
				return true
			}
		}

		return false
	}

	override fun onResume() {
		super.onResume()
		checkPermissions()
	}
}