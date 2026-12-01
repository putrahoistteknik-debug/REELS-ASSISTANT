package com.devan.reelsassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.util.Log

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
        if (event?.packageName?.toString() != "com.instagram.android") return

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return

        if (!prefs.getBoolean("capture_tree_requested", false)) return

        val root = rootInActiveWindow ?: return
        val output = StringBuilder()
        var visited = 0

        fun inspect(node: AccessibilityNodeInfo, depth: Int) {
            if (visited >= 300 || depth > 25 || output.length >= 45000) return
            visited++

            val indent = "  ".repeat(depth)
            output.append(indent)
                .append("NODE ").append(visited)
                .append(" class=").append(node.className)
                .append(" text=").append(node.text)
                .append(" description=").append(node.contentDescription)
                .append(" viewId=").append(node.viewIdResourceName)
                .append(" clickable=").append(node.isClickable)
                .append(" selected=").append(node.isSelected)
                .append(" checked=").append(node.isChecked)
                .append(" enabled=").append(node.isEnabled)
                .append(" focusable=").append(node.isFocusable)
                .append(" visible=").append(node.isVisibleToUser)
                .append(" actions=").append(node.actionList.map { it.id })
                .append("\n")

            for (i in 0 until node.childCount) {
                if (visited >= 300 || output.length >= 45000) break
                val child = node.getChild(i) ?: continue
                try {
                    inspect(child, depth + 1)
                } finally {
                    child.recycle()
                }
            }
        }

        try {
            output.append("PACKAGE: ").append(event.packageName).append("\n")
            output.append("EVENT TYPE: ").append(event.eventType).append("\n")
            inspect(root, 0)

            prefs.edit()
                .putString(
                    "latest_accessibility_tree",
                    "CAPTURE TIME: " + System.currentTimeMillis() +
                        "\nNODES: " + visited +
                        "\n\n" + output.toString()
                )
                .putBoolean("capture_tree_requested", false)
                .apply()

            Log.d("REELS_LIKE_DIAG", "Accessibility tree captured: $visited nodes")
        } catch (e: Exception) {
            Log.e("REELS_LIKE_DIAG", "Tree capture failed", e)
        } finally {
            root.recycle()
        }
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
