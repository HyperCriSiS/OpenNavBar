package com.zariep.opennavbar

import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.Toast
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.preference.*
import org.json.JSONObject
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import android.app.Activity

open class SettingsFragment :
	PreferenceFragmentCompat(),
	SharedPreferences.OnSharedPreferenceChangeListener {

	private var targetPrefKey: String? = null
	private val activityPickerLauncher =
		registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->

			if (result.resultCode == Activity.RESULT_OK) {

				val component = result.data?.getStringExtra("selected_component")

				targetPrefKey?.let { key ->
					preferenceManager.sharedPreferences?.edit()
						?.putString("${key}_custom_target", component)
						?.apply()

					updateSummaries()

					findPreference<ListPreference>(key)?.value = "custom_activity"
				}
			}
		}

	private fun handleCustomActivitySelection(key: String) {
		targetPrefKey = key
		val intent = Intent(requireContext(), ActivityPickerActivity::class.java)
		activityPickerLauncher.launch(intent)
	}

	private fun showSwipeForceDialog(key: String) {
		val prefs = preferenceManager.sharedPreferences
		val current = prefs?.getInt("${key}_swipe_force", 40) ?: 40

		val container = android.widget.LinearLayout(requireContext()).apply {
			orientation = android.widget.LinearLayout.VERTICAL
			setPadding(48, 24, 48, 24)
		}
		val label = android.widget.TextView(requireContext()).apply {
			text = getString(R.string.label_swipe_force, current)
		}
		val seekBar = android.widget.SeekBar(requireContext()).apply {
			max = 500
			progress = current
		}
		seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
			override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
				label.text = getString(R.string.label_swipe_force, progress)
			}
			override fun onStartTrackingTouch(sb: SeekBar) {}
			override fun onStopTrackingTouch(sb: SeekBar) {}
		})
		container.addView(label)
		container.addView(seekBar)

		AlertDialog.Builder(requireContext())
		.setTitle(getString(R.string.dialog_swipe_force_title))
		.setView(container)
		.setPositiveButton(getString(R.string.dialog_ok)) { _, _ ->
			prefs?.edit()?.putInt("${key}_swipe_force", seekBar.progress)?.apply()
			updateSummaries()
		}
		.setNegativeButton(getString(R.string.dialog_cancel), null)
		.show()
	}

	private fun onPreferenceChange(preference: Preference, newValue: Any?): Boolean {
		if (newValue == "custom_activity") {
			handleCustomActivitySelection(preference.key)
			// The value is stored only once an activity was picked, so canceling keeps the old action.
			return false
		} else if (newValue == "gesture_swipe_up" || newValue == "gesture_swipe_down") {
			showSwipeForceDialog(preference.key)
		}
		return true
	}

	private var currentImageButton: String? = null
	private var currentResaveData: ByteArray? = null

	private val imagePickerLauncher =
		registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
			uri?.let {
				currentImageButton?.let { button ->
					resetImage(button)
					saveImageToInternalStorage(it, button)
				}
			}
		}

	private val resaveLauncher =
		registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
			uri?.let {
				try {
					currentResaveData?.let { data ->
						requireContext().contentResolver.openOutputStream(uri)?.use {
							it.write(data)
						}
						Toast.makeText(
							requireContext(),
							getString(R.string.toast_image_saved),
							Toast.LENGTH_SHORT
						).show()
					}
				} catch (e: Exception) {
					Toast.makeText(
						requireContext(),
						getString(R.string.toast_image_save_failed, e.message),
						Toast.LENGTH_LONG
					).show()
				}
			}
		}

	private val exportLauncher =
		registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
			uri?.let { exportSettings(it) }
		}

	private val importLauncher =
		registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
			uri?.let { importSettings(it) }
		}

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		// child fragments load their own XML
	}

	private fun getMinApiForAction(action: String): Int {
		return when (action) {
			"lock_screen", "screenshot" -> 28 // Android 9+
			"all_apps" -> 31 // Android 12+
			"switch_keyboard" -> 30 // Android 11+
			"media_play_pause", "system_menu" -> 35 // Android 15+
			else -> 1
		}
	}

	protected fun removeIncompatiblePreferences() {
		val currentApiLevel = android.os.Build.VERSION.SDK_INT
		val actionPreferences = listOf(
			"long_press_back", "long_press_home", "long_press_recent",
			"slide_back", "slide_home", "slide_recent",
			"override_back", "override_home", "override_recent",
			"rotate_landscape", "rotate_portrait",
			"bar_swipe_left", "bar_swipe_right"
		)

		actionPreferences.forEach { prefKey ->
			findPreference<ListPreference>(prefKey)?.let { listPref ->

				val isOverride = prefKey.startsWith("override_")

				val entries = resources.getStringArray(
					if (isOverride)
						R.array.override_actions
					else
						R.array.long_press_actions
				).toMutableList()

				val values = resources.getStringArray(
					if (isOverride)
						R.array.override_values
					else
						R.array.long_press_values
				).toMutableList()

				val itemsToRemove = mutableListOf<Int>()
				values.forEachIndexed { index, value ->
					if (currentApiLevel < getMinApiForAction(value)) {
						itemsToRemove.add(index)
					}
				}

				itemsToRemove.sortedDescending().forEach { index ->
					entries.removeAt(index)
					values.removeAt(index)
				}

				listPref.entries = entries.toTypedArray()
				listPref.entryValues = values.toTypedArray()
			}
		}
	}

	private fun saveImageToInternalStorage(uri: Uri, buttonType: String?) {

		if (buttonType == null) return

		val file = File(requireContext().filesDir, "${buttonType}_button.png")

		if (file.exists()) {
			file.delete()
		}

		try {
			requireContext().contentResolver.openInputStream(uri)?.use { input ->
				FileOutputStream(file, false).use { output ->
					input.copyTo(output)
					output.flush()
				}
			} ?: throw IOException("Cannot open $uri")
		} catch (e: Exception) {
			file.delete()
			Toast.makeText(requireContext(), getString(R.string.toast_image_save_failed, e.message), Toast.LENGTH_LONG).show()
			return
		}

		preferenceManager.sharedPreferences?.edit()
			?.putString("${buttonType}_image_path", file.absolutePath)
			?.apply()

		updateSummaries()
	}

	private fun resetImage(buttonType: String) {

		val file = File(requireContext().filesDir, "${buttonType}_button.png")

		if (file.exists())
			file.delete()

		preferenceManager.sharedPreferences?.edit()
			?.remove("${buttonType}_image_path")
			?.apply()

		updateSummaries()
	}

	private fun resaveImage(buttonType: String) {

		try {

			val prefs = preferenceManager.sharedPreferences
			val path = prefs?.getString("${buttonType}_image_path", null)

			val data = if (path != null && File(path).exists()) {

				File(path).readBytes()

			} else {

				val drawableId =
					when (buttonType) {
						"back" -> R.drawable.ic_back
						"home" -> R.drawable.ic_home
						"keyboard" -> NavigationOverlayService.keyboardIconRes(prefs?.getString("keyboard_button_icon", null))
						else -> R.drawable.ic_recent
					}

				val drawable = requireContext().getDrawable(drawableId)

				val bitmap =
					android.graphics.Bitmap.createBitmap(
						drawable!!.intrinsicWidth,
						drawable.intrinsicHeight,
						android.graphics.Bitmap.Config.ARGB_8888
					)

				val canvas = android.graphics.Canvas(bitmap)

				drawable.setBounds(0, 0, canvas.width, canvas.height)
				drawable.draw(canvas)

				val stream = ByteArrayOutputStream()

				bitmap.compress(
					android.graphics.Bitmap.CompressFormat.PNG,
					100,
					stream
				)

				stream.toByteArray()
			}

			currentResaveData = data

			resaveLauncher.launch(
				"${buttonType}_${System.currentTimeMillis()}.png"
			)

		} catch (e: Exception) {

			Toast.makeText(
				requireContext(),
				e.message,
				Toast.LENGTH_LONG
			).show()
		}
	}

	private fun keyboardIconEntries() = resources.getStringArray(R.array.keyboard_icon_entries)
	private fun keyboardIconValues() = resources.getStringArray(R.array.keyboard_icon_values)

	private fun showImageActionDialog(buttonType: String) {

		val prefs = preferenceManager.sharedPreferences
		val hasCustom = prefs?.getString("${buttonType}_image_path", null) != null

		val options =
			if (hasCustom)
				arrayOf(
					getString(R.string.dialog_choose_new_image),
					getString(R.string.dialog_save_current_image),
					getString(R.string.dialog_restore_default)
				)
			else
				arrayOf(
					getString(R.string.dialog_choose_new_image),
					getString(R.string.dialog_save_default_image)
				)

		val titleRes = when (buttonType) {
			"back" -> R.string.button_back
			"home" -> R.string.button_home
			"recent" -> R.string.button_recent
			"keyboard" -> R.string.keyboard_button_description
			else -> R.string.app_name
		}

		// The keyboard button lists its built-in icons first.
		val builtIn = if (buttonType == "keyboard") keyboardIconEntries() else emptyArray()

		AlertDialog.Builder(requireContext())
			.setTitle(getString(titleRes))

			// Main list
			.setItems(builtIn + options) { _, picked ->
				if (picked < builtIn.size) {
					prefs?.edit()?.putString("keyboard_button_icon", keyboardIconValues()[picked])?.apply()
					resetImage(buttonType)
					return@setItems
				}
				val which = picked - builtIn.size
				when {
					which == 0 -> {
						currentImageButton = buttonType
						imagePickerLauncher.launch("image/*")
					}
					which == 1 -> resaveImage(buttonType)
					which == 2 -> resetImage(buttonType)
				}
			}

			.setNeutralButton(getString(R.string.dialog_download_images) + " 🌐") { _, _ ->
				val url = "https://codeberg.org/ItsZariep/OpenNavBar/wiki/Button-themes-%2F-Images"
				val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
				startActivity(intent)
			}

			.setNegativeButton(android.R.string.cancel) { dialog, _ ->
				dialog.dismiss()
			}

			.show()
	}

	private fun showManualColorPickerDialog(key: String, title: String) {
		val defaultColor = Color.WHITE
		val currentColor = preferenceManager.sharedPreferences?.getInt(key, defaultColor) ?: defaultColor

		ColorPickerDialog(requireContext(), currentColor) { color ->
			preferenceManager.sharedPreferences?.edit()?.putInt(key, color)?.apply()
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

	protected fun showColorPicker(key: String, title: String) {
		val isMonetAvailable = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

		if (!isMonetAvailable) {
			showManualColorPickerDialog(key, title)
			return
		}

		val options = arrayOf(
			getString(R.string.color_option_custom),
			getString(R.string.color_option_monet)
		)

		AlertDialog.Builder(requireContext())
			.setTitle(title)
			.setItems(options) { _, which ->
				if (which == 0) {
					preferenceManager.sharedPreferences?.edit()?.putBoolean("use_monet_$key", false)?.apply()
					showManualColorPickerDialog(key, title)
				} else {
					showMonetSelectionDialog(key, title)
				}
			}
			.show()
	}

	protected fun updateSummaries() {
		val prefs = preferenceManager.sharedPreferences ?: return

		val colorKeys = listOf("background_color", "background_color_powersave", "button_color", "button_color_powersave")
		colorKeys.forEach { key ->
			findPreference<Preference>(key)?.let { pref ->
				val useMonet = prefs.getBoolean("use_monet_$key", false)
				if (useMonet && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
					val tag = prefs.getString("${key}_monet_tag", "system_accent1_600")
					val resId = MonetColors.getTranslationResId(tag)
					pref.summary = "${getString(R.string.color_option_monet)}: ${getString(resId)}"
				} else {
					val color = prefs.getInt(key, Color.WHITE)
					pref.summary = String.format("#%08X", color)
				}
			}
		}

		val imageButtons = listOf("back", "home", "recent", "keyboard")
		imageButtons.forEach { btn ->
			findPreference<Preference>("pick_${btn}_image")?.summary =
				if (prefs.getString("${btn}_image_path", null) != null)
					getString(R.string.summary_custom_image_set)
				else if (btn == "keyboard")
					keyboardIconEntries()[keyboardIconValues().indexOf(prefs.getString("keyboard_button_icon", "globe")).coerceAtLeast(0)]
				else
					getString(R.string.using_default)
		}

		val dpKeys = listOf("nav_width", "nav_height", "icon_separation", "button_hitbox_size", "button_padding", "slide_threshold", "reveal_zone_thickness", "slide_action_threshold")
		dpKeys.forEach { key ->
			findPreference<SeekBarPreference>(key)?.let {
				it.summary = getString(R.string.summary_dp, prefs.getInt(key, it.value))
			}
		}

		findPreference<SeekBarPreference>("auto_hide_delay")?.let {
			it.summary = getString(R.string.summary_ms, prefs.getInt("auto_hide_delay", 3000))
		}

		val actionPrefs = listOf(
			"long_press_back", "long_press_home", "long_press_recent",
			"slide_back", "slide_home", "slide_recent",
			"override_back", "override_home", "override_recent",
			"rotate_landscape", "rotate_portrait",
			"bar_swipe_left", "bar_swipe_right"
		)
		actionPrefs.forEach { key ->
			findPreference<ListPreference>(key)?.let { pref ->
				when {
					pref.value == "custom_activity" -> {
						val component = prefs.getString("${key}_custom_target", null)
						if (component != null) {
							pref.summaryProvider = null
							pref.summary = component
						}
					}
					pref.value == "gesture_swipe_up" || pref.value == "gesture_swipe_down" -> {
						pref.summaryProvider = null
						pref.summary = getString(R.string.summary_swipe_force, prefs.getInt("${key}_swipe_force", 40))
					}
					else -> pref.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
				}
			}
		}
	}

	protected fun setupListeners() {

		findPreference<Preference>("pick_back_image")
			?.setOnPreferenceClickListener {
				showImageActionDialog("back")
				true
			}

		findPreference<Preference>("pick_home_image")
			?.setOnPreferenceClickListener {
				showImageActionDialog("home")
				true
			}

		findPreference<Preference>("pick_recent_image")
			?.setOnPreferenceClickListener {
				showImageActionDialog("recent")
				true
			}

		findPreference<Preference>("pick_keyboard_image")
			?.setOnPreferenceClickListener {
				showImageActionDialog("keyboard")
				true
			}

		findPreference<Preference>("background_color")
			?.setOnPreferenceClickListener {
				showColorPicker(
					"background_color",
					getString(R.string.color_picker_title_background)
				)
				true
			}

		findPreference<Preference>("background_color_powersave")
			?.setOnPreferenceClickListener {
				showColorPicker(
					"background_color_powersave",
					getString(R.string.color_picker_title_background_powersave)
				)
				true
			}

		findPreference<Preference>("button_color")
			?.setOnPreferenceClickListener {
				showColorPicker(
					"button_color",
					getString(R.string.color_picker_title_button)
				)
				true
			}

		findPreference<Preference>("button_color_powersave")
			?.setOnPreferenceClickListener {
				showColorPicker(
					"button_color_powersave",
					getString(R.string.color_picker_title_button_powersave)
				)
				true
			}

		val actionPrefs = listOf(
			"long_press_back", "long_press_home", "long_press_recent",
			"slide_back", "slide_home", "slide_recent",
			"override_back", "override_home", "override_recent",
			"rotate_landscape", "rotate_portrait",
			"bar_swipe_left", "bar_swipe_right"
		)

		actionPrefs.forEach { key ->
			findPreference<ListPreference>(key)?.onPreferenceChangeListener =
				Preference.OnPreferenceChangeListener { preference, newValue ->
					onPreferenceChange(preference, newValue)
				}
		}

		fun updateNavHeightPreference(auto: Boolean) {
			findPreference<Preference>("nav_height")?.isEnabled = !auto
		}
		val autoHeight = preferenceManager.sharedPreferences?.getBoolean("auto_nav_height", true) ?: true
		updateNavHeightPreference(autoHeight)
		findPreference<SwitchPreferenceCompat>("auto_nav_height")?.onPreferenceChangeListener =
			Preference.OnPreferenceChangeListener { _, newValue ->
				updateNavHeightPreference(newValue as Boolean)
				true
			}

		updateSummaries()
	}

	private fun exportSettings(uri: Uri) {
		try {
			writeExport(uri)
		} catch (e: Exception) {
			Toast.makeText(requireContext(), getString(R.string.toast_export_failed, e.message), Toast.LENGTH_LONG).show()
		}
	}

	private fun writeExport(uri: Uri) {

		val resolver = requireContext().contentResolver
		val stream = resolver.openOutputStream(uri) ?: throw IOException("Cannot open $uri")

		ZipOutputStream(
			BufferedOutputStream(stream)
		).use { output ->

			// Export preferences
			val json = JSONObject()
			preferenceManager.sharedPreferences?.all?.forEach {
				json.put(it.key, it.value)
			}

			output.putNextEntry(ZipEntry("preferences.json"))
			output.write(json.toString().toByteArray())
			output.closeEntry()

			val buttons = listOf("back", "home", "recent", "keyboard")

			buttons.forEach { btn ->

				val file = File(requireContext().filesDir, "${btn}_button.png")

				if (file.exists()) {

					output.putNextEntry(ZipEntry("${btn}_button.png"))

					FileInputStream(file).use {
						it.copyTo(output)
					}

					output.closeEntry()
				}
			}
		}

		Toast.makeText(
			requireContext(),
			getString(R.string.toast_export_success),
			Toast.LENGTH_SHORT
		).show()
	}

	private fun performImport(uri: Uri) {
		val prefs = preferenceManager.sharedPreferences ?: return
		try {
			readImport(uri, prefs)
		} catch (e: Exception) {
			// Nothing is stored unless the whole import was read.
			Toast.makeText(requireContext(), getString(R.string.toast_import_failed, e.message), Toast.LENGTH_LONG).show()
			return
		}
		updateSummaries()

		Toast.makeText(requireContext(), getString(R.string.toast_import_success), Toast.LENGTH_SHORT).show()
	}

	private fun readImport(uri: Uri, prefs: SharedPreferences) {
		val resolver = requireContext().contentResolver
		val editor = prefs.edit()
		val existing = prefs.all
		val images = HashMap<String, ByteArray>()

		// The release or debug package name, as a whole name, so exports work in both builds.
		// Class names keep their package, so a following "." is not matched.
		val packagePattern = Regex("""com\.zariep\.opennavbar(\.debug)?(?=/|$)""")
		val currentPkg = requireContext().packageName
		val stream = resolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")

		ZipInputStream(
			BufferedInputStream(stream)
		).use { input ->
			var entry: ZipEntry?
			while (input.nextEntry.also { entry = it } != null) {
				// Only a bare file name, so an entry cannot write outside the files folder.
				val name = File(entry!!.name).name
				when {
					name == "preferences.json" -> {
						val json = JSONObject(input.readBytes().toString(Charsets.UTF_8))

						json.keys().forEach { key ->
							val value = json.get(key)
							// Skip values whose type differs from the stored one, so a reader cannot crash.
							val current = existing[key]
							if (current != null && current::class != value::class) return@forEach

							when (value) {
								is String -> {
									val stored = if (key.endsWith("_image_path"))
										File(requireContext().filesDir, File(value).name).absolutePath
									else
										packagePattern.replace(value, currentPkg)
									editor.putString(key, stored)
								}
								is Int -> editor.putInt(key, value)
								is Boolean -> editor.putBoolean(key, value)
								is Long -> editor.putLong(key, value)
							}
						}
					}

					name.endsWith("_button.png") -> images[name] = input.readBytes()
				}
			}
		}

		// Write images only after the whole archive was read, so a broken file changes nothing.
		images.forEach { (name, bytes) -> File(requireContext().filesDir, name).writeBytes(bytes) }
		editor.apply()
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

	private fun performFullRestart() {

		AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.dialog_full_restart_title))
			.setMessage(getString(R.string.dialog_full_restart_message))
			.setPositiveButton(getString(R.string.dialog_restart)) { _, _ ->
				requestOverlayRestart(requireContext())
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
			packageInfo.versionName ?: "Unknown"
		} catch (e: Exception) {
			"Staging"
		}
	}

	private fun showAbout() {
		val version = getAppVersion()
		val sourceUrl = "https://codeberg.org/itszariep/OpenNavBar"
		val donateUrl = "https://liberapay.com/zariep/donate"
		
		val builder = AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.dialog_about_title))
			.setMessage(getString(R.string.dialog_about_message, version))
			.setPositiveButton(getString(R.string.dialog_ok), null)

			.setNeutralButton(getString(R.string.dialog_source_code)) { _, _ ->
				val intent = Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl))
				startActivity(intent)
			}

			.setNegativeButton(getString(R.string.dialog_donate)) { _, _ ->
				val intent = Intent(Intent.ACTION_VIEW, Uri.parse(donateUrl))
				startActivity(intent)
			}

		if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
			builder.setIcon(R.mipmap.ic_launcher)
		}

		builder.show()
	}

	private fun setupToolbarMenu() {

		requireActivity().addMenuProvider(
			object : MenuProvider {

				override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
					inflater.inflate(R.menu.settings_menu, menu)
				}

				override fun onMenuItemSelected(item: MenuItem): Boolean {

					return when (item.itemId) {

						R.id.action_export -> {
							exportLauncher.launch(
								"opennavbar_settings_${System.currentTimeMillis()}.zip"
							)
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

			},
			viewLifecycleOwner,
			Lifecycle.State.RESUMED
		)
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		setupToolbarMenu()
	}

	override fun onSharedPreferenceChanged(
		sharedPreferences: SharedPreferences?,
		key: String?
	) {

		if (key == "theme_mode") {

			when (sharedPreferences?.getString(key, "system")) {

				"light" ->
					AppCompatDelegate.setDefaultNightMode(
						AppCompatDelegate.MODE_NIGHT_NO
					)

				"dark" ->
					AppCompatDelegate.setDefaultNightMode(
						AppCompatDelegate.MODE_NIGHT_YES
					)

				else ->
					AppCompatDelegate.setDefaultNightMode(
						AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
					)
			}
		}

		updateSummaries()
	}

	override fun onResume() {

		super.onResume()

		preferenceManager.sharedPreferences
			?.registerOnSharedPreferenceChangeListener(this)
	}

	override fun onPause() {

		super.onPause()

		preferenceManager.sharedPreferences
			?.unregisterOnSharedPreferenceChangeListener(this)
	}
}

class AppearanceSettingsFragment : SettingsFragment() {

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {

		setPreferencesFromResource(
			R.xml.preferences_appearance,
			rootKey
		)

		setupListeners()
	}
}

class LayoutSettingsFragment : SettingsFragment() {
	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		setPreferencesFromResource(R.xml.preferences_layout, rootKey)
		setupListeners()

		val screenMaxPx = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
			val windowMetrics = requireActivity().windowManager.currentWindowMetrics
			val bounds = windowMetrics.bounds
			maxOf(bounds.width(), bounds.height())
		} else {
			val realMetrics = android.util.DisplayMetrics()
			@Suppress("DEPRECATION")
			requireActivity().windowManager.defaultDisplay.getRealMetrics(realMetrics)
			maxOf(realMetrics.widthPixels, realMetrics.heightPixels)
		}

		findPreference<EditableSeekBarPreference>("nav_width")?.max = screenMaxPx
	}
}

class ActionSettingsFragment : SettingsFragment() {
	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		setPreferencesFromResource(R.xml.preferences_actions, rootKey)
		removeIncompatiblePreferences()
		setupKeyboardPreferences()
		setupListeners()
	}

	private fun setupKeyboardPreferences() {
		if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
			findPreference<PreferenceCategory>("cat_keyboard_switch")?.isVisible = false
			return
		}
		val pm = requireContext().packageManager
		val keyboards = requireContext().getSystemService(android.view.inputmethod.InputMethodManager::class.java)
			.enabledInputMethodList
		listOf("keyboard_a", "keyboard_b").forEach { key ->
			findPreference<ListPreference>(key)?.apply {
				// The empty first entry clears the choice again.
				entries = arrayOf<CharSequence>(getString(R.string.keyboard_not_set)) + keyboards.map { it.loadLabel(pm) }
				entryValues = arrayOf<CharSequence>("") + keyboards.map { it.id }
			}
		}
	}
}