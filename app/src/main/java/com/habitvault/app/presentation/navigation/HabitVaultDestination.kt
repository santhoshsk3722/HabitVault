package com.habitvault.app.presentation.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.habitvault.app.R

enum class HabitVaultDestination(
    val route: String,
    @param:StringRes val labelResId: Int,
    @param:DrawableRes val iconResId: Int
) {
    DASHBOARD(
        route = "dashboard",
        labelResId = R.string.nav_home,
        iconResId = R.drawable.ic_nav_dashboard
    ),
    HABITS(
        route = "habits",
        labelResId = R.string.nav_habits,
        iconResId = R.drawable.ic_nav_habits
    ),
    MONEY(
        route = "money",
        labelResId = R.string.nav_money,
        iconResId = R.drawable.ic_nav_money
    ),
    ANALYTICS(
        route = "analytics",
        labelResId = R.string.nav_analytics,
        iconResId = R.drawable.ic_nav_analytics
    ),
    SOCIAL(
        route = "social",
        labelResId = R.string.nav_social,
        iconResId = R.drawable.ic_nav_social
    ),
    SETTINGS(
        route = "settings",
        labelResId = R.string.nav_settings,
        iconResId = R.drawable.ic_nav_settings
    )
}
