package com.antigem.poolaim

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createProgrammaticLayout())
    }

    private fun createProgrammaticLayout(): android.view.View {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
            gravity = android.view.Gravity.CENTER_HORIZONTAL
        }

        val title = android.widget.TextView(this).apply {
            text = "🎱 Pool Aim Overlay"
            textSize = 28f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }
        layout.addView(title)

        val desc = android.widget.TextView(this).apply {
            text = "A precise, floating aiming assistant for 8 Ball Pool.\n\n" +
                    "1. Grant overlay permission.\n" +
                    "2. Start the floating overlay.\n" +
                    "3. Open 8 Ball Pool and align the table & balls."
            textSize = 16f
            setPadding(0, 0, 0, 48)
        }
        layout.addView(desc)

        val btnPermission = Button(this).apply {
            text = "1. Grant Overlay Permission"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } else {
                    Toast.makeText(this@MainActivity, "Permission already granted!", Toast.LENGTH_SHORT).show()
                }
            }
            setPadding(32, 24, 32, 24)
        }
        layout.addView(btnPermission)

        val spacer = android.view.View(this).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                32
            )
        }
        layout.addView(spacer)

        val btnStart = Button(this).apply {
            text = "2. Start Floating Overlay"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Please grant overlay permission first!", Toast.LENGTH_LONG).show()
                } else {
                    val intent = Intent(this@MainActivity, FloatingOverlayService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(intent)
                    } else {
                        startService(intent)
                    }
                    Toast.makeText(this@MainActivity, "Overlay started! Open 8 Ball Pool.", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            setPadding(32, 24, 32, 24)
        }
        layout.addView(btnStart)

        val btnStop = Button(this).apply {
            text = "Stop Overlay"
            setOnClickListener {
                stopService(Intent(this@MainActivity, FloatingOverlayService::class.java))
                Toast.makeText(this@MainActivity, "Overlay stopped.", Toast.LENGTH_SHORT).show()
            }
            setPadding(32, 24, 32, 24)
        }
        layout.addView(btnStop)

        return layout
    }
}
