package com.zariep.opennavbar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.zariep.opennavbar.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

	private lateinit var binding: ActivityMainBinding

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		if (intent?.action == Intent.ACTION_APPLICATION_PREFERENCES) {
			startActivity(Intent(this, SettingsActivity::class.java))
			finish()
			return
		}

		val prefs = PreferenceManager.getDefaultSharedPreferences(this)
		when (prefs.getString("theme_mode", "system")) {
			"light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
			"dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
			else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
		}

		binding = ActivityMainBinding.inflate(layoutInflater)
		setContentView(binding.root)
		setupUI()
		checkServiceStatus()
	}

	private fun setupUI() {
		binding.settingsButton.setOnClickListener {
			startActivity(Intent(this, SettingsActivity::class.java))
		}
		binding.enableServiceButton.setOnClickListener { openAccessibilitySettings() }
		binding.appInfoButton.setOnClickListener { openAppInfo() }
	}

	private fun checkServiceStatus() {
		val enabled = isAccessibilityServiceEnabled()
		binding.accessibilityStatus.text = if (enabled) {
			getString(R.string.status_active)
		} else {
			getString(R.string.status_required)
		}
		binding.enableServiceButton.isEnabled = !enabled
		binding.statusText.text = if (enabled) {
			getString(R.string.status_operational)
		} else {
			getString(R.string.status_config_required)
		}
		binding.statusText.alpha = if (enabled) 1.0f else 0.6f
	}

	private fun openAppInfo() {
		try {
			startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
				data = Uri.parse("package:$packageName")
				flags = Intent.FLAG_ACTIVITY_NEW_TASK
			})
		} catch (_: Exception) {
			try {
				startActivity(Intent(Settings.ACTION_SETTINGS))
			} catch (_: Exception) {
				Toast.makeText(this, getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
			}
		}
	}

	private fun openAccessibilitySettings() {
		try {
			startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
			Toast.makeText(
				this,
				getString(R.string.msg_accessibility_hint),
				Toast.LENGTH_LONG
			).show()
		} catch (_: Exception) {
			Toast.makeText(this, getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
		}
	}

	private fun isAccessibilityServiceEnabled(): Boolean {
		val manager = getSystemService(ACCESSIBILITY_SERVICE) as
			android.view.accessibility.AccessibilityManager
		val expected = android.content.ComponentName(this, NavigationOverlayService::class.java)

		return manager.getEnabledAccessibilityServiceList(
			android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
		).any { service ->
			android.content.ComponentName(
				service.resolveInfo.serviceInfo.packageName,
				service.resolveInfo.serviceInfo.name
			) == expected
		}
	}

	override fun onResume() {
		super.onResume()
		checkServiceStatus()
	}
}
