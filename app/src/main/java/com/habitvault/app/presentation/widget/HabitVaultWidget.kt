package com.habitvault.app.presentation.widget

import android.content.Context
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.MainActivity
import com.habitvault.app.R
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.widget.WidgetHabitItem
import com.habitvault.app.domain.widget.WidgetSnapshot
import com.habitvault.app.presentation.theme.BackgroundDark
import com.habitvault.app.presentation.theme.BackgroundLight
import com.habitvault.app.presentation.theme.OnBackgroundDark
import com.habitvault.app.presentation.theme.OnBackgroundLight
import com.habitvault.app.presentation.theme.OnSurfaceDark
import com.habitvault.app.presentation.theme.OnSurfaceLight
import com.habitvault.app.presentation.theme.OnSurfaceVariantDark
import com.habitvault.app.presentation.theme.OnSurfaceVariantLight
import com.habitvault.app.presentation.theme.SurfaceDark
import com.habitvault.app.presentation.theme.SurfaceLight
import com.habitvault.app.presentation.theme.SurfaceVariantDark
import com.habitvault.app.presentation.theme.SurfaceVariantLight
import com.habitvault.app.presentation.theme.TealOnPrimaryContainerDark
import com.habitvault.app.presentation.theme.TealOnPrimaryContainerLight
import com.habitvault.app.presentation.theme.TealOnPrimaryDark
import com.habitvault.app.presentation.theme.TealOnPrimaryLight
import com.habitvault.app.presentation.theme.TealPrimaryContainerDark
import com.habitvault.app.presentation.theme.TealPrimaryContainerLight
import com.habitvault.app.presentation.theme.TealPrimaryDark
import com.habitvault.app.presentation.theme.TealPrimaryLight
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HabitVaultWidgetColorProviders = ColorProviders(
    light = lightColorScheme(
        primary = TealPrimaryLight,
        onPrimary = TealOnPrimaryLight,
        primaryContainer = TealPrimaryContainerLight,
        onPrimaryContainer = TealOnPrimaryContainerLight,
        background = BackgroundLight,
        onBackground = OnBackgroundLight,
        surface = SurfaceLight,
        onSurface = OnSurfaceLight,
        surfaceVariant = SurfaceVariantLight,
        onSurfaceVariant = OnSurfaceVariantLight
    ),
    dark = darkColorScheme(
        primary = TealPrimaryDark,
        onPrimary = TealOnPrimaryDark,
        primaryContainer = TealPrimaryContainerDark,
        onPrimaryContainer = TealOnPrimaryContainerDark,
        background = BackgroundDark,
        onBackground = OnBackgroundDark,
        surface = SurfaceDark,
        onSurface = OnSurfaceDark,
        surfaceVariant = SurfaceVariantDark,
        onSurfaceVariant = OnSurfaceVariantDark
    )
)

internal enum class WidgetLayoutTier {
    COMPACT,
    MEDIUM,
    EXPANDED
}

internal fun resolveWidgetLayoutTier(height: Dp): WidgetLayoutTier = when {
    height >= HabitVaultWidget.EXPANDED_SIZE.height -> WidgetLayoutTier.EXPANDED
    height >= HabitVaultWidget.MEDIUM_SIZE.height -> WidgetLayoutTier.MEDIUM
    else -> WidgetLayoutTier.COMPACT
}

internal fun maxVisibleRowsForTier(tier: WidgetLayoutTier): Int? = when (tier) {
    WidgetLayoutTier.COMPACT -> 1
    WidgetLayoutTier.MEDIUM -> 2
    WidgetLayoutTier.EXPANDED -> null // Scrollable LazyColumn shows all rows.
}

internal fun buildWidgetRowSubtitle(item: WidgetHabitItem): String {
    return if (item.frequencyType == HabitFrequencyType.CUSTOM_WEEKLY) {
        val goalMet = item.completedThisWeek >= item.weeklyTargetCount
        if (goalMet) {
            "${item.categoryName} • ${item.completedThisWeek}/${item.weeklyTargetCount} this week • Goal met"
        } else {
            "${item.categoryName} • ${item.completedThisWeek}/${item.weeklyTargetCount} this week"
        }
    } else {
        item.categoryName
    }
}

internal fun buildWidgetRowAccessibilityLabel(item: WidgetHabitItem): String {
    val actionHint = if (item.isCompletedToday) {
        "Double tap to mark incomplete."
    } else {
        "Double tap to mark complete."
    }
    return if (item.frequencyType == HabitFrequencyType.CUSTOM_WEEKLY) {
        val state = if (item.isCompletedToday) "completed today" else "not completed today"
        val progress = if (item.completedThisWeek >= item.weeklyTargetCount) {
            "weekly goal met, ${item.completedThisWeek} of ${item.weeklyTargetCount} this week"
        } else {
            "${item.completedThisWeek} of ${item.weeklyTargetCount} this week"
        }
        "${item.name}, $state, $progress. $actionHint"
    } else {
        val state = if (item.isCompletedToday) "completed" else "not completed"
        "${item.name}, $state. $actionHint"
    }
}

private fun formatWidgetDate(date: LocalDate, tier: WidgetLayoutTier): String {
    val pattern = if (tier == WidgetLayoutTier.EXPANDED) "EEEE, MMM d" else "EEE, MMM d"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

class HabitVaultWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, MEDIUM_SIZE, EXPANDED_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = try {
            val app = context.applicationContext as HabitVaultApplication
            val today = app.container.currentDateProvider.refreshDateSilently()
            app.container.buildWidgetSnapshotUseCase(today)
        } catch (e: Exception) {
            WidgetSnapshot(
                date = LocalDate.now(),
                completedCount = 0,
                totalCount = 0,
                completionPercent = 0,
                habits = emptyList(),
                errorMessage = e.message ?: "Unable to load habits."
            )
        }

        provideContent {
            GlanceTheme(colors = HabitVaultWidgetColorProviders) {
                val tier = resolveWidgetLayoutTier(LocalSize.current.height)
                WidgetContent(
                    snapshot = snapshot,
                    tier = tier
                )
            }
        }
    }

    companion object {
        val COMPACT_SIZE = DpSize(180.dp, 110.dp)
        val MEDIUM_SIZE = DpSize(220.dp, 180.dp)
        val EXPANDED_SIZE = DpSize(250.dp, 240.dp)
    }
}

@Composable
private fun WidgetContent(
    snapshot: WidgetSnapshot,
    tier: WidgetLayoutTier
) {
    val isCompact = tier == WidgetLayoutTier.COMPACT
    val isExpanded = tier == WidgetLayoutTier.EXPANDED
    val outerPadding = when (tier) {
        WidgetLayoutTier.COMPACT -> 8.dp
        WidgetLayoutTier.MEDIUM -> 8.dp
        WidgetLayoutTier.EXPANDED -> 14.dp
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(20.dp)
            .padding(outerPadding)
    ) {
        // Header — tapping opens the main HabitVault application.
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "HabitVault",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = when (tier) {
                            WidgetLayoutTier.COMPACT -> 13.sp
                            WidgetLayoutTier.MEDIUM -> 14.sp
                            WidgetLayoutTier.EXPANDED -> 16.sp
                        },
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (!isCompact) {
                    Text(
                        text = formatWidgetDate(snapshot.date, tier),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }

            if (snapshot.errorMessage == null && snapshot.totalCount > 0) {
                if (isCompact) {
                    Row(
                        modifier = GlanceModifier
                            .background(GlanceTheme.colors.primaryContainer)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${snapshot.completedCount}/${snapshot.totalCount} • ${snapshot.completionPercent}%",
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                } else {
                    Column(
                        modifier = GlanceModifier
                            .background(GlanceTheme.colors.primaryContainer)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "${snapshot.completionPercent}%",
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = if (isExpanded) 14.sp else 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "${snapshot.completedCount}/${snapshot.totalCount}",
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 10.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (isExpanded && snapshot.errorMessage == null && snapshot.totalCount > 0) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = (snapshot.completionPercent / 100f).coerceIn(0f, 1f),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .cornerRadius(3.dp),
                color = GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.surfaceVariant
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isCompact) 4.dp else 6.dp))

        when {
            snapshot.errorMessage != null -> {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Unable to load habits",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "Tap to open HabitVault",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }

            snapshot.habits.isEmpty() -> {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Nothing scheduled today",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "Tap to open HabitVault",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }

            isExpanded -> {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(
                        items = snapshot.habits,
                        itemId = { it.habitId }
                    ) { habit ->
                        Column {
                            WidgetHabitRow(
                                item = habit,
                                date = snapshot.date,
                                tier = tier
                            )
                            Spacer(modifier = GlanceModifier.height(6.dp))
                        }
                    }
                }
            }

            else -> {
                val maxRows = maxVisibleRowsForTier(tier) ?: snapshot.habits.size
                val visible = snapshot.habits.take(maxRows)
                val remaining = snapshot.habits.size - visible.size
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    visible.forEachIndexed { index, habit ->
                        WidgetHabitRow(
                            item = habit,
                            date = snapshot.date,
                            tier = tier
                        )
                        if (index < visible.lastIndex) {
                            Spacer(modifier = GlanceModifier.height(4.dp))
                        }
                    }
                    if (remaining > 0) {
                        Spacer(modifier = GlanceModifier.height(if (isCompact) 2.dp else 4.dp))
                        Text(
                            text = "+$remaining more in app",
                            style = TextStyle(
                                color = GlanceTheme.colors.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetHabitRow(
    item: WidgetHabitItem,
    date: LocalDate,
    tier: WidgetLayoutTier
) {
    val showSubtitle = tier == WidgetLayoutTier.EXPANDED
    val toggleAction = actionRunCallback<ToggleHabitActionCallback>(
        actionParametersOf(
            ToggleHabitActionCallback.KEY_HABIT_ID to item.habitId,
            ToggleHabitActionCallback.KEY_TARGET_COMPLETED to !item.isCompletedToday,
            ToggleHabitActionCallback.KEY_DATE_EPOCH_DAY to date.toEpochDay()
        )
    )
    val a11yLabel = buildWidgetRowAccessibilityLabel(item)

    val rowModifier = if (showSubtitle) {
        // Vertical padding (12dp * 2) + 24dp icon guarantees >= 48dp touch height and scales with font size.
        GlanceModifier
            .fillMaxWidth()
            .background(GlanceTheme.colors.surfaceVariant)
            .cornerRadius(10.dp)
            .semantics { contentDescription = a11yLabel }
            .clickable(toggleAction)
            .padding(horizontal = 10.dp, vertical = 12.dp)
    } else {
        // Fixed 48dp height preserves Material touch target while staying strictly inside 110dp / 180dp buckets.
        GlanceModifier
            .fillMaxWidth()
            .height(48.dp)
            .background(GlanceTheme.colors.surfaceVariant)
            .cornerRadius(10.dp)
            .semantics { contentDescription = a11yLabel }
            .clickable(toggleAction)
            .padding(horizontal = 8.dp)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(
                if (item.isCompletedToday) R.drawable.ic_widget_check else R.drawable.ic_widget_unchecked
            ),
            contentDescription = null,
            modifier = GlanceModifier.size(24.dp)
        )
        Spacer(modifier = GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = item.name,
                style = TextStyle(
                    color = if (item.isCompletedToday) {
                        GlanceTheme.colors.onSurfaceVariant
                    } else {
                        GlanceTheme.colors.onSurface
                    },
                    fontSize = if (showSubtitle) 13.sp else 12.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (item.isCompletedToday) {
                        TextDecoration.LineThrough
                    } else {
                        TextDecoration.None
                    }
                ),
                maxLines = 1
            )
            if (showSubtitle) {
                Text(
                    text = buildWidgetRowSubtitle(item),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
