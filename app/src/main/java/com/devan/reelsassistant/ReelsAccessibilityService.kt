package com.devan.reelsassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class ReelsAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    private val prefs by lazy {
        getSharedPreferences("reels_settings", MODE_PRIVATE)
    }

    private var nextScrollAt = 0L
    private var gestureRunning = false

    private val engine = object : Runnable {
        override fun run() {
            try {
                val running = prefs.getBoolean("running", false)

                if (!running) {
                    gestureRunning = false
                    nextScrollAt = 0L
                    return
                }

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                    prefs.edit().putBoolean("running", false).apply()
                    return
                }

                val currentPackage =
                    rootInActiveWindow?.packageName?.toString()

                if (currentPackage != "com.instagram.android") {
                    nextScrollAt = 0L
                    return
                }

                val now = System.currentTimeMillis()
                val interval = prefs.getInt("interval", 5) * 1000L

                if (nextScrollAt == 0L) {
                    nextScrollAt = now + interval
                }

                if (now >= nextScrollAt && !gestureRunning) {
                    performScroll()
                    nextScrollAt = now + interval
                }

            } catch (_: Exception) {
                // Do not continue on an unexpected UI state.
            } finally {
                // Keep monitoring START/STOP while service is connected.
                handler.postDelayed(this, 500)
            }
        }
    }

    private fun performScroll() {
        if (gestureRunning) return

        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val startY = metrics.heightPixels * 0.80f
        val endY = metrics.heightPixels * 0.25f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }

        val stroke = GestureDescription.StrokeDescription(
            path, 0, 350
        )

        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        gestureRunning = true

        val callback = object : GestureResultCallback() {
            override fun onCompleted(
                gestureDescription: GestureDescription?
            ) {
                gestureRunning = false
                prefs.edit().putInt(
                    "count",
                    prefs.getInt("count", 0) + 1
                ).apply()
            }

            override fun onCancelled(
                gestureDescription: GestureDescription?
            ) {
                gestureRunning = false
            }
        }

        if (!dispatchGesture(gesture, callback, null)) {
            gestureRunning = false
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.removeCallbacks(engine)
        handler.post(engine)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // AUTO LIKE dinonaktifkan sementara sampai status Like Instagram
        // berhasil diverifikasi melalui Accessibility runtime.
        // Fail-closed: tidak menjalankan ACTION_CLICK.
        // Auto Scroll tetap dipertahankan.
        return
    }

    override fun onInterrupt() {
        prefs.edit().putBoolean("running", false).apply()
        handler.removeCallbacks(engine)
        gestureRunning = false
    }

    override fun onDestroy() {
        handler.removeCallbacks(engine)
        super.onDestroy()
    }
}
