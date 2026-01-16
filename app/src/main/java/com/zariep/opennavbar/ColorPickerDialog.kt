package com.zariep.opennavbar

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.SeekBar
import com.zariep.opennavbar.databinding.DialogColorPickerBinding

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
        
        setButton(BUTTON_POSITIVE, "OK") { _, _ ->
            onColorSelected(currentColor)
        }
        setButton(BUTTON_NEGATIVE, "Cancel") { _, _ -> 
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
                            // Invalid color format, ignore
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