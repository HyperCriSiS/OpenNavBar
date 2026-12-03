package com.zariep.opennavbar

import android.app.Application
import android.os.Build
import android.util.Log
import androidx.preference.PreferenceManager
import com.google.android.material.color.DynamicColors

class OpenNavBarApp : Application() {
	override fun onCreate() {
		super.onCreate()
		applyDefaultPreferences()
		// Apply dynamic colors if available (Android 12+)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
			DynamicColors.applyToActivitiesIfAvailable(this)
		}
	}

	// Stores the XML defaults for unset keys, so the service behaves the same before and after
	// a settings screen was first opened. The service and the settings share this process.
	private fun applyDefaultPreferences() {
		// The layout XML is left out: attaching its seek bars would clamp nav_width (set by the
		// service from the screen width) to the slider range on every start.
		try {
			listOf(R.xml.preferences_actions, R.xml.preferences_appearance).forEach {
				PreferenceManager.setDefaultValues(this, it, true)
			}
		} catch (e: Exception) {
			Log.w("OpenNavBar", "Could not apply default preferences", e)
		}
	}
}