package com.devan.reelsassistant

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Typeface

class MainActivity : Activity() {

    private val prefs by lazy {
        getSharedPreferences("reels_settings", MODE_PRIVATE)
    }

    private lateinit var status: TextView
    private lateinit var counter: TextView
    private lateinit var spinner: Spinner
    private lateinit var autoLikeSwitch: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 35, 32, 35)
        }

        val title = TextView(this).apply {
            text = "REELS ASSISTANT"
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "INSTAGRAM AUTO SCROLL V1.0"
            textSize = 13f
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 35, 0, 20)
        }

        val label = TextView(this).apply {
            text = "INTERVAL SCROLL"
            textSize = 15f
            gravity = Gravity.CENTER
        }

        spinner = Spinner(this)
        val intervals = listOf("5 detik", "10 detik", "15 detik", "30 detik")
        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            intervals
        )

        val saved = prefs.getInt("interval", 5)
        spinner.setSelection(
            listOf(5, 10, 15, 30).indexOf(saved).coerceAtLeast(0)
        )

        spinner.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    prefs.edit().putInt(
                        "interval",
                        listOf(5, 10, 15, 30)[position]
                    ).apply()
                }
            }

        autoLikeSwitch = Switch(this).apply {
            text = "AUTO LIKE (DIAGNOSTIK - BELUM AKTIF)"
            isChecked = prefs.getBoolean("auto_like_enabled", false)
            setOnCheckedChangeListener { _, enabled ->
                prefs.edit()
                    .putBoolean("auto_like_enabled", enabled)
                    .apply()
            }
        }

        counter = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 25, 0, 25)
        }

        val start = Button(this).apply {
            text = "START AUTO SCROLL"
            setOnClickListener {
                prefs.edit().putBoolean("running", true).apply()
                updateUI()
            }
        }

        val stop = Button(this).apply {
            text = "STOP"
            setOnClickListener {
                prefs.edit()
                    .putBoolean("running", false)
                    .putBoolean("auto_like_enabled", false)
                    .apply()
                autoLikeSwitch.isChecked = false
                updateUI()
            }
        }

        val accessibility = Button(this).apply {
            text = "AKTIFKAN ACCESSIBILITY"
            setOnClickListener {
                startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                )
            }
        }

        val captureButton = Button(this).apply {
            text = "MULAI CAPTURE STRUKTUR INSTAGRAM"
            setOnClickListener {
                prefs.edit().putBoolean("capture_tree_requested", true).apply()
                Toast.makeText(
                    this@MainActivity,
                    "Capture disiapkan. Buka Instagram Reels.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val resultButton = Button(this).apply {
            text = "LIHAT HASIL DIAGNOSTIK"
            setOnClickListener {
                val result = prefs.getString(
                    "latest_accessibility_tree",
                    "Belum ada hasil capture."
                ) ?: "Belum ada hasil capture."

                val scroll = ScrollView(this@MainActivity)
                val content = TextView(this@MainActivity).apply {
                    text = result
                    textSize = 12f
                    setPadding(24, 20, 24, 20)
                }
                scroll.addView(content)

                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("HASIL ACCESSIBILITY TREE")
                    .setView(scroll)
                    .setPositiveButton("TUTUP", null)
                    .show()
            }
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(status)
        layout.addView(label)
        layout.addView(spinner)
        layout.addView(autoLikeSwitch)
        layout.addView(counter)
        layout.addView(start)
        layout.addView(stop)
        layout.addView(accessibility)
        layout.addView(captureButton)
        layout.addView(resultButton)

        setContentView(layout)
        updateUI()
    }

    private fun updateUI() {
        val running = prefs.getBoolean("running", false)
        status.text = if (running) "STATUS: STARTED" else "STATUS: STOPPED"
        counter.text = "TOTAL SCROLL: ${prefs.getInt("count", 0)}"
    }

    override fun onResume() {
        super.onResume()
        updateUI()
    }
}
