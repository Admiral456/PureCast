package com.admiral456.purecast.settings

import android.content.Context

/** Stores small user-facing preferences without adding a database dependency. */
class PureCastPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_FILE,
        Context.MODE_PRIVATE
    )

    fun appearanceMode(): AppearanceMode =
        AppearanceMode.fromPreference(preferences.getString(KEY_APPEARANCE_MODE, null))

    fun setAppearanceMode(mode: AppearanceMode) {
        preferences.edit().putString(KEY_APPEARANCE_MODE, mode.preferenceValue).apply()
    }

    private companion object {
        const val PREFERENCES_FILE = "purecast_preferences"
        const val KEY_APPEARANCE_MODE = "appearance_mode"
    }
}

