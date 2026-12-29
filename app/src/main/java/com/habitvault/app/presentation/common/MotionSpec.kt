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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/**
 * Central motion specification for HabitVault v0.30.
 * Expressive yet restrained: crisp springs, consistent easing, zero infinite loops.
 */
object MotionSpec {
    const val FAST_MS: Int = 160
    const val NORMAL_MS: Int = 260
    const val SLOW_MS: Int = 420
    const val PROGRESS_MS: Int = 560
    const val STAGGER_STEP_MS: Int = 45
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
 * Reads the system animator duration scale once per composition so reduced-motion
 * accessibility preferences are respected gracefully.
 */
@Composable
fun rememberReducedMotion(): Boolean {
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

/**
 * Entrance animation wrapper with optional staggered delay for initial screen content.
 */
@Composable
fun AnimatedSection(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    var visible by remember { mutableStateOf(reducedMotion) }

    LaunchedEffect(reducedMotion) {
        if (!visible) {
            val cappedIndex = index.coerceIn(0, MotionSpec.MAX_STAGGER_ITEMS)
            if (cappedIndex > 0) {
                delay((cappedIndex * MotionSpec.STAGGER_STEP_MS).toLong())
            }
            visible = true
        }
    }

    if (reducedMotion) {
        content()
    } else {
        AnimatedVisibility(
            visible = visible,
            modifier = modifier,
            enter = fadeIn(MotionSpec.standardTween(MotionSpec.NORMAL_MS)) +
                slideInVertically(
                    animationSpec = MotionSpec.softSpring(),
                    initialOffsetY = { it / 10 }
                ) +
                scaleIn(
                    animationSpec = MotionSpec.softSpring(),
                    initialScale = 0.98f
                ),
            exit = fadeOut(MotionSpec.standardTween(MotionSpec.FAST_MS))
        ) {
            content()
        }
    }
}
