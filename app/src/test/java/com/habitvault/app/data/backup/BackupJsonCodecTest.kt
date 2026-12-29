package com.habitvault.app.data.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.domain.backup.BackupCategory
import com.habitvault.app.domain.backup.BackupCompletionLog
import com.habitvault.app.domain.backup.BackupHabit
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.backup.BackupPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupJsonCodecTest {

    private fun samplePayload(): BackupPayload = BackupPayload(
        exportedAtEpochMillis = 1_767_000_000_000L,
        appVersionName = "0.22",
        categories = listOf(
            BackupCategory(id = 1L, name = "Health", iconKey = "heart", colorKey = "emerald", sortOrder = 0),
            BackupCategory(id = 2L, name = "Focus", iconKey = "bolt", colorKey = "indigo", sortOrder = 1)
        ),
        habits = listOf(
            BackupHabit(
                id = 10L,
                name = "Morning walk",
                description = "20 mins outside",
                isArchived = false,
                createdAtEpochMillis = 1_766_900_000_000L,
                categoryId = 1L,
                iconKey = "heart",
                colorKey = "emerald",
                frequencyType = "SELECTED_WEEKDAYS",
                weekdaysMask = 0b0010101,
                weeklyTargetCount = 3,
                reminderMinutesOfDay = 7 * 60 + 30,
                startDateEpochDay = 20_800L
            ),
            BackupHabit(
                id = 11L,
                name = "Old archived habit",
                description = "",
                isArchived = true,
                createdAtEpochMillis = 1_766_800_000_000L,
                categoryId = 2L,
                iconKey = "star",
                colorKey = "slate",
                frequencyType = "DAILY",
                weekdaysMask = 127,
                weeklyTargetCount = 7,
                reminderMinutesOfDay = null,
                startDateEpochDay = 20_790L
            )
        ),
        completionLogs = listOf(
            BackupCompletionLog(
                id = 100L,
                habitId = 10L,
                dateEpochDay = 20_810L,
                completedAtEpochMillis = 1_766_950_000_000L
            ),
            BackupCompletionLog(
                id = 101L,
                habitId = 11L,
                dateEpochDay = 20_795L,
                completedAtEpochMillis = 1_766_850_000_000L
            )
        ),
        preferences = BackupPreferences(
            hasPromptedExactAlarm = true,
            reminderDedupEpochDay = 20_810L,
            reminderDedupHabitIds = setOf(10L)
        )
    )

    @Test
    fun roundTripEncodeDecodePreservesAllFields() {
        val original = samplePayload()
        val encoded = BackupJsonCodec.encode(original)
        val result = BackupJsonCodec.decodeAndValidate(encoded)

        assertTrue(result is BackupParseResult.Success)
        val decoded = (result as BackupParseResult.Success).payload
        assertEquals(original, decoded)
    }

    @Test
    fun rejectsCorruptedWrongFormatAndUnsupportedVersion() {
        assertTrue(BackupJsonCodec.decodeAndValidate("") is BackupParseResult.Failure)
        assertTrue(BackupJsonCodec.decodeAndValidate("{not valid json") is BackupParseResult.Failure)
        assertTrue(
            BackupJsonCodec.decodeAndValidate("""{"format":"other","backupVersion":1}""")
                is BackupParseResult.Failure
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(
                """{"format":"habitvault-backup","backupVersion":99,"categories":[],"habits":[],"completionLogs":[]}"""
            ) is BackupParseResult.Failure
        )
    }

    @Test
    fun rejectsOrphanCategoryAndOrphanHabitReferences() {
        val orphanCat = samplePayload().copy(
            habits = listOf(samplePayload().habits.first().copy(categoryId = 999L)),
            completionLogs = emptyList()
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(orphanCat))
                is BackupParseResult.Failure
        )

        val orphanLog = samplePayload().copy(
            completionLogs = listOf(
                BackupCompletionLog(id = 1L, habitId = 999L, dateEpochDay = 20_810L, completedAtEpochMillis = 0L)
            )
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(orphanLog))
                is BackupParseResult.Failure
        )
    }

    @Test
    fun rejectsDuplicateCompletionLogsDuplicateCategoryNamesAndInvalidTimes() {
        val dupLogs = samplePayload().copy(
            completionLogs = listOf(
                BackupCompletionLog(id = 1L, habitId = 10L, dateEpochDay = 20_810L, completedAtEpochMillis = 0L),
                BackupCompletionLog(id = 2L, habitId = 10L, dateEpochDay = 20_810L, completedAtEpochMillis = 1L)
            )
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(dupLogs))
                is BackupParseResult.Failure
        )

        val dupCategories = samplePayload().copy(
            categories = listOf(
                BackupCategory(id = 1L, name = "Health", iconKey = "heart", colorKey = "emerald", sortOrder = 0),
                BackupCategory(id = 2L, name = "health", iconKey = "star", colorKey = "teal", sortOrder = 1)
            )
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(dupCategories))
                is BackupParseResult.Failure
        )

        val badReminder = samplePayload().copy(
            habits = listOf(samplePayload().habits.first().copy(reminderMinutesOfDay = 1440)),
            completionLogs = emptyList()
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(badReminder))
                is BackupParseResult.Failure
        )

        val emptyWeekdays = samplePayload().copy(
            habits = listOf(
                samplePayload().habits.first().copy(
                    frequencyType = "SELECTED_WEEKDAYS",
                    weekdaysMask = 0
                )
            ),
            completionLogs = emptyList()
        )
        assertTrue(
            BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(emptyWeekdays))
                is BackupParseResult.Failure
        )
    }
}
