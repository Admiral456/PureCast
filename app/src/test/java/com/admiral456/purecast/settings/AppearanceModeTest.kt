package com.admiral456.purecast.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceModeTest {
    @Test
    fun systemModeFollowsTheDeviceTheme() {
        assertTrue(AppearanceMode.SYSTEM.usesDarkColors(systemIsDark = true))
        assertFalse(AppearanceMode.SYSTEM.usesDarkColors(systemIsDark = false))
    }

    @Test
    fun explicitModesIgnoreTheDeviceTheme() {
        assertFalse(AppearanceMode.LIGHT.usesDarkColors(systemIsDark = true))
        assertTrue(AppearanceMode.DARK.usesDarkColors(systemIsDark = false))
    }

    @Test
    fun storedValuesRestoreModeAndUnknownValuesFallBackToSystem() {
        assertEquals(AppearanceMode.DARK, AppearanceMode.fromPreference("dark"))
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromPreference(null))
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromPreference("unknown"))
    }
}

