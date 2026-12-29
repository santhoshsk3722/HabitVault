package com.habitvault.app.presentation.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.habitvault.app.R
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@DrawableRes
fun HabitIcon.toDrawableRes(): Int = when (this) {
    HabitIcon.CHECK -> R.drawable.ic_habit_check
    HabitIcon.DROP -> R.drawable.ic_habit_drop
    HabitIcon.FLAME -> R.drawable.ic_habit_flame
    HabitIcon.BOOK -> R.drawable.ic_habit_book
    HabitIcon.HEART -> R.drawable.ic_habit_heart
    HabitIcon.BOLT -> R.drawable.ic_habit_bolt
    HabitIcon.MOON -> R.drawable.ic_habit_moon
    HabitIcon.STAR -> R.drawable.ic_habit_star
}

@Composable
fun HabitColor.toAccentColor(darkTheme: Boolean = isSystemInDarkTheme()): Color = when (this) {
    HabitColor.TEAL -> if (darkTheme) Color(0xFF5FD3BD) else Color(0xFF0F6B5E)
    HabitColor.BLUE -> if (darkTheme) Color(0xFF7CB4FF) else Color(0xFF1A5FB4)
    HabitColor.INDIGO -> if (darkTheme) Color(0xFFA2A8FF) else Color(0xFF3F51B5)
    HabitColor.EMERALD -> if (darkTheme) Color(0xFF6DD58C) else Color(0xFF1E7E45)
    HabitColor.AMBER -> if (darkTheme) Color(0xFFFFC15E) else Color(0xFF9A6000)
    HabitColor.CORAL -> if (darkTheme) Color(0xFFFF9678) else Color(0xFFB84323)
    HabitColor.ROSE -> if (darkTheme) Color(0xFFFF8DB8) else Color(0xFFA3265A)
    HabitColor.SLATE -> if (darkTheme) Color(0xFFAEC0BD) else Color(0xFF455A64)
}

@Composable
fun HabitColor.toContainerColor(darkTheme: Boolean = isSystemInDarkTheme()): Color =
    toAccentColor(darkTheme).copy(alpha = if (darkTheme) 0.22f else 0.14f)

fun contrastingContentColor(background: Color): Color =
    if (background.luminance() > 0.4f) Color(0xFF101816) else Color.White

private val FullDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())

private val ShortDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

private val TimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

fun LocalDate.toFullDisplayDate(): String = format(FullDateFormatter)

fun LocalDate.toShortDisplayDate(): String = format(ShortDateFormatter)

fun LocalTime.toDisplayTime(): String = format(TimeFormatter)
