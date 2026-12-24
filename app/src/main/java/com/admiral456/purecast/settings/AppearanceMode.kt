package com.admiral456.purecast.settings

/** User-selectable color scheme for the PureCast interface. */
enum class AppearanceMode(val title: String, val preferenceValue: String) {
    SYSTEM("Podle systému", "system"),
    LIGHT("Světlý", "light"),
    DARK("Tmavý", "dark");

    fun usesDarkColors(systemIsDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemIsDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromPreference(value: String?): AppearanceMode =
            entries.firstOrNull { it.preferenceValue == value } ?: SYSTEM
    }
}

