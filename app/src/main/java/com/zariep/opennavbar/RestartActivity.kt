package com.zariep.opennavbar

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.preference.PreferenceManager

// Asks the running service to recreate its windows. Killing the process instead would leave
// no bar until Android rebinds the service, with a longer delay after each restart.
fun requestOverlayRestart(context: Context) {
	PreferenceManager.getDefaultSharedPreferences(context).edit()
		.putLong(NavigationOverlayService.RESTART_REQUEST_KEY, System.currentTimeMillis())
		.apply()
}

class RestartActivity : Activity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		requestOverlayRestart(this)
		finish()
	}
}
