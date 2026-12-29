package com.habitvault.app.data.reminder

import android.content.Context

class ExactAlarmPromptStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun hasPrompted(): Boolean = prefs.getBoolean(KEY_PROMPTED, false)

    fun markPrompted() {
        setPrompted(true)
    }

    fun setPrompted(prompted: Boolean) {
        prefs.edit().putBoolean(KEY_PROMPTED, prompted).apply()
    }

    companion object {
        private const val PREFS_NAME = "exact_alarm_prompt_prefs"
        private const val KEY_PROMPTED = "has_prompted_exact_alarm"
    }
}
