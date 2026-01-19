package com.zariep.opennavbar

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SeekBarPreference
import java.io.File
import java.io.FileOutputStream

class SettingsFragment : PreferenceFragmentCompat(), SharedPreferences.OnSharedPreferenceChangeListener {

	private var currentImageButton: String? = null

	private val imagePickerLauncher = registerForActivityResult(
		ActivityResultContracts.StartActivityForResult()
	) { result ->
		if (result.resultCode == Activity.RESULT_OK) {
			result.data?.data?.let { uri ->
				saveImageToInternalStorage(uri, currentImageButton)
			}
		}
	}

	private fun getMinApiForAction(action: String): Int {
		return when (action) {
			// Android 9+
			"lock_screen", "screenshot" -> 28
			// Android 12+
			"all_apps" -> 31
			// Android 15+
			"media_play_pause", "system_menu" -> 35
			else -> 1
		}
	}

	private fun filterActionsByApiLevel(listPreference: ListPreference, apiLevel: Int) {
		val entries = resources.getStringArray(R.array.long_press_actions).toMutableList()
		val values = resources.getStringArray(R.array.long_press_values).toMutableList()

		val itemsToRemove = mutableListOf<Int>()

		values.forEachIndexed { index, value ->
			val minApiRequired = getMinApiForAction(value)
			if (apiLevel < minApiRequired) {
				itemsToRemove.add(index)
			}
		}

		itemsToRemove.sortedDescending().forEach { index ->
			entries.removeAt(index)
			values.removeAt(index)
		}

		listPreference.entries = entries.toTypedArray()
		listPreference.entryValues = values.toTypedArray()
	}

	private fun removeIncompatiblePreferences() {
		val currentApiLevel = android.os.Build.VERSION.SDK_INT

		// Get all action preferences that need filtering
		val actionPreferences = listOf(
			"long_press_back",
			"long_press_home",
			"long_press_recent",
			"slide_back",
			"slide_home",
			"slide_recent"
		)

		actionPreferences.forEach { prefKey ->
			findPreference<ListPreference>(prefKey)?.let { listPref ->
				filterActionsByApiLevel(listPref, currentApiLevel)
			}
		}
	}

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		setPreferencesFromResource(R.xml.preferences, rootKey)

		removeIncompatiblePreferences()

		findPreference<Preference>("pick_back_image")?.setOnPreferenceClickListener {
			showImageActionDialog("back")
			true
		}

		findPreference<Preference>("pick_home_image")?.setOnPreferenceClickListener {
			showImageActionDialog("home")
			true
		}

		findPreference<Preference>("pick_recent_image")?.setOnPreferenceClickListener {
			showImageActionDialog("recent")
			true
		}

		findPreference<Preference>("background_color")?.setOnPreferenceClickListener {
			showColorPicker("background_color", "Background Color")
			true
		}

		findPreference<Preference>("button_color")?.setOnPreferenceClickListener {
			showColorPicker("button_color", "Button Color")
			true
		}

		updateSummaries()
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		setupToolbarMenu()
	}

	private fun setupToolbarMenu() {
		requireActivity().addMenuProvider(object : MenuProvider {
			override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
				menuInflater.inflate(R.menu.settings_menu, menu)
			}

			override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
				return when (menuItem.itemId) {
					R.id.action_full_restart -> {
						performFullRestart()
						true
					}
					R.id.action_help -> {
						showHelp()
						true
					}
					R.id.action_about -> {
						showAbout()
						true
					}
					else -> false
				}
			}
		}, viewLifecycleOwner, Lifecycle.State.RESUMED)
	}

	private fun showImageActionDialog(buttonType: String) {
		val options = arrayOf("Choose new image", "Restore default")

		AlertDialog.Builder(requireContext())
			.setTitle(
				"${buttonType.replaceFirstChar {
					if (it.isLowerCase()) it.titlecase() else it.toString()
				}} Button Image"
			)

			.setItems(options) { _, which ->
				when (which) {
					0 -> {
						currentImageButton = buttonType
						pickImage()
					}
					1 -> resetImage(buttonType)
				}
			}
			.show()
	}

	private fun pickImage() {
		val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
		imagePickerLauncher.launch(intent)
	}

	private fun saveImageToInternalStorage(uri: Uri, buttonType: String?) {
		try {
			val inputStream = requireContext().contentResolver.openInputStream(uri)
			val file = File(requireContext().filesDir, "${buttonType}_button.png")
			val outputStream = FileOutputStream(file)

			inputStream?.copyTo(outputStream)
			inputStream?.close()
			outputStream.close()

			preferenceManager.sharedPreferences?.edit()
				?.putString("${buttonType}_image_path", file.absolutePath)
				?.apply()

			updateSummaries()
		} catch (e: Exception) {
			e.printStackTrace()
		}
	}

	private fun resetImage(buttonType: String) {
		val file = File(requireContext().filesDir, "${buttonType}_button.png")
		if (file.exists()) {
			file.delete()
		}

		preferenceManager.sharedPreferences?.edit()
			?.remove("${buttonType}_image_path")
			?.apply()

		updateSummaries()
	}

	private fun showColorPicker(key: String, title: String) {
		val currentColor = preferenceManager.sharedPreferences?.getInt(
			key,
			if (key == "background_color") Color.parseColor("#CC000000") else Color.WHITE
		) ?: Color.WHITE

		val dialog = ColorPickerDialog(requireContext(), currentColor) { color ->
			preferenceManager.sharedPreferences?.edit()
				?.putInt(key, color)
				?.apply()
			updateSummaries()
		}
		dialog.setTitle(title)
		dialog.show()
	}

	private fun performFullRestart() {
		AlertDialog.Builder(requireContext())
			.setTitle("Full Restart")
			.setMessage("This will reset the service state. Continue?")
			.setPositiveButton("Restart") { _, _ ->
				System.exit(0)
			}
			.setNegativeButton("Cancel", null)
			.show()
	}

	private fun showHelp() {
		val wikiUrl = "https://codeberg.org/itszariep/OpenNavBar/wiki/?action=_pages"

		AlertDialog.Builder(requireContext())
			.setTitle("Help")
			.setMessage(
				"OpenNavBar\n\n" +
				"• Customize the appearance and behavior of your navigation bar\n" +
				"• Set custom images for each button\n" +
				"• Configure long press actions\n" +
				"• Enable auto-hide features\n\n" +
				"If buttons stop working after an update, please go to app info, " +
				"force stop and re-activate the accessibility service."
			)

			.setPositiveButton("OK", null)
			.setNeutralButton("Open Wiki") { _, _ ->
				val intent = Intent(Intent.ACTION_VIEW, Uri.parse(wikiUrl))
				startActivity(intent)
			}
			.show()
	}

	private fun getAppVersion(): String {
		return try {
			val packageInfo = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
			packageInfo.versionName ?: "Unknown"
		} catch (e: Exception) {
			"Staging"
		}
	}

	private fun showAbout() {
		val sourceUrl = "https://codeberg.org/itszariep/OpenNavBar"
		val version = getAppVersion()
		val builder = AlertDialog.Builder(requireContext())
			.setTitle("About OpenNavBar")
			.setMessage("Version: $version\n\n" +
				"A customizable navigation bar for Android\n\n" +
				"Copyright © 2026 Zariep\n\n" +
				"This program is free software: you can redistribute it and/or modify " +
				"it under the terms of the GNU General Public License as published by " +
				"the Free Software Foundation, either version 3 of the License, or " +
				"(at your option) any later version.")
			.setPositiveButton("OK", null)
			.setNeutralButton("Source Code") { _, _ ->
				val intent = Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl))
				startActivity(intent)
			}

		// prevents crashing android 7 in about screen
		if (android.os.Build.VERSION.SDK_INT > 25) {
			builder.setIcon(R.mipmap.ic_launcher)
		}

		builder.show()
	}

	private fun updateSummaries() {
		val prefs = preferenceManager.sharedPreferences

		// Slide action threshold
		val slideActionThreshold = prefs?.getInt("slide_action_threshold", 50) ?: 50
		findPreference<SeekBarPreference>("slide_action_threshold")?.summary = "${slideActionThreshold} dp"

		// Width
		val width = prefs?.getInt("nav_width", 300) ?: 300
		findPreference<SeekBarPreference>("nav_width")?.summary = "${width}dp"

		// Height
		val height = prefs?.getInt("nav_height", 120) ?: 120
		findPreference<SeekBarPreference>("nav_height")?.summary = "${height}dp"

		// Button padding
		val padding = prefs?.getInt("button_padding", 20) ?: 20
		findPreference<SeekBarPreference>("button_padding")?.summary = "${padding}dp"

		// Auto hide delay
		val delay = prefs?.getInt("auto_hide_delay", 3000) ?: 3000
		findPreference<SeekBarPreference>("auto_hide_delay")?.summary = "${delay} ms"

		// Slide threshold
		val threshold = prefs?.getInt("slide_threshold", 30) ?: 30
		findPreference<SeekBarPreference>("slide_threshold")?.summary = "${threshold} dp"

		// Background color
		val bgColor = prefs?.getInt("background_color", Color.parseColor("#CC000000")) ?: Color.parseColor("#CC000000")
		findPreference<Preference>("background_color")?.summary = String.format("#%08X", bgColor)

		// Button color
		val btnColor = prefs?.getInt("button_color", Color.WHITE) ?: Color.WHITE
		findPreference<Preference>("button_color")?.summary = String.format("#%08X", btnColor)

		// Image statuses
		findPreference<Preference>("pick_back_image")?.summary =
			if (prefs?.getString("back_image_path", null) != null) "Custom image set" else "Using default"

		findPreference<Preference>("pick_home_image")?.summary =
			if (prefs?.getString("home_image_path", null) != null) "Custom image set" else "Using default"

		findPreference<Preference>("pick_recent_image")?.summary =
			if (prefs?.getString("recent_image_path", null) != null) "Custom image set" else "Using default"
	}

	override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
		if (key == "theme_mode") {
			val themeMode = sharedPreferences?.getString(key, "system")
			when (themeMode) {
				"light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
				"dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
				else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
			}
		}
		updateSummaries()
	}

	override fun onResume() {
		super.onResume()
		preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
	}

	override fun onPause() {
		super.onPause()
		preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
	}
}