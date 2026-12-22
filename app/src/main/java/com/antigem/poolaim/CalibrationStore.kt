package com.antigem.poolaim

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object CalibrationStore {
    private const val PREF_NAME = "pool_aim_calibration"
    private const val KEY_POCKETS = "pockets"

    fun savePockets(context: Context, pockets: List<Pt>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        for (p in pockets) {
            val obj = JSONObject().apply {
                put("x", p.x)
                put("y", p.y)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_POCKETS, arr.toString()).apply()
    }

    fun loadPockets(context: Context): List<Pt> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val str = prefs.getString(KEY_POCKETS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(str)
            val list = mutableListOf<Pt>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(Pt(obj.getDouble("x").toFloat(), obj.getDouble("y").toFloat()))
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun hasCalibration(context: Context): Boolean = loadPockets(context).isNotEmpty()
}
