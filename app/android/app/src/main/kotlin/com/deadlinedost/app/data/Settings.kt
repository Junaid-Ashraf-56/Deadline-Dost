package com.deadlinedost.app.data

import android.content.Context
import android.content.SharedPreferences

class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("deadline_dost_prefs", Context.MODE_PRIVATE)

    var apiUrl: String?
        get() = prefs.getString("api_url", null)
        set(value) = prefs.edit().putString("api_url", value).apply()

    var accessCode: String?
        get() = prefs.getString("access_code", null)
        set(value) = prefs.edit().putString("access_code", value).apply()

    var workerError: String?
        get() = prefs.getString("worker_error", null)
        set(value) = prefs.edit().putString("worker_error", value).apply()
}
