package com.habitvault.app.presentation.common

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.habitvault.app.data.settings.AnimationIntensity
import com.habitvault.app.data.settings.AppearancePreferences
import com.habitvault.app.data.settings.TransitionSpeed
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Resolved runtime motion policy combining user preferences with Android's
 * system reduced-motion setting. System reduced motion always wins.
 */
data class MotionConfig(
    val effectiveAnimationsEnabled: Boolean,
    val systemReducedMotion: Boolean,
    val intensity: AnimationIntensity,
    val speed: TransitionSpeed,
    val hapticsEnabled: Boolean,
    val celebrationsEnabled: Boolean
) {
    fun duration(baseMs: Int): Int {
        if (!effectiveAnimationsEnabled) return 0
        val intensityScale = when (intensity) {
            AnimationIntensity.SUBTLE -> 0.7f
            AnimationIntensity.BALANCED -> 1.0f
            AnimationIntensity.EXPRESSIVE -> 1.15f
        }
        return (baseMs * speed.durationMultiplier * intensityScale).roundToInt().coerceAtLeast(40)
    }

    fun staggerDelayMs(index: Int): Long {
        if (!effectiveAnimationsEnabled) return 0L
        val step = when (intensity) {
            AnimationIntensity.SUBTLE -> 0L
            AnimationIntensity.BALANCED -> 35L
            AnimationIntensity.EXPRESSIVE -> 55L
        }
        val capped = index.coerceIn(0, MotionSpec.MAX_STAGGER_ITEMS)
        return (capped * step * speed.durationMultiplier).toLong()
    }

    val navIconSelectedScale: Float
        get() = if (!effectiveAnimationsEnabled) 1f else when (intensity) {
            AnimationIntensity.SUBTLE -> 1.03f
            AnimationIntensity.BALANCED -> 1.10f
            AnimationIntensity.EXPRESSIVE -> 1.18f
        }

    val completionScale: Float
        get() = if (!effectiveAnimationsEnabled) 1f else when (intensity) {
            AnimationIntensity.SUBTLE -> 1.02f
            AnimationIntensity.BALANCED -> 1.06f
            AnimationIntensity.EXPRESSIVE -> 1.14f
        }

    fun <T> standardTween(baseMs: Int = MotionSpec.NORMAL_MS) = tween<T>(
        durationMillis = duration(baseMs),
        easing = FastOutSlowInEasing
    )

    fun <T> progressTween() = tween<T>(
        durationMillis = duration(MotionSpec.PROGRESS_MS),
        easing = FastOutSlowInEasing
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = if (!effectiveAnimationsEnabled) Spring.DampingRatioNoBouncy else when (intensity) {
            AnimationIntensity.SUBTLE -> Spring.DampingRatioNoBouncy
            AnimationIntensity.BALANCED -> Spring.DampingRatioMediumBouncy
            AnimationIntensity.EXPRESSIVE -> Spring.DampingRatioLowBouncy
        },
        stiffness = if (!effectiveAnimationsEnabled) Spring.StiffnessHigh else when (speed) {
            TransitionSpeed.FAST -> Spring.StiffnessMedium
            TransitionSpeed.NORMAL -> Spring.StiffnessMediumLow
            TransitionSpeed.RELAXED -> Spring.StiffnessLow
        }
    )

    companion object {
        fun resolve(
            preferences: AppearancePreferences,
            systemReducedMotion: Boolean
        ): MotionConfig = MotionConfig(
            effectiveAnimationsEnabled = preferences.animationsEnabled && !systemReducedMotion,
            systemReducedMotion = systemReducedMotion,
            intensity = preferences.intensity,
            speed = preferences.speed,
            hapticsEnabled = preferences.hapticsEnabled,
            celebrationsEnabled = preferences.celebrationsEnabled
        )
    }
}

val LocalAppearancePreferences = compositionLocalOf { AppearancePreferences() }
val LocalMotionConfig = compositionLocalOf {
    MotionConfig.resolve(AppearancePreferences(), systemReducedMotion = false)
}

/**
 * Central motion specification for HabitVault v0.33.
 * Expressive yet restrained: crisp springs, consistent easing, zero infinite loops.
 */
object MotionSpec {
    const val FAST_MS: Int = 160
    const val NORMAL_MS: Int = 260
    const val SLOW_MS: Int = 420
    const val PROGRESS_MS: Int = 560
    const val MAX_STAGGER_ITEMS: Int = 6

    fun <T> standardTween(durationMillis: Int = NORMAL_MS) = tween<T>(
        durationMillis = durationMillis,
        easing = FastOutSlowInEasing
    )

    fun <T> progressTween() = tween<T>(
        durationMillis = PROGRESS_MS,
        easing = FastOutSlowInEasing
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> softSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * Reads the system animator duration scale so reduced-motion accessibility preferences
 * always take priority over expressive app settings.
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
}

@Composable
fun rememberReducedMotion(): Boolean = !LocalMotionConfig.current.effectiveAnimationsEnabled

/**
 * Entrance animation wrapper honoring user intensity, speed, master toggle, and system reduced motion.
 */
@Composable
fun AnimatedSection(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionConfig.current
    var visible by remember(motion.effectiveAnimationsEnabled) {
        mutableStateOf(!motion.effectiveAnimationsEnabled)
    }

    LaunchedEffect(motion.effectiveAnimationsEnabled, index) {
        if (!visible) {
            val wait = motion.staggerDelayMs(index)
            if (wait > 0L) delay(wait)
            visible = true
        }
    }

    if (!motion.effectiveAnimationsEnabled) {
        content()
    } else {
        AnimatedVisibility(
            visible = visible,
            modifier = modifier,
            enter = fadeIn(motion.standardTween(MotionSpec.NORMAL_MS)) +
                slideInVertically(
                    animationSpec = motion.snappySpring(),
                    initialOffsetY = {
                        when (motion.intensity) {
                            AnimationIntensity.SUBTLE -> it / 24
                            AnimationIntensity.BALANCED -> it / 12
                            AnimationIntensity.EXPRESSIVE -> it / 7
                        }
                    }
                ) +
                scaleIn(
                    animationSpec = motion.snappySpring(),
                    initialScale = when (motion.intensity) {
                        AnimationIntensity.SUBTLE -> 0.995f
                        AnimationIntensity.BALANCED -> 0.98f
                        AnimationIntensity.EXPRESSIVE -> 0.95f
                    }
                ),
            exit = fadeOut(motion.standardTween(MotionSpec.FAST_MS))
        ) {
            content()
        }
    }
}
