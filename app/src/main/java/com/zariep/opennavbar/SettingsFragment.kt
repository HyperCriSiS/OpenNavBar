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

// Settings I/O
import android.widget.Toast
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import android.graphics.Bitmap
import android.graphics.Canvas

class SettingsFragment : PreferenceFragmentCompat(), SharedPreferences.OnSharedPreferenceChangeListener {

	private var currentImageButton: String? = null

	private val imagePickerLauncher = registerForActivityResult(
		ActivityResultContracts.GetContent()
	) { uri ->
		uri?.let {
			saveImageToInternalStorage(it, currentImageButton)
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
			showColorPicker("background_color", getString(R.string.color_picker_title_background))
			true
		}

		findPreference<Preference>("background_color_powersave")?.setOnPreferenceClickListener {
			showColorPicker("background_color_powersave", "Power Save Background Color")
			true
		}

		findPreference<Preference>("button_color")?.setOnPreferenceClickListener {
			showColorPicker("button_color", getString(R.string.color_picker_title_button))
			true
		}

		findPreference<Preference>("button_color_powersave")?.setOnPreferenceClickListener {
			showColorPicker("button_color_powersave", "Power Save button Color")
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
					R.id.action_export -> {
						exportLauncher.launch("opennavbar_settings_${System.currentTimeMillis()}.zip")
						true
					}
					R.id.action_import -> {
						importLauncher.launch(arrayOf("application/zip"))
						true
					}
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

	private val resaveLauncher = registerForActivityResult(
		ActivityResultContracts.CreateDocument("image/png")
	) { uri ->
		uri?.let {
			try {
				currentResaveData?.let { data ->
					val outputStream = requireContext().contentResolver.openOutputStream(uri)
					outputStream?.write(data)
					outputStream?.close()
					Toast.makeText(requireContext(), getString(R.string.toast_image_saved), Toast.LENGTH_SHORT).show()
				}
			} catch (e: Exception) {
				e.printStackTrace()
				Toast.makeText(requireContext(), getString(R.string.toast_image_save_failed, e.message), Toast.LENGTH_LONG).show()
			}
		}
	}

	private var currentResaveData: ByteArray? = null

	private fun resaveImage(buttonType: String) {
		try {
			val prefs = preferenceManager.sharedPreferences
			val customImagePath = prefs?.getString("${buttonType}_image_path", null)

			val imageData = if (customImagePath != null) {
				val file = File(customImagePath)
				if (file.exists()) {
					file.readBytes()
				} else {
					Toast.makeText(requireContext(), getString(R.string.toast_custom_image_not_found), Toast.LENGTH_SHORT).show()
					return
				}
			} else {
				val drawableId = when (buttonType) {
					"back" -> R.drawable.ic_back
					"home" -> R.drawable.ic_home
					"recent" -> R.drawable.ic_recent
					else -> return
				}

				// Convert drawable to bitmap and then to PNG bytes
				val drawable = requireContext().getDrawable(drawableId)
				val bitmap = android.graphics.Bitmap.createBitmap(
					drawable?.intrinsicWidth ?: 100,
					drawable?.intrinsicHeight ?: 100,
					android.graphics.Bitmap.Config.ARGB_8888
				)
				val canvas = android.graphics.Canvas(bitmap)
				drawable?.setBounds(0, 0, canvas.width, canvas.height)
				drawable?.draw(canvas)

				val stream = java.io.ByteArrayOutputStream()
				bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)
				stream.toByteArray()
			}

			currentResaveData = imageData
			resaveLauncher.launch("${buttonType}_button_${System.currentTimeMillis()}.png")

		} catch (e: Exception) {
			e.printStackTrace()
			Toast.makeText(requireContext(), getString(R.string.toast_prepare_image_failed, e.message), Toast.LENGTH_LONG).show()
		}
	}

	private fun showImageActionDialog(buttonType: String) {
		val prefs = preferenceManager.sharedPreferences
		val hasCustomImage = prefs?.getString("${buttonType}_image_path", null) != null

		val options = if (hasCustomImage) {
			arrayOf(
				getString(R.string.dialog_choose_new_image),
				getString(R.string.dialog_save_current_image),
				getString(R.string.dialog_restore_default)
			)
		} else {
			arrayOf(
				getString(R.string.dialog_choose_new_image),
				getString(R.string.dialog_save_default_image)
			)
		}

		AlertDialog.Builder(requireContext())
			.setTitle(
				getString(
					R.string.dialog_button_image_title,
					buttonType.replaceFirstChar {
						if (it.isLowerCase()) it.titlecase() else it.toString()
					}
				)
			)

			.setItems(options) { _, which ->
				if (hasCustomImage) {
					when (which) {
						0 -> {
							currentImageButton = buttonType
							pickImage()
						}
						1 -> resaveImage(buttonType)
						2 -> resetImage(buttonType)
					}
				} else {
					when (which) {
						0 -> {
							currentImageButton = buttonType
							pickImage()
						}
						1 -> resaveImage(buttonType)
					}
				}
			}
			.show()
	}

	private fun pickImage() {
		imagePickerLauncher.launch("image/*")
	}

	private fun saveImageToInternalStorage(uri: Uri, buttonType: String?) {
		if (buttonType == null) return

		try {
			val context = requireContext()
			val contentResolver = context.contentResolver

			val parcelFileDescriptor = contentResolver.openFileDescriptor(uri, "r")
			val fileSize = parcelFileDescriptor?.statSize ?: 0
			parcelFileDescriptor?.close()

			val maxSizeBytes = 5 * 1024 * 1024 // 5MB limit
			if (fileSize > maxSizeBytes) {
				Toast.makeText(context, getString(R.string.toast_image_too_large), Toast.LENGTH_SHORT).show()
				return
			}

			val file = File(context.filesDir, "${buttonType}_button.png")

			contentResolver.openInputStream(uri)?.use { inputStream ->
				FileOutputStream(file).use { outputStream ->
					inputStream.copyTo(outputStream)
				}
			}

			preferenceManager.sharedPreferences?.edit()
				?.putString("${buttonType}_image_path", file.absolutePath)
				?.apply()

			updateSummaries()
			Toast.makeText(context, getString(R.string.toast_image_saved), Toast.LENGTH_SHORT).show()

		} catch (e: Exception) {
			e.printStackTrace()
			Toast.makeText(requireContext(), getString(R.string.toast_image_save_failed, e.message), Toast.LENGTH_LONG).show()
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
		val isMonetAvailable = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

		if (!isMonetAvailable) {
			showManualColorPickerDialog(key, title)
			return
		}

		val prefs = preferenceManager.sharedPreferences
		val useMonetKey = "use_monet_$key"

		// Updated to use resources
		val options = arrayOf(
			getString(R.string.color_option_custom), 
			getString(R.string.color_option_monet)
		)

		AlertDialog.Builder(requireContext())
			.setTitle(title)
			.setItems(options) { _, which ->
				if (which == 0) {
					prefs?.edit()?.putBoolean(useMonetKey, false)?.apply()
					showManualColorPickerDialog(key, title)
				} else {
					showMonetSelectionDialog(key, title)
				}
			}
			.show()
	}

	private fun showManualColorPickerDialog(key: String, title: String) {
		val defaultColor = when (key) {
			"background_color" -> Color.parseColor("#CC000000")
			"background_color_powersave" -> Color.parseColor("#FFFF0100")
			else -> Color.WHITE
		}
		val currentColor = preferenceManager.sharedPreferences?.getInt(key, defaultColor) ?: defaultColor

		ColorPickerDialog(requireContext(), currentColor) { color ->
			preferenceManager.sharedPreferences?.edit()
				?.putInt(key, color)
				?.apply()
			updateSummaries()
		}.apply {
			setTitle(title)
			show()
		}
	}

	private fun showMonetSelectionDialog(key: String, title: String) {
		val context = requireContext()
		val namingMap = MonetColors.getNamingMap(context)
		val displayNames = namingMap.keys.toTypedArray()

		AlertDialog.Builder(context)
			.setTitle(getString(R.string.dialog_pick_monet_title))
			.setItems(displayNames) { _, which ->
				val selectedDisplayName = displayNames[which]
				val internalTag = namingMap[selectedDisplayName]

				preferenceManager.sharedPreferences?.edit()
					?.putBoolean("use_monet_$key", true)
					?.putString("${key}_monet_tag", internalTag)
					?.apply()
				updateSummaries()
			}
			.show()
	}

	private fun performFullRestart() {
		AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.dialog_full_restart_title))
			.setMessage(getString(R.string.dialog_full_restart_message))
			.setPositiveButton(getString(R.string.dialog_restart)) { _, _ ->
				System.exit(0)
			}
			.setNegativeButton(getString(R.string.dialog_cancel), null)
			.show()
	}

	private fun showHelp() {
		val wikiUrl = "https://codeberg.org/itszariep/OpenNavBar/wiki/?action=_pages"

		AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.dialog_help_title))
			.setMessage(getString(R.string.dialog_help_message))
			.setPositiveButton(getString(R.string.dialog_ok), null)
			.setNeutralButton(getString(R.string.dialog_open_wiki)) { _, _ ->
				val intent = Intent(Intent.ACTION_VIEW, Uri.parse(wikiUrl))
				startActivity(intent)
			}
			.show()
	}

	private fun getAppVersion(): String {
		return try {
			val packageInfo = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
			packageInfo.versionName ?: getString(R.string.version_unknown)
		} catch (e: Exception) {
			getString(R.string.version_staging)
		}
	}

	private fun showAbout() {
		val sourceUrl = "https://codeberg.org/itszariep/OpenNavBar"
		val version = getAppVersion()
		val builder = AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.dialog_about_title))
			.setMessage(getString(R.string.dialog_about_message, version))
			.setPositiveButton(getString(R.string.dialog_ok), null)
			.setNeutralButton(getString(R.string.dialog_source_code)) { _, _ ->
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
		findPreference<SeekBarPreference>("slide_action_threshold")?.summary = getString(R.string.summary_dp, slideActionThreshold)

		// Width
		val width = prefs?.getInt("nav_width", 300) ?: 300
		findPreference<SeekBarPreference>("nav_width")?.summary = getString(R.string.summary_dp, width)

		// Height
		val height = prefs?.getInt("nav_height", 120) ?: 120
		findPreference<SeekBarPreference>("nav_height")?.summary = getString(R.string.summary_dp, height)

		// Button padding
		val padding = prefs?.getInt("button_padding", 20) ?: 20
		findPreference<SeekBarPreference>("button_padding")?.summary = getString(R.string.summary_dp, padding)

		// Auto hide delay
		val delay = prefs?.getInt("auto_hide_delay", 3000) ?: 3000
		findPreference<SeekBarPreference>("auto_hide_delay")?.summary = getString(R.string.summary_ms, delay)

		// Slide threshold
		val threshold = prefs?.getInt("slide_threshold", 30) ?: 30
		findPreference<SeekBarPreference>("slide_threshold")?.summary = getString(R.string.summary_dp, threshold)

		fun updateColorSummary(prefKey: String) {
			val pref = findPreference<Preference>(prefKey) ?: return
			val useMonet = prefs?.getBoolean("use_monet_$prefKey", false) ?: false

			if (useMonet && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
				val tag = prefs?.getString("${prefKey}_monet_tag", MonetColors.MONET_PRIMARY)
				val resId = MonetColors.getTranslationResId(tag)

				pref.summary = "${getString(R.string.color_option_monet)}: ${getString(resId)}"
			} else {
				val defaultColor = when (prefKey) {
					"background_color" -> Color.parseColor("#CC000000")
					"background_color_powersave" -> Color.parseColor("#FFFF0100")
					else -> Color.WHITE
				}
				val color = prefs?.getInt(prefKey, defaultColor) ?: defaultColor
				pref.summary = String.format("#%08X", color)
			}
		}

			updateColorSummary("background_color")
			updateColorSummary("background_color_powersave")
			updateColorSummary("button_color")
			updateColorSummary("button_color_powersave")

		// Image statuses
		findPreference<Preference>("pick_back_image")?.summary =
			if (prefs?.getString("back_image_path", null) != null) getString(R.string.summary_custom_image_set) else getString(R.string.using_default)

		findPreference<Preference>("pick_home_image")?.summary =
			if (prefs?.getString("home_image_path", null) != null) getString(R.string.summary_custom_image_set) else getString(R.string.using_default)

		findPreference<Preference>("pick_recent_image")?.summary =
			if (prefs?.getString("recent_image_path", null) != null) getString(R.string.summary_custom_image_set) else getString(R.string.using_default)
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

	private val exportLauncher = registerForActivityResult(
		ActivityResultContracts.CreateDocument("application/zip")
	) { uri ->
		uri?.let { exportSettings(it) }
	}

	private val importLauncher = registerForActivityResult(
		ActivityResultContracts.OpenDocument()
	) { uri ->
		uri?.let { importSettings(it) }
	}

	private fun exportSettings(uri: Uri) {
		try {
			val outputStream = requireContext().contentResolver.openOutputStream(uri)
			val zipOutputStream = ZipOutputStream(BufferedOutputStream(outputStream))

			val prefs = preferenceManager.sharedPreferences
			val allPrefs = prefs?.all ?: emptyMap()

			val jsonObject = JSONObject()
			allPrefs.forEach { (key, value) ->
				when (value) {
					is String -> jsonObject.put(key, value)
					is Int -> jsonObject.put(key, value)
					is Boolean -> jsonObject.put(key, value)
					is Float -> jsonObject.put(key, value)
					is Long -> jsonObject.put(key, value)
				}
			}

			// Add preferences JSON to zip
			val prefsEntry = ZipEntry("preferences.json")
			zipOutputStream.putNextEntry(prefsEntry)
			zipOutputStream.write(jsonObject.toString().toByteArray())
			zipOutputStream.closeEntry()

			// Add image files to zip
			val imageButtons = listOf("back", "home", "recent")
			imageButtons.forEach { buttonType ->
				val file = File(requireContext().filesDir, "${buttonType}_button.png")
				if (file.exists()) {
					val entry = ZipEntry("${buttonType}_button.png")
					zipOutputStream.putNextEntry(entry)
					file.inputStream().use { input ->
						input.copyTo(zipOutputStream)
					}
					zipOutputStream.closeEntry()
				}
			}

			zipOutputStream.close()

			Toast.makeText(requireContext(), getString(R.string.toast_export_success), Toast.LENGTH_SHORT).show()
		} catch (e: Exception) {
			e.printStackTrace()
			Toast.makeText(requireContext(), getString(R.string.toast_export_failed, e.message), Toast.LENGTH_LONG).show()
		}
	}

	private fun importSettings(uri: Uri) {
		AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.dialog_import_title))
			.setMessage(getString(R.string.dialog_import_message))
			.setPositiveButton(getString(R.string.dialog_import)) { _, _ ->
				performImport(uri)
			}
			.setNegativeButton(getString(R.string.dialog_cancel), null)
			.show()
	}

	private fun performImport(uri: Uri) {
		try {
			val inputStream = requireContext().contentResolver.openInputStream(uri)
			val zipInputStream = ZipInputStream(BufferedInputStream(inputStream))

			var entry: ZipEntry?
			val editor = preferenceManager.sharedPreferences?.edit()

			while (zipInputStream.nextEntry.also { entry = it } != null) {
				entry?.let { zipEntry ->
					when {
						zipEntry.name == "preferences.json" -> {
							val jsonString = zipInputStream.readBytes().toString(Charsets.UTF_8)
							val jsonObject = JSONObject(jsonString)

							jsonObject.keys().forEach { key ->
								when (val value = jsonObject.get(key)) {
									is String -> editor?.putString(key, value)
									is Int -> editor?.putInt(key, value)
									is Boolean -> editor?.putBoolean(key, value)
									is Double -> editor?.putFloat(key, value.toFloat())
									is Long -> editor?.putLong(key, value)
								}
							}
						}
						zipEntry.name.endsWith("_button.png") -> {
							// Save image file
							val file = File(requireContext().filesDir, zipEntry.name)
							val outputStream = FileOutputStream(file)
							zipInputStream.copyTo(outputStream)
							outputStream.close()
						}
					}
				}
				zipInputStream.closeEntry()
			}

			editor?.apply()
			zipInputStream.close()

			updateSummaries()

			Toast.makeText(requireContext(), getString(R.string.toast_import_success), Toast.LENGTH_LONG).show()
		} catch (e: Exception) {
			e.printStackTrace()
			Toast.makeText(requireContext(), getString(R.string.toast_import_failed, e.message), Toast.LENGTH_LONG).show()
		}
	}

}