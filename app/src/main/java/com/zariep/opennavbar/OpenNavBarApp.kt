package com.zariep.opennavbar

import android.app.Application
import android.os.Build
import com.google.android.material.color.DynamicColors

class OpenNavBarApp : Application() {
	override fun onCreate() {
		super.onCreate()
		// Apply dynamic colors when supported on Android 12 and later.
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
			DynamicColors.applyToActivitiesIfAvailable(this)
		}
	}
}