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
        labelResId = R.string.nav_dashboard,
        iconResId = R.drawable.ic_nav_dashboard
    ),
    PLANNER(
        route = "planner",
        labelResId = R.string.nav_planner,
        iconResId = R.drawable.ic_nav_planner
    ),
    HABITS(
        route = "habits",
        labelResId = R.string.nav_habits,
        iconResId = R.drawable.ic_nav_habits
    ),
    ANALYTICS(
        route = "analytics",
        labelResId = R.string.nav_analytics,
        iconResId = R.drawable.ic_nav_analytics
    ),
    SETTINGS(
        route = "settings",
        labelResId = R.string.nav_settings,
        iconResId = R.drawable.ic_nav_settings
    )
}
