package com.deadlinedost.app.data

import android.content.Context
import android.content.SharedPreferences

class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("deadline_dost_prefs", Context.MODE_PRIVATE)

    var apiBaseUrl: String?
        get() = prefs.getString("api_base_url", null)
        set(value) = prefs.edit().putString("api_base_url", value).apply()

    fun clearLegacyApiSettings() {
        prefs.edit()
            .remove("api_url")
            .remove("access_code")
            .apply()
    }

    var workerError: String?
        get() = prefs.getString("worker_error", null)
        set(value) = prefs.edit().putString("worker_error", value).apply()
}
