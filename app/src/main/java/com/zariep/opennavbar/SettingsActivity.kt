package com.zariep.opennavbar

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

class SettingsActivity : AppCompatActivity() {

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_settings)

		val toolbar = findViewById<Toolbar>(R.id.settings_toolbar)
		setSupportActionBar(toolbar)

		supportActionBar?.title = "OpenNavBar Settings"

		supportActionBar?.setDisplayHomeAsUpEnabled(true)
		toolbar.setNavigationOnClickListener { finish() }

		if (savedInstanceState == null) {
			supportFragmentManager.beginTransaction()
				.replace(R.id.settings_container, SettingsFragment())
				.commit()
		}
	}
}