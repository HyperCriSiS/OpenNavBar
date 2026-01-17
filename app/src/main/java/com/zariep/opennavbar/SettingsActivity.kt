package com.zariep.opennavbar

import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

class SettingsActivity : AppCompatActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		// Only force background on Android 7-11 for freeform mode fix
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
			window.setBackgroundDrawableResource(R.color.window_background)
		}

		setContentView(R.layout.activity_settings)

		val toolbar = findViewById<Toolbar>(R.id.settings_toolbar)
		setSupportActionBar(toolbar)

		val onPrimaryColor = com.google.android.material.color.MaterialColors
			.getColor(toolbar, com.google.android.material.R.attr.colorOnPrimary)

		supportActionBar?.setDisplayHomeAsUpEnabled(true)
		toolbar.navigationIcon?.setTint(onPrimaryColor)
		toolbar.overflowIcon?.setTint(onPrimaryColor)
		toolbar.setNavigationOnClickListener { finish() }

		if (savedInstanceState == null) {
			supportFragmentManager.beginTransaction()
				.replace(R.id.settings_container, SettingsFragment())
				.commit()
		}
	}
}