package com.sarotech.imgart.ui

import android.view.View
import android.widget.SeekBar
import android.widget.TextView

class SubToolBarController(
    private val container: View,
    private val titleView: TextView,
    private val intensitySeek: SeekBar,
    private val onIntensityChanged: (ImgArtTool, Float) -> Unit
) {
    private var activeTool: ImgArtTool = ImgArtTool.ENHANCE

    init {
        intensitySeek.max = 100
        intensitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) onIntensityChanged(activeTool, progress / 100f)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    fun showForTool(tool: ImgArtTool, initialValue: Float = 0.5f) {
        activeTool = tool
        container.visibility = if (tool == ImgArtTool.LENS) View.GONE else View.VISIBLE
        titleView.text = "${tool.title} • Live Adjust"
        intensitySeek.progress = (initialValue.coerceIn(0f, 1f) * 100).toInt()
    }
}
