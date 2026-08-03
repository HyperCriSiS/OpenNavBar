package com.zariep.opennavbar

import android.content.Context
import android.util.AttributeSet
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.SeekBar
import androidx.preference.SeekBarPreference
import androidx.preference.PreferenceViewHolder

class EditableSeekBarPreference @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null
) : SeekBarPreference(context, attrs) {

	init {
		layoutResource = R.layout.preference_editable_seekbar
		showSeekBarValue = false
	}

	override fun onBindViewHolder(holder: PreferenceViewHolder) {
		super.onBindViewHolder(holder)

		val seekBar = holder.itemView.findViewById<SeekBar>(R.id.seekbar) ?: return
		val input = holder.itemView.findViewById<EditText>(R.id.seekbar_value_input) ?: return

		input.setText(value.toString())

		seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
			override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
				val actual = progress + min
				if (fromUser) input.setText(actual.toString())
			}
			override fun onStartTrackingTouch(sb: SeekBar) {}
			override fun onStopTrackingTouch(sb: SeekBar) {
				val actual = seekBar.progress + min
				if (callChangeListener(actual)) value = actual
			}
		})
		fun commitInput() {
			val typed = input.text.toString().toIntOrNull()
			if (typed != null) {
				val clamped = typed.coerceIn(min, max)
				input.setText(clamped.toString())
				if (callChangeListener(clamped)) value = clamped
					seekBar.progress = clamped - min
			} else {
				input.setText(value.toString()) // Restore the previous value after invalid input.
			}
		}

		input.setOnEditorActionListener { _, actionId, _ ->
			if (actionId == EditorInfo.IME_ACTION_DONE) {
				commitInput()
				val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
				imm.hideSoftInputFromWindow(input.windowToken, 0)
				input.clearFocus()
				true
			} else false
		}

		input.setOnFocusChangeListener { _, hasFocus ->
			if (!hasFocus) commitInput()
		}

		// Allow editing through a long press.
		holder.itemView.setOnLongClickListener {
			input.requestFocus()
			input.selectAll()
			val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
			imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
			true
		}
	}
}