package com.antigem.poolaim

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.view.WindowManager

class ControlPanelView(
    context: Context,
    private val windowManager: WindowManager,
    private val windowParams: WindowManager.LayoutParams,
    private val onModeChanged: (PoolOverlayView.AppMode) -> Unit,
    private val onAutoFit: () -> Unit,
    private val onSwap: () -> Unit
) : LinearLayout(context) {

    private var currentMode = PoolOverlayView.AppMode.EDITING
    private val modeButton: Button

    init {
        orientation = HORIZONTAL
        setBackgroundColor(Color.argb(230, 24, 26, 33))
        setPadding(12, 8, 12, 8)
        elevation = 16f

        modeButton = Button(context).apply {
            text = "🔓 Edit"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#4CD964"))
            textSize = 13f
            setOnClickListener {
                currentMode = when (currentMode) {
                    PoolOverlayView.AppMode.HOME -> PoolOverlayView.AppMode.PLAYING
                    PoolOverlayView.AppMode.PLAYING -> PoolOverlayView.AppMode.EDITING
                    PoolOverlayView.AppMode.EDITING -> PoolOverlayView.AppMode.HOME
                }
                updateButtonState()
                onModeChanged(currentMode)
            }
        }
        addView(modeButton)

        val fitButton = Button(context).apply {
            text = "📐 Fit"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(50, 255, 255, 255))
            textSize = 13f
            setOnClickListener { onAutoFit() }
        }
        addView(fitButton)

        val swapButton = Button(context).apply {
            text = "🔄 Swap"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(50, 255, 255, 255))
            textSize = 13f
            setOnClickListener { onSwap() }
        }
        addView(swapButton)
    }

    private fun updateButtonState() {
        when (currentMode) {
            PoolOverlayView.AppMode.HOME -> {
                modeButton.text = "🏠 Home"
                modeButton.setBackgroundColor(Color.parseColor("#8A90A2"))
            }
            PoolOverlayView.AppMode.PLAYING -> {
                modeButton.text = "🔒 Play"
                modeButton.setBackgroundColor(Color.parseColor("#00E5FF"))
            }
            PoolOverlayView.AppMode.EDITING -> {
                modeButton.text = "🔓 Edit"
                modeButton.setBackgroundColor(Color.parseColor("#4CD964"))
            }
        }
    }

    fun setMode(mode: PoolOverlayView.AppMode) {
        currentMode = mode
        updateButtonState()
    }
}
