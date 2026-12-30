package com.habitvault.app.presentation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.settings.AnimationIntensity
import com.habitvault.app.data.settings.AppearancePreferences
import com.habitvault.app.data.settings.AppearancePreferencesStore
import com.habitvault.app.data.settings.ThemeMode
import com.habitvault.app.data.settings.TransitionSpeed
import com.habitvault.app.presentation.common.MotionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppearanceAndMotionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppearancePreferencesStore(context).resetToDefaults()
    }

    @Test
    fun appearancePreferencesPersistAcrossInstancesAndResetCleanly() {
        val store1 = AppearancePreferencesStore(context)
        assertEquals(AppearancePreferences(), store1.read())

        val custom = AppearancePreferences(
            themeMode = ThemeMode.DARK,
            animationsEnabled = true,
            intensity = AnimationIntensity.EXPRESSIVE,
            speed = TransitionSpeed.RELAXED,
            hapticsEnabled = false,
            celebrationsEnabled = false
        )
        store1.save(custom)

        // Simulate app restart with a fresh store instance.
        val store2 = AppearancePreferencesStore(context)
        assertEquals(custom, store2.read())
        assertEquals("Dark • Expressive • Relaxed", store2.read().summaryLabel())

        store2.resetToDefaults()
        assertEquals(AppearancePreferences(), AppearancePreferencesStore(context).read())
    }

    @Test
    fun motionConfigHonorsSpeedIntensityMasterToggleAndSystemReducedMotionPriority() {
        val fastSubtle = MotionConfig.resolve(
            AppearancePreferences(intensity = AnimationIntensity.SUBTLE, speed = TransitionSpeed.FAST),
            systemReducedMotion = false
        )
        val balancedNormal = MotionConfig.resolve(
            AppearancePreferences(intensity = AnimationIntensity.BALANCED, speed = TransitionSpeed.NORMAL),
            systemReducedMotion = false
        )
        val expressiveRelaxed = MotionConfig.resolve(
            AppearancePreferences(intensity = AnimationIntensity.EXPRESSIVE, speed = TransitionSpeed.RELAXED),
            systemReducedMotion = false
        )

        assertTrue(fastSubtle.duration(300) < balancedNormal.duration(300))
        assertTrue(balancedNormal.duration(300) < expressiveRelaxed.duration(300))
        assertTrue(fastSubtle.navIconSelectedScale < balancedNormal.navIconSelectedScale)
        assertTrue(balancedNormal.navIconSelectedScale < expressiveRelaxed.navIconSelectedScale)
        assertEquals(0L, fastSubtle.staggerDelayMs(3))
        assertTrue(expressiveRelaxed.staggerDelayMs(3) > balancedNormal.staggerDelayMs(3))

        // Master toggle off zeroes out durations and stagger.
        val disabled = MotionConfig.resolve(
            AppearancePreferences(animationsEnabled = false, intensity = AnimationIntensity.EXPRESSIVE),
            systemReducedMotion = false
        )
        assertFalse(disabled.effectiveAnimationsEnabled)
        assertEquals(0, disabled.duration(300))
        assertEquals(0L, disabled.staggerDelayMs(4))
        assertEquals(1f, disabled.completionScale)

        // System reduced motion MUST override user's enabled/expressive setting!
        val systemReduced = MotionConfig.resolve(
            AppearancePreferences(animationsEnabled = true, intensity = AnimationIntensity.EXPRESSIVE, speed = TransitionSpeed.RELAXED),
            systemReducedMotion = true
        )
        assertFalse(systemReduced.effectiveAnimationsEnabled)
        assertEquals(0, systemReduced.duration(300))
        assertEquals(0L, systemReduced.staggerDelayMs(4))
        assertEquals(1f, systemReduced.navIconSelectedScale)
    }
}
