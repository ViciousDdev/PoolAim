package com.antigem.poolaim

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class ConfigManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("pool_aim_prefs", Context.MODE_PRIVATE)

    fun saveConfig(
        tableRect: Quad<Float, Float, Float, Float>,
        p1: Point,
        p2: Point,
        marker: Point,
        lastTarget: String,
        flags: Map<String, Boolean>,
        thickness: Int,
        opacity: Float,
        colorRgb: Triple<Int, Int, Int>
    ) {
        val json = JSONObject().apply {
            put("table_rect", org.json.JSONArray(listOf(tableRect.left, tableRect.top, tableRect.right, tableRect.bottom)))
            put("p1", org.json.JSONArray(listOf(p1.first, p1.second)))
            put("p2", org.json.JSONArray(listOf(p2.first, p2.second)))
            put("marker", org.json.JSONArray(listOf(marker.first, marker.second)))
            put("last_target", lastTarget)
            put("toggles", JSONObject(flags as Map<String, Any>))
            put("thickness", thickness)
            put("opacity", opacity.toDouble())
            put("color", org.json.JSONArray(listOf(colorRgb.first, colorRgb.second, colorRgb.third)))
        }
        prefs.edit().putString("config_json", json.toString()).apply()
    }

    fun loadConfig(): ConfigData? {
        val str = prefs.getString("config_json", null) ?: return null
        return try {
            val json = JSONObject(str)
            val tr = json.getJSONArray("table_rect")
            val tableRect = Quad(tr.getDouble(0).toFloat(), tr.getDouble(1).toFloat(), tr.getDouble(2).toFloat(), tr.getDouble(3).toFloat())

            val p1Arr = json.getJSONArray("p1")
            val p1 = Pair(p1Arr.getDouble(0).toFloat(), p1Arr.getDouble(1).toFloat())

            val p2Arr = json.getJSONArray("p2")
            val p2 = Pair(p2Arr.getDouble(0).toFloat(), p2Arr.getDouble(1).toFloat())

            val mArr = json.getJSONArray("marker")
            val marker = Pair(mArr.getDouble(0).toFloat(), mArr.getDouble(1).toFloat())

            val lastTarget = json.optString("last_target", "p2")

            val togglesObj = json.optJSONObject("toggles")
            val flags = mutableMapOf<String, Boolean>()
            if (togglesObj != null) {
                for (key in togglesObj.keys()) {
                    flags[key] = togglesObj.getBoolean(key)
                }
            }

            val thickness = json.optInt("thickness", 3)
            val opacity = json.optDouble("opacity", 0.95).toFloat()

            val cArr = json.optJSONArray("color")
            val color = if (cArr != null && cArr.length() >= 3) {
                Triple(cArr.getInt(0), cArr.getInt(1), cArr.getInt(2))
            } else {
                Triple(255, 255, 255)
            }

            ConfigData(tableRect, p1, p2, marker, lastTarget, flags, thickness, opacity, color)
        } catch (e: Exception) {
            null
        }
    }
}

data class ConfigData(
    val tableRect: Quad<Float, Float, Float, Float>,
    val p1: Point,
    val p2: Point,
    val marker: Point,
    val lastTarget: String,
    val flags: Map<String, Boolean>,
    val thickness: Int,
    val opacity: Float,
    val color: Triple<Int, Int, Int>
)
