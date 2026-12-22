package com.antigem.poolaim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class FloatingOverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "PoolAimOverlayChannel"
        const val NOTIFICATION_ID = 1337
    }

    private var windowManager: WindowManager? = null
    private var overlayView: PoolOverlayView? = null
    private var controlPanel: ControlPanelView? = null
    private lateinit var overlayParams: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val notification: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Pool Aim Active")
                .setContentText("Aim overlay is running.")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Pool Aim Active")
                .setContentText("Aim overlay is running.")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .build()
        }

        startForeground(NOTIFICATION_ID, notification)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        // 1. Aiming Overlay Window (Starts touchable in EDITING mode)
        overlayView = PoolOverlayView(
            this,
            onMinimize = { stopSelf() },
            onModeChanged = { mode ->
                updateOverlayTouchability(mode)
                controlPanel?.setMode(mode)
            }
        )

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        overlayParams.gravity = Gravity.TOP or Gravity.START
        windowManager?.addView(overlayView, overlayParams)

        // 2. Control Panel Window (Always touchable, floating at top-left)
        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        panelParams.gravity = Gravity.TOP or Gravity.START
        panelParams.x = 40
        panelParams.y = 40

        controlPanel = ControlPanelView(
            this, windowManager!!, panelParams,
            onModeChanged = { mode ->
                overlayView?.currentMode = mode
                overlayView?.toast("Mode: $mode")
                updateOverlayTouchability(mode)
                overlayView?.invalidate()
            },
            onAutoFit = { overlayView?.autoFitTable() },
            onSwap = { overlayView?.swapBalls() }
        )
        windowManager?.addView(controlPanel, panelParams)
    }

    private fun updateOverlayTouchability(mode: PoolOverlayView.AppMode) {
        if (windowManager == null || overlayView == null) return
        if (mode == PoolOverlayView.AppMode.EDITING) {
            // EDITING mode: overlay is touchable to move table and balls
            overlayParams.flags = overlayParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            // PLAYING or HOME mode: click-through enabled (touches pass to 8 Ball Pool)
            overlayParams.flags = overlayParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        try {
            windowManager?.updateViewLayout(overlayView, overlayParams)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pool Aim Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        controlPanel?.let { runCatching { windowManager?.removeView(it) } }
    }
}
