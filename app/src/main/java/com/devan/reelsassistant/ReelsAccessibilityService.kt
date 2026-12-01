package com.devan.reelsassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ReelsAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    private val prefs by lazy {
        getSharedPreferences("reels_settings", MODE_PRIVATE)
    }

    private var nextScrollAt = 0L
    private var gestureRunning = false
    private var likedCurrentReel = false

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
                likedCurrentReel = false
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
        if (!prefs.getBoolean("running", false)) return
        if (!prefs.getBoolean("auto_like_enabled", false)) return
        if (likedCurrentReel) return

        val root = rootInActiveWindow ?: return
        try {
            // Jangan bertindak jika window aktif bukan milik Instagram.
            if (root.packageName?.toString() != "com.instagram.android") return

            fun hasReelsViewer(node: AccessibilityNodeInfo, depth: Int): Boolean {
                if (depth > 24) return false
                val id = node.viewIdResourceName.orEmpty()
                if (id.endsWith(":id/clips_viewer_view_pager") ||
                    id.endsWith(":id/root_clips_layout")) return true

                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    val found = try {
                        hasReelsViewer(child, depth + 1)
                    } finally {
                        child.recycle()
                    }
                    if (found) return true
                }
                return false
            }

            fun clickConfirmedUnliked(node: AccessibilityNodeInfo, depth: Int): Boolean {
                if (depth > 24) return false

                val id = node.viewIdResourceName.orEmpty()
                val isLikeButton = id.endsWith(":id/like_button")
                val label = node.contentDescription?.toString()?.trim().orEmpty()

                // Hanya label persis "Suka" yang diizinkan.
                // Label selain itu, status selected, atau kondisi ambigu: SKIP.
                if (isLikeButton &&
                    label == "Suka" &&
                    !node.isSelected &&
                    node.isEnabled &&
                    node.isVisibleToUser &&
                    node.isClickable
                ) {
                    val clicked = node.performAction(
                        AccessibilityNodeInfo.ACTION_CLICK
                    )
                    if (clicked) {
                        likedCurrentReel = true
                        return true
                    }
                    return false
                }

                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    val clicked = try {
                        clickConfirmedUnliked(child, depth + 1)
                    } finally {
                        child.recycle()
                    }
                    if (clicked) return true
                }
                return false
            }

            if (!hasReelsViewer(root, 0)) return
            clickConfirmedUnliked(root, 0)

        } catch (_: Exception) {
            // Fail closed: jika UI tidak terbaca, jangan klik.
        } finally {
            root.recycle()
        }
    }

    override fun onInterrupt() {
        prefs.edit().putBoolean("running", false).apply()
        handler.removeCallbacks(engine)
        gestureRunning = false
        likedCurrentReel = false
    }

    override fun onDestroy() {
        handler.removeCallbacks(engine)
        super.onDestroy()
    }
}
