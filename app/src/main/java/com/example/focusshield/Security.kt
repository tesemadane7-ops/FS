package com.example.focusshield

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import java.security.MessageDigest

/** Remembers when the app was last on screen, so the PIN is only asked after 30 seconds away. */
object Lock {
    var lastActive = 0L
}

object Pin {
    private fun sp(c: Context) = c.getSharedPreferences("focusshield", Context.MODE_PRIVATE)

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest(("focusshield-$pin").toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun has(c: Context) = sp(c).getString("pin", null) != null
    fun set(c: Context, pin: String) = sp(c).edit().putString("pin", hash(pin)).apply()
    fun check(c: Context, pin: String) = hash(pin) == sp(c).getString("pin", null)
    fun clear(c: Context) = sp(c).edit().remove("pin").putBoolean("appProtect", false).apply()
}

private fun pinField(a: Activity, hint: String): EditText {
    val e = EditText(a)
    e.hint = hint
    e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
    e.filters = arrayOf(InputFilter.LengthFilter(8))
    e.isSingleLine = true
    e.gravity = Gravity.CENTER
    e.textSize = 20f
    return e
}

private fun padBox(a: Activity): LinearLayout {
    val pad = (20 * a.resources.displayMetrics.density).toInt()
    val b = LinearLayout(a)
    b.orientation = LinearLayout.VERTICAL
    b.setPadding(pad, pad / 2, pad, 0)
    return b
}

/** Asks for the PIN. Calls onOk when it is right, onCancel if the person gives up. */
fun askPin(a: Activity, title: String, cancelable: Boolean, onOk: () -> Unit, onCancel: () -> Unit = {}) {
    val input = pinField(a, "PIN")
    val box = padBox(a)
    box.addView(input)
    val d = AlertDialog.Builder(a)
        .setTitle(title)
        .setView(box)
        .setPositiveButton("OK", null)
        .setNegativeButton("Cancel", null)
        .setCancelable(cancelable)
        .create()
    d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    d.setOnCancelListener { onCancel() }
    d.show()
    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        if (Pin.check(a, input.text.toString())) {
            d.dismiss()
            onOk()
        } else {
            input.setText("")
            input.error = "Wrong PIN"
        }
    }
    d.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { d.cancel() }
}

/** Asks for a new PIN twice (4 to 8 digits). */
fun askNewPin(a: Activity, title: String, onSet: (String) -> Unit) {
    val p1 = pinField(a, "New PIN (4-8 digits)")
    val p2 = pinField(a, "Repeat PIN")
    val box = padBox(a)
    box.addView(p1)
    box.addView(p2)
    val d = AlertDialog.Builder(a)
        .setTitle(title)
        .setView(box)
        .setPositiveButton("Save", null)
        .setNegativeButton("Cancel", null)
        .create()
    d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    d.show()
    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val x = p1.text.toString()
        if (x.length < 4) {
            p1.error = "Use 4 to 8 digits"
        } else if (x != p2.text.toString()) {
            p2.error = "PINs don't match"
        } else {
            d.dismiss()
            onSet(x)
        }
    }
}
