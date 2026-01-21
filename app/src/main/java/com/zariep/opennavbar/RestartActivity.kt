package com.zariep.opennavbar

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class RestartActivity : AppCompatActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		System.exit(0)
	}
}
