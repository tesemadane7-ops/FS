package com.example.focusshield

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private val cBg = Color.parseColor("#F4F6FB")
    private val cInk = Color.parseColor("#111827")
    private val cMuted = Color.parseColor("#6B7280")
    private val cDanger = Color.parseColor("#DC2626")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private lateinit var content: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun lockedToast() = toast("Locked until the session ends")

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(cBg)

        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(8), dp(16), dp(16), dp(8))
        val back = tv("\u2190", 26f, cInk)
        back.setPadding(dp(12), dp(4), dp(16), dp(4))
        back.setOnClickListener { finish() }
        bar.addView(back)
        bar.addView(tv("Settings", 22f, cInk, true))
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))

        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16), 0, dp(16), dp(24))
        val scroll = ScrollView(this)
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        render()
    }

    // ---------- building the screen ----------
    private fun section(title: String): LinearLayout {
        content.addView(
            tv(title.uppercase(), 12f, cMuted, true),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18); bottomMargin = dp(6); leftMargin = dp(6) }
        )
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() }
        content.addView(card, LinearLayout.LayoutParams(MATCH, WRAP))
        return card
    }

    private fun divider(parent: LinearLayout) {
        val v = View(this)
        v.setBackgroundColor(Color.parseColor("#EEF0F4"))
        parent.addView(v, LinearLayout.LayoutParams(MATCH, dp(1)).apply { leftMargin = dp(16) })
    }

    private fun item(
        parent: LinearLayout, title: String, value: String?, hint: String? = null,
        danger: Boolean = false, onClick: () -> Unit
    ) {
        val r = LinearLayout(this)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(16), dp(14), dp(16), dp(14))
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(tv(title, 16f, if (danger) cDanger else cInk))
        if (hint != null) left.addView(tv(hint, 12f, cMuted))
        r.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        if (value != null) r.addView(tv(value, 14f, cMuted))
        r.setOnClickListener { onClick() }
        parent.addView(r)
    }

    private fun render() {
        content.removeAllViews()

        val general = section("General")
        item(general, "Currency symbol", Prefs.currency(this)) { pickCurrency() }
        divider(general)
        item(general, "Default focus length", "${Prefs.focusMinutes(this)} min") { pickLength() }
        divider(general)
        val secs = Prefs.bannerSecs(this)
        item(general, "Banner auto-change speed", if (secs == 0) "Off" else "${secs}s") { pickBannerSpeed() }

        val security = section("Security")
        item(security, if (Pin.has(this)) "Change PIN" else "Set PIN", if (Pin.has(this)) "\u2022\u2022\u2022\u2022" else "Not set") { changePin() }
        if (Pin.has(this)) {
            divider(security)
            item(security, "Remove PIN", null) { removePin() }
        }
        divider(security)
        item(security, "App protection", if (Prefs.appProtect(this)) "On" else "Off", "Ask for the PIN when opening FocusShield") { toggleProtect() }

        val data = section("Data")
        item(data, "Reset all data", null, null, true) { resetAll() }

        val about = section("About")
        item(about, "About FocusShield", null) { showAbout() }
    }

    // ---------- general ----------
    private fun pickCurrency() {
        val list = arrayOf("ETB - Birr", "\$ - Dollar", "\u20AC - Euro", "\u00A3 - Pound",  "\u20B9 - Rupee", "\u00A5 - Yen", "Custom \u2026")
        AlertDialog.Builder(this)
            .setTitle("Currency symbol")
            .setItems(list) { _, i ->
                if (i == list.size - 1) {
                    customCurrency()
                } else {
                    Prefs.setCurrency(this, list[i])
                    render()
                }
            }
            .show()
    }

    private fun customCurrency() {
        val input = EditText(this)
        input.hint = "e.g. KES"
        input.isSingleLine = true
        input.filters = arrayOf(InputFilter.LengthFilter(4))
        val box = LinearLayout(this)
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(input, LinearLayout.LayoutParams(MATCH, WRAP))
        AlertDialog.Builder(this)
            .setTitle("Custom currency")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) {
                    Prefs.setCurrency(this, t)
                    render()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickLength() {
        val values = intArrayOf(15, 25, 45, 60, 120, 480)
        AlertDialog.Builder(this)
            .setTitle("Default focus length")
            .setItems(arrayOf("15 minutes", "25 minutes", "45 minutes", "60 minutes","2 hours","8 hours")) { _, i ->
                Prefs.setFocusMinutes(this, values[i])
                render()
            }
            .show()
    }

    private fun pickBannerSpeed() {
        val values = intArrayOf(0, 3, 4, 6, 10)
        AlertDialog.Builder(this)
            .setTitle("Banner auto-change speed")
            .setItems(arrayOf("Off", "Every 3 seconds", "Every 4 seconds", "Every 6 seconds", "Every 10 seconds")) { _, i ->
                Prefs.setBannerSecs(this, values[i])
                render()
            }
            .show()
    }

    // ---------- security ----------
    private fun changePin() {
        if (Pin.has(this)) {
            askPin(this, "Enter current PIN", true, onOk = { newPin() })
        } else {
            newPin()
        }
    }

    private fun newPin() {
        askNewPin(this, "Choose a PIN") { pin ->
            Pin.set(this, pin)
            toast("PIN saved")
            render()
        }
    }

    private fun removePin() {
        if (Prefs.isLocked(this)) {
            lockedToast()
            return
        }
        askPin(this, "Enter PIN to remove it", true, onOk = {
            Pin.clear(this)
            toast("PIN removed")
            render()
        })
    }

    private fun toggleProtect() {
        if (!Pin.has(this)) {
            toast("Set a PIN first")
            return
        }
        if (Prefs.appProtect(this)) {
            if (Prefs.isLocked(this)) {
                lockedToast()
                return
            }
            askPin(this, "Enter PIN to turn off", true, onOk = {
                Prefs.setAppProtect(this, false)
                render()
            })
        } else {
            Prefs.setAppProtect(this, true)
            toast("App protection is on")
            render()
        }
    }

    // ---------- data + about ----------
    private fun resetAll() {
        if (Prefs.isLocked(this)) {
            lockedToast()
            return
        }
        if (Pin.has(this)) {
            askPin(this, "Enter PIN to reset", true, onOk = { confirmReset() })
        } else {
            confirmReset()
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset all data?")
            .setMessage("This clears blocked apps, schedules, streaks, savings, added pictures and your PIN. It can't be undone.")
            .setPositiveButton("Reset everything") { _, _ ->
                getSharedPreferences("focusshield", MODE_PRIVATE).edit().clear().apply()
                java.io.File(filesDir, "banners").deleteRecursively()
                java.io.File(filesDir, "banner.jpg").delete()
                java.io.File(filesDir,"gallery").deleteRecursively()
                toast("All data reset")
                finish()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAbout() {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
        AlertDialog.Builder(this)
            .setTitle("FocusShield")
            .setMessage(
                "Version $version\n\n" +
                    "Blocks distracting apps and parts of apps (like Shorts or Reels) so you can stay focused, " +
                    "and tracks your streak and savings.\n\n" +
                    "To do this it uses an Accessibility Service that only checks which app and screen is open. " +
                    "Everything stays on your phone. Nothing is sent anywhere."
            )
            .setPositiveButton("OK", null)
            .show()
    }
}
