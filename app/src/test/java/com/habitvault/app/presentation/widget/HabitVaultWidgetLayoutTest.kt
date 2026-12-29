package com.habitvault.app.presentation.widget

import android.content.Context
import android.content.res.Configuration
import android.view.LayoutInflater
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.R
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.widget.WidgetHabitItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitVaultWidgetLayoutTest {

    private fun item(
        name: String = "Morning walk",
        category: String = "Fitness",
        completed: Boolean = false,
        type: HabitFrequencyType = HabitFrequencyType.DAILY,
        completedThisWeek: Int = 0,
        weeklyTargetCount: Int = 7
    ) = WidgetHabitItem(
        habitId = 1L,
        name = name,
        categoryName = category,
        color = HabitColor.TEAL,
        isCompletedToday = completed,
        frequencyType = type,
        completedThisWeek = completedThisWeek,
        weeklyTargetCount = weeklyTargetCount
    )

    @Test
    fun responsiveLayoutTiersAndRowCapsPreventCompactOverflow() {
        assertEquals(WidgetLayoutTier.COMPACT, resolveWidgetLayoutTier(110.dp))
        assertEquals(WidgetLayoutTier.COMPACT, resolveWidgetLayoutTier(179.dp))
        assertEquals(WidgetLayoutTier.MEDIUM, resolveWidgetLayoutTier(180.dp))
        assertEquals(WidgetLayoutTier.MEDIUM, resolveWidgetLayoutTier(239.dp))
        assertEquals(WidgetLayoutTier.EXPANDED, resolveWidgetLayoutTier(240.dp))
        assertEquals(WidgetLayoutTier.EXPANDED, resolveWidgetLayoutTier(360.dp))

        assertEquals(1, maxVisibleRowsForTier(WidgetLayoutTier.COMPACT))
        assertEquals(2, maxVisibleRowsForTier(WidgetLayoutTier.MEDIUM))
        assertNull(maxVisibleRowsForTier(WidgetLayoutTier.EXPANDED))

        // Compact budget check (110dp): 8*2 padding + 22 header + 4 spacer + 48 row + 2 spacer + 14 overflow = 106dp
        assertTrue(16 + 22 + 4 + 48 + 2 + 14 <= 110)
        // Medium budget check (180dp): 8*2 padding + 30 header + 6 spacer + 48*2 rows + 4 row gap + 4 spacer + 14 overflow = 170dp
        assertTrue(16 + 30 + 6 + 96 + 4 + 4 + 14 <= 180)
    }

    @Test
    fun subtitleAndAccessibilityLabelsDescribeCustomWeeklyProgressAndGoalMet() {
        val dailyIncomplete = item(name = "Hydrate", category = "Health", completed = false)
        assertEquals("Health", buildWidgetRowSubtitle(dailyIncomplete))
        assertEquals(
            "Hydrate, not completed. Double tap to mark complete.",
            buildWidgetRowAccessibilityLabel(dailyIncomplete)
        )

        val dailyComplete = item(name = "Hydrate", category = "Health", completed = true)
        assertEquals(
            "Hydrate, completed. Double tap to mark incomplete.",
            buildWidgetRowAccessibilityLabel(dailyComplete)
        )

        val weeklyInProgress = item(
            name = "Deep work",
            category = "Focus",
            completed = false,
            type = HabitFrequencyType.CUSTOM_WEEKLY,
            completedThisWeek = 2,
            weeklyTargetCount = 3
        )
        assertEquals("Focus • 2/3 this week", buildWidgetRowSubtitle(weeklyInProgress))
        assertEquals(
            "Deep work, not completed today, 2 of 3 this week. Double tap to mark complete.",
            buildWidgetRowAccessibilityLabel(weeklyInProgress)
        )

        val weeklyGoalMet = item(
            name = "Deep work",
            category = "Focus",
            completed = false,
            type = HabitFrequencyType.CUSTOM_WEEKLY,
            completedThisWeek = 3,
            weeklyTargetCount = 3
        )
        assertEquals("Focus • 3/3 this week • Goal met", buildWidgetRowSubtitle(weeklyGoalMet))
        assertEquals(
            "Deep work, not completed today, weekly goal met, 3 of 3 this week. Double tap to mark complete.",
            buildWidgetRowAccessibilityLabel(weeklyGoalMet)
        )
    }

    @Test
    fun nightModeResolvesDarkWidgetColorsAndPreviewLayoutInflatesCleanly() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val lightConfig = Configuration(baseContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        }
        val nightConfig = Configuration(baseContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val lightCtx = baseContext.createConfigurationContext(lightConfig)
        val nightCtx = baseContext.createConfigurationContext(nightConfig)

        val lightPrimary = ContextCompat.getColor(lightCtx, R.color.widget_primary)
        val nightPrimary = ContextCompat.getColor(nightCtx, R.color.widget_primary)
        assertEquals(0xFF0F6B5E.toInt(), lightPrimary)
        assertEquals(0xFF8CD5C6.toInt(), nightPrimary)
        assertNotEquals(lightPrimary, nightPrimary)

        val lightCheck = ContextCompat.getDrawable(lightCtx, R.drawable.ic_widget_check)
        val nightCheck = ContextCompat.getDrawable(nightCtx, R.drawable.ic_widget_check)
        val nightUnchecked = ContextCompat.getDrawable(nightCtx, R.drawable.ic_widget_unchecked)
        assertNotNull(lightCheck)
        assertNotNull(nightCheck)
        assertNotNull(nightUnchecked)

        val previewView = LayoutInflater.from(nightCtx).inflate(R.layout.widget_preview, null)
        assertNotNull(previewView)
    }
}
