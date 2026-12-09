package com.example.focusshield

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
class BlockerService : AccessibilityService() {

    private var lastScan = 0L
    private var lastAction = 0L
    private var lastCapture = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val trailingScan = Runnable { scanContent() }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return


        // 1) Whole-app blocking (focus session or schedule)
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            Prefs.isBlockingNow(this) && pkg in Prefs.blocked(this)
        ) {
            Prefs.markToday(this)
            startActivity(
                Intent(this, BlockActivity::class.java)
                    .putExtra("pkg", pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            return
        }

        // 2) Content blocking (Shorts, Reels, search...) - always on when switched on
        if (pkg !in ContentRules.watched) return
        if (Prefs.enabledRules(this).isEmpty()) return

        // Tapping or focusing a text box (like Telegram's search bar): react immediately
        val type = event.eventType
        val src = event.source
        val label = ((src?.text?.toString() ?: "") + "|" +
            (src?.contentDescription?.toString() ?: "") + "|" +
            (src?.hintText?.toString() ?: "")).lowercase()


        // X (Twitter): block the Explore tab when it is tapped (X doesn't mark the selected tab)
        if (pkg in ContentRules.TWITTER && "x_search" in Prefs.enabledRules(this) &&
            type == AccessibilityEvent.TYPE_VIEW_CLICKED && label.contains("explore")
        ) {
            blockNow("X search", pkg)
            return
        }
        val tapped = (type == AccessibilityEvent.TYPE_VIEW_CLICKED || type == AccessibilityEvent.TYPE_VIEW_FOCUSED) &&
            src != null &&
            ((src.className?.toString() ?: "").endsWith("EditText"))
        if (tapped) {
            handler.removeCallbacks(trailingScan)
            scanContent(true)
            return
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastScan >= 600) {
            handler.removeCallbacks(trailingScan)
            scanContent()
        } else {
            // Too soon: scan again shortly so the final screen is never missed
            handler.removeCallbacks(trailingScan)
            handler.postDelayed(trailingScan, 400)
        }
    }

    private fun blockNow(hit: String, pkg: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAction < 1500) return
        lastAction = now
        Prefs.setLastTrigger(this, hit)
        Prefs.markToday(this)
        Toast.makeText(applicationContext, "Blocked: $hit", Toast.LENGTH_SHORT).show()
        handler.postDelayed({
            val r = rootInActiveWindow
            if (r != null) leave(r, pkg) else performGlobalAction(GLOBAL_ACTION_BACK)
        }, 450)
    }
    private fun scanContent(tapped: Boolean = false) {
        lastScan = SystemClock.uptimeMillis()
        val enabled = Prefs.enabledRules(this)
        if (enabled.isEmpty()) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg !in ContentRules.watched) return

        val nodes = ArrayList<ContentRules.Info>()
        collect(root, nodes, 0)


        val hit = ContentRules.detect(pkg, nodes, enabled, Prefs.customKeywords(this), tapped) ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastAction < 1500) return
        lastAction = now

        Prefs.setLastTrigger(this, hit)
        Prefs.markToday(this)
        Toast.makeText(applicationContext, "Blocked: $hit", Toast.LENGTH_SHORT).show()
        if (pkg in ContentRules.TELEGRAM) closeTelegramSearch()
        else leave(root, pkg)
    }
    /** Press Back only while the search box is open, and stop as soon as it is closed. */
    private fun closeTelegramSearch(attempt: Int = 0) {
        val r = rootInActiveWindow ?: return
        val searching = findNode(r, 0) {
            it.isFocused && (it.className?.toString() ?: "").endsWith("EditText")
        } != null
        if (!searching || attempt >= 4) return
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ closeTelegramSearch(attempt + 1) }, 400)
    }

    /** Instagram: tap its Home tab (Back would close the whole app). Others: press Back. */
    private fun leave(root: AccessibilityNodeInfo, pkg: String) {
        if ((pkg in ContentRules.INSTAGRAM || pkg in ContentRules.TWITTER) && clickHomeTab(root)) return
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun clickHomeTab(root: AccessibilityNodeInfo): Boolean {
        val tab = findNode(root, 0) { n ->
            val id = n.viewIdResourceName ?: ""
            val d = n.contentDescription?.toString()?.lowercase() ?: ""
            id.contains("feed_tab") || d.startsWith("home")
        } ?: return false
        var cur: AccessibilityNodeInfo? = tab
        while (cur != null) {
            if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            cur = cur.parent
        }
        return false
    }

    private fun findNode(
        node: AccessibilityNodeInfo?, depth: Int, test: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node == null || depth > 30) return null
        if (test(node)) return node
        for (i in 0 until node.childCount) {
            val r = findNode(node.getChild(i), depth + 1, test)
            if (r != null) return r
        }
        return null
    }

    private fun collect(node: AccessibilityNodeInfo?, out: MutableList<ContentRules.Info>, depth: Int) {
        if (node == null || out.size >= 500 || depth > 30) return
        out.add(
            ContentRules.Info(
                node.viewIdResourceName ?: "",
                (node.text?.toString() ?: "").take(200).lowercase(),
                (node.contentDescription?.toString() ?: "").take(200).lowercase(),
                node.className?.toString() ?: "",
                (node.hintText?.toString() ?: "").take(100).lowercase(),
                node.isSelected,
                node.isFocused
            )
        )
        for (i in 0 until node.childCount) collect(node.getChild(i), out, depth + 1)
    }

    private fun dump(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 30 || sb.length > 6000) return
        val id = (node.viewIdResourceName ?: "").substringAfter(":id/")
        val t = (node.text?.toString() ?: "").take(40)
        val d = (node.contentDescription?.toString() ?: "").take(40)
        val h = (node.hintText?.toString() ?: "").take(40)
        if (id.isNotEmpty() || t.isNotEmpty() || d.isNotEmpty() || h.isNotEmpty()) {
            sb.append("id=").append(id).append(" | t=").append(t).append(" | d=").append(d)
            if (h.isNotEmpty()) sb.append(" | hint=").append(h)
            sb.append(" | ").append((node.className?.toString() ?: "").substringAfterLast('.'))
            if (node.isSelected) sb.append(" | SELECTED")
            sb.append('\n')
        }
        for (i in 0 until node.childCount) dump(node.getChild(i), sb, depth + 1)
    }

    override fun onInterrupt() {}
}
