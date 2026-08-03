package com.zariep.opennavbar

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.SeekBar
import android.os.Build

import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors

import com.zariep.opennavbar.databinding.DialogColorPickerBinding

object MonetColors {
	const val MONET_PRIMARY = "monet_primary"
	const val MONET_SECONDARY = "monet_secondary"
	const val MONET_SURFACE = "monet_surface"
	const val MONET_BACKGROUND = "monet_background"

	// Map stored values to localized labels.
	fun getNamingMap(context: Context): Map<String, String> {
		return mapOf(
			context.getString(R.string.monet_name_primary) to MONET_PRIMARY,
			context.getString(R.string.monet_name_secondary) to MONET_SECONDARY,
			context.getString(R.string.monet_name_surface) to MONET_SURFACE,
			context.getString(R.string.monet_name_background) to MONET_BACKGROUND
		)
	}

	fun getTranslationResId(tag: String?): Int {
			return when (tag) {
				MONET_PRIMARY -> R.string.monet_name_primary
				MONET_SECONDARY -> R.string.monet_name_secondary
				MONET_SURFACE -> R.string.monet_name_surface
				MONET_BACKGROUND -> R.string.monet_name_background
				else -> R.string.version_unknown
			}
		}

	fun getAvailableColors(context: Context): Map<String, Int>? {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null

		return mapOf(
			MONET_PRIMARY to context.getColor(android.R.color.system_accent1_600),
			MONET_SECONDARY to context.getColor(android.R.color.system_accent2_600),
			MONET_SURFACE to context.getColor(android.R.color.system_neutral1_100),
			MONET_BACKGROUND to context.getColor(android.R.color.system_neutral1_50),
		)
	}

	fun getColorFromTag(context: Context, tag: String?): Int? {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || tag == null) return null
		val colors = getAvailableColors(context)
		return colors?.get(tag)
	}
}

class ColorPickerDialog(
	context: Context,
	initialColor: Int,
	private val onColorSelected: (Int) -> Unit
) : AlertDialog(context) {
	private val binding: DialogColorPickerBinding = DialogColorPickerBinding.inflate(LayoutInflater.from(context))

	private var currentColor = initialColor
	private var isUpdatingFromSeekBar = false
	private var isUpdatingFromEditText = false

	init {
		setView(binding.root)

		setupSeekBars()
		setupHexInput()
		updatePreview()

		setButton(BUTTON_POSITIVE, context.getString(R.string.dialog_ok)) { _, _ ->
			onColorSelected(currentColor)
		}
		setButton(BUTTON_NEGATIVE, context.getString(R.string.dialog_cancel)) { _, _ ->
			dismiss()
		}
	}

	private fun setupSeekBars() {
		val alpha = Color.alpha(currentColor)
		val red = Color.red(currentColor)
		val green = Color.green(currentColor)
		val blue = Color.blue(currentColor)

		binding.alphaSeekBar.progress = alpha
		binding.redSeekBar.progress = red
		binding.greenSeekBar.progress = green
		binding.blueSeekBar.progress = blue

		val listener = object : SeekBar.OnSeekBarChangeListener {
			override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
				if (!isUpdatingFromEditText) {
					isUpdatingFromSeekBar = true
					currentColor = Color.argb(
						binding.alphaSeekBar.progress,
						binding.redSeekBar.progress,
						binding.greenSeekBar.progress,
						binding.blueSeekBar.progress
					)
					updatePreview()
					isUpdatingFromSeekBar = false
				}
			}
			override fun onStartTrackingTouch(seekBar: SeekBar?) {}
			override fun onStopTrackingTouch(seekBar: SeekBar?) {}
		}

		binding.alphaSeekBar.setOnSeekBarChangeListener(listener)
		binding.redSeekBar.setOnSeekBarChangeListener(listener)
		binding.greenSeekBar.setOnSeekBarChangeListener(listener)
		binding.blueSeekBar.setOnSeekBarChangeListener(listener)
	}

	private fun setupHexInput() {
		binding.colorHexValue.addTextChangedListener(object : TextWatcher {
			override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

			override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

			override fun afterTextChanged(s: Editable?) {
				if (!isUpdatingFromSeekBar && s != null) {
					val hexString = s.toString().trim()
					if (isValidHexColor(hexString)) {
						try {
							isUpdatingFromEditText = true
							currentColor = Color.parseColor(hexString)
							updateSeekBarsFromColor()
							binding.colorPreview.setBackgroundColor(currentColor)
							isUpdatingFromEditText = false
						} catch (e: IllegalArgumentException) {
							// Ignore invalid color input.
						}
					}
				}
			}
		})
	}

	private fun isValidHexColor(hex: String): Boolean {
		return hex.matches(Regex("^#([0-9A-Fa-f]{8}|[0-9A-Fa-f]{6})$"))
	}

	private fun updateSeekBarsFromColor() {
		binding.alphaSeekBar.progress = Color.alpha(currentColor)
		binding.redSeekBar.progress = Color.red(currentColor)
		binding.greenSeekBar.progress = Color.green(currentColor)
		binding.blueSeekBar.progress = Color.blue(currentColor)
	}

	private fun updatePreview() {
		binding.colorPreview.setBackgroundColor(currentColor)
		if (!isUpdatingFromEditText) {
			binding.colorHexValue.setText(String.format("#%08X", currentColor))
		}
	}
}