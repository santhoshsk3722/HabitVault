package com.habitvault.app.domain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.ai.AiCredentialStore
import com.habitvault.app.data.ai.AiPreferencesStore
import com.habitvault.app.data.ai.AiRepositoryImpl
import com.habitvault.app.data.ai.CredentialCipher
import com.habitvault.app.data.ai.WeeklyReviewDismissalStore
import com.habitvault.app.domain.ai.AiErrorKind
import com.habitvault.app.domain.ai.AiPreferences
import com.habitvault.app.domain.ai.AiProvider
import com.habitvault.app.domain.ai.AiRequest
import com.habitvault.app.domain.ai.AiResponse
import com.habitvault.app.domain.ai.AiResponseValidator
import com.habitvault.app.domain.ai.AiResult
import com.habitvault.app.domain.logic.WeeklyReviewCalculator
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.model.ImprovementActionType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Base64

private class SimpleTestCipher : CredentialCipher {
    override fun encrypt(plaintext: String): Pair<String, String> =
        Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8)) to "iv"
    override fun decrypt(ciphertextBase64: String, ivBase64: String): String? =
        String(Base64.getDecoder().decode(ciphertextBase64), Charsets.UTF_8)
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WeeklyReviewAndCoachTest {

    private lateinit var context: Context
    private val monday = LocalDate.of(2026, 3, 16) // Monday
    private val sunday = LocalDate.of(2026, 3, 22) // Sunday

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WeeklyReviewDismissalStore(context).clearAll()
        AiPreferencesStore(context).resetToDefaults()
        AiCredentialStore(context, SimpleTestCipher()).removeApiKey()
    }

    private fun habit(
        id: Long,
        name: String,
        startDate: LocalDate = monday.minusWeeks(2),
        frequency: HabitFrequency = HabitFrequency(),
        trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
        targetScaled: Long? = null,
        unit: String = "",
        routineId: Long? = null,
        isArchived: Boolean = false,
        isDemo: Boolean = false
    ) = Habit(
        id = id,
        name = name,
        description = "",
        categoryId = 1L,
        categoryName = "General",
        icon = HabitIcon.CHECK,
        color = HabitColor.TEAL,
        frequency = frequency,
        reminderTime = null,
        startDate = startDate,
        isArchived = isArchived,
        createdAtEpochMillis = 1_000L,
        routineId = routineId,
        trackingType = trackingType,
        targetValueScaled = targetScaled,
        targetUnit = unit,
        isDemo = isDemo
    )

    @Test
    fun calculatesExactPercentagePointDeltaExcludesFutureDaysDemoAndArchived() {
        val daily = habit(1L, "Walk")
        val demo = habit(2L, "Demo Habit", isDemo = true)
        val archived = habit(3L, "Old Habit", isArchived = true)

        // Previous week (Mar 9–15): 3/7 = 43%. Current week (Mar 16–22): 5/7 = 71%. Delta = +28 pp!
        val prevDates = setOf(monday.minusDays(7), monday.minusDays(6), monday.minusDays(5))
        val curDates = setOf(monday, monday.plusDays(1), monday.plusDays(2), monday.plusDays(3), monday.plusDays(4))

        val report = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = listOf(daily, demo, archived),
            routines = emptyList(),
            completedDatesByHabit = mapOf(1L to (prevDates + curDates), 2L to curDates, 3L to curDates),
            progressEntriesByHabit = emptyMap(),
            excludeDemo = true
        )

        assertEquals(1, report.activeHabitCount)
        assertEquals(5, report.totalCompleted)
        assertEquals(7, report.totalExpected)
        assertEquals(2, report.totalMissed)
        assertEquals(71, report.completionPercent)
        assertEquals(43, report.delta.previousCompletionPercent)
        assertEquals(28, report.delta.completionPercentagePointDelta)
        assertEquals(2, report.delta.completedCountDelta)

        // When opt-in demo preview is enabled, demo habit is included.
        val withDemo = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = listOf(daily, demo, archived),
            routines = emptyList(),
            completedDatesByHabit = mapOf(1L to curDates, 2L to curDates),
            progressEntriesByHabit = emptyMap(),
            excludeDemo = false
        )
        assertEquals(2, withDemo.activeHabitCount)

        // Mid-week check (Wednesday): future Thu–Sun must NOT count as missed!
        val midWeek = WeeklyReviewCalculator.calculate(
            anchorDate = monday.plusDays(2),
            today = monday.plusDays(2),
            habits = listOf(daily),
            routines = emptyList(),
            completedDatesByHabit = mapOf(1L to setOf(monday, monday.plusDays(1), monday.plusDays(2))),
            progressEntriesByHabit = emptyMap()
        )
        assertEquals(3, midWeek.totalExpected)
        assertEquals(0, midWeek.totalMissed)
        assertEquals(100, midWeek.completionPercent)
    }

    @Test
    fun respectsSelectedWeekdaysCustomWeeklyAndNoisySingleMissGuard() {
        val weekdayHabit = habit(
            id = 10L,
            name = "Plan",
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
            )
        )
        val weeklyHabit = habit(
            id = 11L,
            name = "Gym",
            frequency = HabitFrequency(type = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 3)
        )

        // Only 1 miss on weekdayHabit (2/3) -> must NOT generate noisy focus recommendation!
        val report = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = listOf(weekdayHabit, weeklyHabit),
            routines = emptyList(),
            completedDatesByHabit = mapOf(
                10L to setOf(monday, monday.plusDays(2)),
                11L to setOf(monday, monday.plusDays(3), monday.plusDays(5))
            ),
            progressEntriesByHabit = emptyMap()
        )
        assertEquals(6, report.totalExpected)
        assertEquals(5, report.totalCompleted)
        assertTrue(report.recommendations.none { it.relatedHabitId == 10L && it.actionType == ImprovementActionType.FOCUS_HABIT })
    }

    @Test
    fun numericTargetReductionAndDismissalPersistenceWorkCorrectly() {
        val water = habit(
            id = 20L,
            name = "Water",
            trackingType = HabitTrackingType.NUMERIC,
            targetScaled = 2_000_000L, // 2000 ml
            unit = "ml"
        )
        val routine = HabitRoutine(1L, "Morning", "", HabitIcon.FLAME, HabitColor.AMBER, 0, LocalTime.of(6, 0), LocalTime.of(9, 0), 1_000L)
        val entries = (0..3).map { d ->
            HabitProgressEntry(
                id = d.toLong() + 1L,
                habitId = 20L,
                date = monday.plusDays(d.toLong()),
                valueScaled = 1_200_000L, // 60% of 2000 ml
                note = "",
                createdAtEpochMillis = 1_000L
            )
        }
        val report = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = listOf(water.copy(routineId = 1L)),
            routines = listOf(routine),
            completedDatesByHabit = emptyMap(),
            progressEntriesByHabit = mapOf(20L to entries)
        )
        assertEquals(60, report.numericGoals.averageAttainmentPercent)
        val rec = report.recommendations.firstOrNull { it.actionType == ImprovementActionType.ADJUST_NUMERIC_TARGET }
        assertNotNull(rec)
        assertEquals(1_600_000L, rec!!.suggestedTargetValueScaled) // 80% gentle reduction!
        assertTrue(rec.estimatedBenefit.startsWith("Estimate:"))

        // Dismiss persistence removes recommendation on recalculation.
        val store = WeeklyReviewDismissalStore(context)
        store.dismiss(rec.id)
        val afterDismiss = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = listOf(water.copy(routineId = 1L)),
            routines = listOf(routine),
            completedDatesByHabit = emptyMap(),
            progressEntriesByHabit = mapOf(20L to entries),
            dismissedRecommendationIds = store.getDismissedIds()
        )
        assertFalse(afterDismiss.recommendations.any { it.id == rec.id })
    }

    @Test
    fun emptyDataMarksInsufficientDataSafely() {
        val empty = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = emptyList(),
            routines = emptyList(),
            completedDatesByHabit = emptyMap(),
            progressEntriesByHabit = emptyMap()
        )
        assertFalse(empty.hasSufficientData)
        assertNull(empty.completionPercent)
        assertEquals(0, empty.totalExpected)
    }

    @Test
    fun cloudAiWeeklyReviewAndImprovementPlanValidateResponsesAndRespectConsent() = runTest {
        val prefsStore = AiPreferencesStore(context)
        val credStore = AiCredentialStore(context, SimpleTestCipher())
        val sampleReport = WeeklyReviewCalculator.calculate(
            anchorDate = sunday,
            today = sunday,
            habits = listOf(habit(1L, "Deep Secret Habit")),
            routines = emptyList(),
            completedDatesByHabit = mapOf(1L to setOf(monday, monday.plusDays(1))),
            progressEntriesByHabit = emptyMap()
        )

        var capturedPrompt = ""
        val provider = object : AiProvider {
            override suspend fun complete(
                configuration: com.habitvault.app.domain.ai.AiConfiguration,
                apiKey: String,
                request: AiRequest
            ): AiResult<AiResponse> {
                capturedPrompt = request.userPrompt
                val json = if (request.systemPrompt.contains("improvement plan")) {
                    """{"overview":"Stay steady","priorities":[{"title":"Focus <script>bad</script>","dailyAction":"10 min morning","suggestedAdjustment":"None","explanation":"Small wins"}],"workloadNote":"Balanced"}"""
                } else {
                    """{"trendExplanation":"Mixed week","patterns":["Early days stronger"],"priorities":["Protect morning cue"]}"""
                }
                return AiResult.Success(AiResponse(json, "test-model", "example.com"))
            }

            override suspend fun testConnection(
                configuration: com.habitvault.app.domain.ai.AiConfiguration,
                apiKey: String
            ): AiResult<String> = AiResult.Success("ok")
        }

        val repo = AiRepositoryImpl(prefsStore, credStore, provider)

        // Disabled by default -> blocked!
        val disabled = repo.explainWeeklyReview(sampleReport, prefsStore.read())
        assertTrue(disabled is AiResult.Failure)
        assertEquals(AiErrorKind.DISABLED, (disabled as AiResult.Failure).error.kind)

        // Enabled + aggregated default -> MUST NOT leak habit name "Deep Secret Habit"!
        prefsStore.save(AiPreferences(cloudAiEnabled = true, allowDetailedHabitSharing = false))
        credStore.saveApiKey("sk-test-key")
        val exp = repo.explainWeeklyReview(sampleReport, prefsStore.read())
        assertTrue(exp is AiResult.Success)
        assertFalse(capturedPrompt.contains("Deep Secret Habit"))
        assertFalse((exp as AiResult.Success).value.sharedDetailedData)

        // Improvement plan strips prompt injection script tags.
        val plan = repo.generateImprovementPlan(sampleReport, prefsStore.read())
        assertTrue(plan is AiResult.Success)
        assertFalse((plan as AiResult.Success).value.items.single().title.contains("script", ignoreCase = true))

        // Malformed JSON rejected safely.
        val bad = AiResponseValidator.parseImprovementPlan("invalid", "", "m", "h", false)
        assertTrue(bad is AiResult.Failure)
    }
}
