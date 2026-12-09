package com.example.focusshield

import org.json.JSONObject
import java.util.Calendar

/** days: bit 0 = Sunday ... bit 6 = Saturday. Times are minutes after midnight. */
data class Schedule(
    val id: Long,
    val days: Int,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean = true
) {
    private fun on(d: Int) = (days and (1 shl d)) != 0

    fun isActive(now: Calendar): Boolean {
        if (!enabled) return false
        val day = now.get(Calendar.DAY_OF_WEEK) - 1
        val prev = (day + 6) % 7
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return if (startMin < endMin) {
            on(day) && m >= startMin && m < endMin
        } else { // overnight, e.g. 22:00 - 06:00
            (on(day) && m >= startMin) || (on(prev) && m < endMin)
        }
    }

    fun daysLabel(): String {
        val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        return when (days) {
            127 -> "Every day"
            62 -> "Mon\u2013Fri"
            65 -> "Weekends"
            else -> names.filterIndexed { i, _ -> on(i) }.joinToString(", ")
        }
    }

    fun timeLabel(): String {
        val t = "%02d:%02d \u2013 %02d:%02d".format(startMin / 60, startMin % 60, endMin / 60, endMin % 60)
        return if (endMin < startMin) "$t (overnight)" else t
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("days", days).put("start", startMin)
        .put("end", endMin).put("enabled", enabled)

    companion object {
        fun fromJson(o: JSONObject) = Schedule(
            o.getLong("id"), o.getInt("days"), o.getInt("start"),
            o.getInt("end"), o.optBoolean("enabled", true)
        )
    }
}
