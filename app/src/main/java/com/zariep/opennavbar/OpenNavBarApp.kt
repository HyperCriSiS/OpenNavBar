package com.zariep.opennavbar

import android.app.Application
import android.os.Build
import com.google.android.material.color.DynamicColors

class OpenNavBarApp : Application() {
	override fun onCreate() {
		super.onCreate()
		// Apply dynamic colors if available (Android 12+)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
			DynamicColors.applyToActivitiesIfAvailable(this)
		}
	}
}