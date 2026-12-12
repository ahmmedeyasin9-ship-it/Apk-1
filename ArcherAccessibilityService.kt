package com.archer.ai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ArcherAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var instance: ArcherAccessibilityService? = null
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun global(action: Int) = performGlobalAction(action)

    fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findScrollable(root) ?: return false
        return node.performAction(
            if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )
    }

    private fun findScrollable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isScrollable) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            findScrollable(c)?.let { return it }
        }
        return null
    }

    private val h = android.os.Handler(android.os.Looper.getMainLooper())

    /** WhatsApp chat khulle Send button khuje chape; ~10 sec dhore chesta kore. */
    fun autoSend() {
        var tries = 0
        val r = object : Runnable {
            override fun run() {
                tries++
                if (trySend() || tries > 14) return
                h.postDelayed(this, 700)
            }
        }
        h.postDelayed(r, 1500)
    }

    private fun trySend(): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString() ?: ""
        if (!pkg.startsWith("com.whatsapp")) return false
        val byId = root.findAccessibilityNodeInfosByViewId("$pkg:id/send")
        for (n in byId) if (n.isEnabled && tap(n)) return true
        for (label in listOf("Send", "পাঠান", "পাঠাও")) {
            for (n in root.findAccessibilityNodeInfosByText(label)) {
                if (n.contentDescription?.toString().equals(label, true) && tap(n)) return true
            }
        }
        return false
    }

    private fun tap(n: AccessibilityNodeInfo): Boolean {
        var x: AccessibilityNodeInfo? = n
        while (x != null) {
            if (x.isClickable) return x.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            x = x.parent
        }
        return false
    }

    fun clickText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByText(text)
        for (n in nodes) {
            var x: AccessibilityNodeInfo? = n
            while (x != null) {
                if (x.isClickable) return x.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                x = x.parent
            }
        }
        return false
    }
}
