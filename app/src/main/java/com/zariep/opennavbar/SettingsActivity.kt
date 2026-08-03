package com.zariep.opennavbar

import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.google.android.material.color.MaterialColors

class SettingsActivity : AppCompatActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		// Force the background only on Android 7-11 to support freeform window mode.
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
			window.setBackgroundDrawableResource(R.color.window_background)
		}

		setContentView(R.layout.activity_settings)

		val toolbar = findViewById<Toolbar>(R.id.settings_toolbar)
		setSupportActionBar(toolbar)

		val onPrimaryColor = MaterialColors.getColor(toolbar, com.google.android.material.R.attr.colorOnPrimary)
		supportActionBar?.setDisplayHomeAsUpEnabled(true)
		toolbar.navigationIcon?.setTint(onPrimaryColor)
		toolbar.setNavigationOnClickListener { finish() }

		val viewPager = findViewById<ViewPager2>(R.id.settings_viewpager)
		val tabLayout = findViewById<TabLayout>(R.id.settings_tabs)

		viewPager.adapter = SettingsPagerAdapter(this)

		TabLayoutMediator(tabLayout, viewPager) { tab, position ->
			tab.text = when (position) {
				0 -> getString(R.string.tab_appearance)
				1 -> getString(R.string.tab_dimensions)
				2 -> getString(R.string.tab_actions)
				else -> null
			}
		}.attach()
	}

	private inner class SettingsPagerAdapter(activity: AppCompatActivity) : FragmentStateAdapter(activity) {
		override fun getItemCount(): Int = 3

		override fun createFragment(position: Int): androidx.fragment.app.Fragment {
			return when (position) {
				0 -> AppearanceSettingsFragment()
				1 -> LayoutSettingsFragment()
				2 -> ActionSettingsFragment()
				else -> AppearanceSettingsFragment()
			}
		}
	}
}