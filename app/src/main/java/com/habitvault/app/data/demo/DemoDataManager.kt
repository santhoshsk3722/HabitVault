package com.habitvault.app.data.demo

import androidx.room.withTransaction
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import com.habitvault.app.data.local.entity.HabitRoutineEntity
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

data class DemoDataStatus(
    val isLoaded: Boolean = false,
    val demoHabitCount: Int = 0,
    val demoRoutineCount: Int = 0,
    val demoCompletionLogCount: Int = 0,
    val demoProgressEntryCount: Int = 0
)

data class DemoOperationResult(
    val status: DemoDataStatus,
    val message: String
)

/**
 * Manages temporary, isolated, deterministic sample data for HabitVault.
 *
 * Guarantees:
 * - Every demo habit, routine, and demo-only category carries `is_demo = 1`.
 * - Completion logs and progress entries inherit ownership via FK `ON DELETE CASCADE` on `habits(id)`.
 * - Loading is idempotent and Mutex-guarded so concurrent taps never create duplicates.
 * - Demo habits never schedule real reminders (`reminderMinutesOfDay = null`, `isDemo = true`).
 * - History covers the past 30 days through `today` with zero future completion dates.
 * - User backups strictly exclude `is_demo = 1` records.
 */
class DemoDataManager(
    private val database: HabitVaultDatabase,
    private val currentDateProvider: CurrentDateProvider,
    private val onDataChanged: () -> Unit = {},
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val mutex = Mutex()

    suspend fun getStatus(): DemoDataStatus = withContext(Dispatchers.IO) {
        readStatus()
    }

    suspend fun loadDemoData(): DemoOperationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val existingCount = database.habitDao().countDemoHabits()
            if (existingCount > 0) {
                val status = readStatus()
                return@withContext DemoOperationResult(
                    status = status,
                    message = "Demo data is already loaded (${status.demoHabitCount} habits, ${status.demoRoutineCount} routines)."
                )
            }
            val today = currentDateProvider.currentDate.value
            val inserted = insertDeterministicDataset(today)
            onDataChanged()
            DemoOperationResult(
                status = inserted,
                message = "Loaded ${inserted.demoHabitCount} demo habits, ${inserted.demoRoutineCount} routines, and ${inserted.demoCompletionLogCount} history logs."
            )
        }
    }

    suspend fun resetDemoData(): DemoOperationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val today = currentDateProvider.currentDate.value
            removeDemoRecordsInTransaction()
            val inserted = insertDeterministicDataset(today)
            onDataChanged()
            DemoOperationResult(
                status = inserted,
                message = "Demo data reset with fresh 30-day history ending $today."
            )
        }
    }

    suspend fun removeDemoData(): DemoOperationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val removed = removeDemoRecordsInTransaction()
            onDataChanged()
            val status = readStatus()
            DemoOperationResult(
                status = status,
                message = if (removed > 0) {
                    "Removed all temporary demo data ($removed habit(s)). Your personal records are untouched."
                } else {
                    "No demo data was present."
                }
            )
        }
    }

    private suspend fun readStatus(): DemoDataStatus {
        val habits = database.habitDao().countDemoHabits()
        val routines = database.habitRoutineDao().countDemoRoutines()
        val logs = database.habitCompletionLogDao().countDemoLogs()
        val entries = database.habitProgressEntryDao().countDemoEntries()
        return DemoDataStatus(
            isLoaded = habits > 0 || routines > 0,
            demoHabitCount = habits,
            demoRoutineCount = routines,
            demoCompletionLogCount = logs,
            demoProgressEntryCount = entries
        )
    }

    private suspend fun removeDemoRecordsInTransaction(): Int = database.withTransaction {
        // FK ON DELETE CASCADE removes all demo completion logs and demo progress entries automatically.
        val deletedHabits = database.habitDao().deleteDemoHabits()
        database.habitRoutineDao().deleteDemoRoutines()
        database.habitCategoryDao().deleteUnusedDemoCategories()
        deletedHabits
    }

    private suspend fun insertDeterministicDataset(today: LocalDate): DemoDataStatus {
        val zoneId = zoneIdProvider()
        val startDay = today.minusDays(HISTORY_DAYS - 1L)
        val createdAtBase = startDay.atStartOfDay(zoneId).toInstant().toEpochMilli()

        database.withTransaction {
            val categoryIds = ensureCategories()
            val routineIds = insertDemoRoutines(createdAtBase)

            val specs = buildDemoHabitSpecs()
            val logsToInsert = mutableListOf<HabitCompletionLogEntity>()
            val entriesToInsert = mutableListOf<HabitProgressEntryEntity>()

            specs.forEachIndexed { index, spec ->
                val habitId = database.habitDao().insert(
                    HabitEntity(
                        name = spec.name,
                        description = spec.description,
                        isArchived = false,
                        createdAtEpochMillis = createdAtBase + (index * 1_000L),
                        categoryId = categoryIds.getValue(spec.categoryName),
                        iconKey = spec.iconKey,
                        colorKey = spec.colorKey,
                        frequencyType = spec.frequencyType.key,
                        weekdaysMask = spec.weekdaysMask,
                        weeklyTargetCount = spec.weeklyTargetCount,
                        reminderMinutesOfDay = null, // Demo habits never schedule real reminders.
                        startDateEpochDay = startDay.toEpochDay(),
                        routineId = spec.routineKey?.let { routineIds[it] },
                        routineSortOrder = spec.routineSortOrder,
                        trackingType = spec.trackingType.key,
                        targetValueScaled = spec.targetValueScaled,
                        targetUnit = spec.targetUnit,
                        targetDescription = spec.targetDescription,
                        isDemo = true
                    )
                )

                // Generate deterministic 30-day history strictly <= today (zero future dates).
                for (dayOffset in 0 until HISTORY_DAYS) {
                    val date = startDay.plusDays(dayOffset.toLong())
                    if (date.isAfter(today)) continue
                    if (!isScheduledDay(spec, date)) continue

                    val dayBaseMillis = date.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
                    val roll = deterministicRoll(index, dayOffset)

                    when (spec.trackingType) {
                        HabitTrackingType.STANDARD -> {
                            if (roll < spec.completionRatePercent) {
                                logsToInsert.add(
                                    HabitCompletionLogEntity(
                                        habitId = habitId,
                                        dateEpochDay = date.toEpochDay(),
                                        completedAtEpochMillis = dayBaseMillis + (index * 60_000L)
                                    )
                                )
                            }
                        }

                        HabitTrackingType.NUMERIC -> {
                            val target = spec.targetValueScaled ?: continue
                            val achievedRatio = when {
                                roll < spec.completionRatePercent -> {
                                    if (roll % 5 == 0) 1.15 else 1.0
                                }
                                roll < spec.completionRatePercent + 20 -> 0.55 + ((roll % 4) * 0.1)
                                else -> 0.0
                            }
                            if (achievedRatio > 0.0) {
                                val totalScaled = (target * achievedRatio).toLong().coerceAtLeast(1L)
                                // Split into multiple daily entries for realistic demo logs.
                                val firstPart = (totalScaled * 0.45).toLong().coerceAtLeast(1L)
                                val secondPart = (totalScaled - firstPart).coerceAtLeast(0L)
                                entriesToInsert.add(
                                    HabitProgressEntryEntity(
                                        habitId = habitId,
                                        dateEpochDay = date.toEpochDay(),
                                        valueScaled = firstPart,
                                        note = "Morning session",
                                        createdAtEpochMillis = dayBaseMillis
                                    )
                                )
                                if (secondPart > 0L) {
                                    entriesToInsert.add(
                                        HabitProgressEntryEntity(
                                            habitId = habitId,
                                            dateEpochDay = date.toEpochDay(),
                                            valueScaled = secondPart,
                                            note = "Later update",
                                            createdAtEpochMillis = dayBaseMillis + 4 * 3_600_000L
                                        )
                                    )
                                }
                                if (totalScaled >= target) {
                                    logsToInsert.add(
                                        HabitCompletionLogEntity(
                                            habitId = habitId,
                                            dateEpochDay = date.toEpochDay(),
                                            completedAtEpochMillis = dayBaseMillis + 4 * 3_600_000L
                                        )
                                    )
                                }
                            }
                        }

                        HabitTrackingType.DURATION -> {
                            val targetSeconds = spec.targetValueScaled ?: continue
                            val ratio = when {
                                roll < spec.completionRatePercent -> 1.0 + if (roll % 6 == 0) 0.2 else 0.0
                                roll < spec.completionRatePercent + 18 -> 0.5
                                else -> 0.0
                            }
                            if (ratio > 0.0) {
                                val totalSeconds = (targetSeconds * ratio).toLong().coerceAtLeast(60L)
                                entriesToInsert.add(
                                    HabitProgressEntryEntity(
                                        habitId = habitId,
                                        dateEpochDay = date.toEpochDay(),
                                        valueScaled = totalSeconds,
                                        note = "Focused session",
                                        createdAtEpochMillis = dayBaseMillis + 1_800_000L
                                    )
                                )
                                if (totalSeconds >= targetSeconds) {
                                    logsToInsert.add(
                                        HabitCompletionLogEntity(
                                            habitId = habitId,
                                            dateEpochDay = date.toEpochDay(),
                                            completedAtEpochMillis = dayBaseMillis + 1_800_000L + totalSeconds * 1_000L
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (logsToInsert.isNotEmpty()) {
                database.habitCompletionLogDao().insertAll(logsToInsert)
            }
            if (entriesToInsert.isNotEmpty()) {
                database.habitProgressEntryDao().insertAllStrict(entriesToInsert)
            }
        }

        return readStatus()
    }

    private suspend fun ensureCategories(): Map<String, Long> {
        val needed = listOf(
            Triple("Health", "heart", "emerald"),
            Triple("Fitness", "flame", "coral"),
            Triple("Focus", "bolt", "indigo"),
            Triple("Learning", "book", "blue"),
            Triple("Mindfulness", "moon", "teal"),
            Triple("Personal", "star", "amber")
        )
        val result = mutableMapOf<String, Long>()
        for ((name, icon, color) in needed) {
            val existing = database.habitCategoryDao().getByNameIgnoringCase(name)
            val id = if (existing != null) {
                existing.id
            } else {
                val nextOrder = database.habitCategoryDao().getNextSortOrder()
                database.habitCategoryDao().insert(
                    HabitCategoryEntity(
                        name = name,
                        iconKey = icon,
                        colorKey = color,
                        sortOrder = nextOrder,
                        isDemo = true
                    )
                )
            }
            result[name] = id
        }
        return result
    }

    private suspend fun insertDemoRoutines(createdAtBase: Long): Map<String, Long> {
        val specs = listOf(
            DemoRoutineSpec("morning", "Morning Productivity", "Energizing start to the day.", "flame", "amber", 6 * 60, 9 * 60),
            DemoRoutineSpec("study", "Study Routine", "Focused deep-learning block.", "book", "blue", 9 * 60 + 30, 12 * 60),
            DemoRoutineSpec("fitness", "Fitness Routine", "Strength, movement, and hydration.", "bolt", "coral", 17 * 60, 18 * 60 + 30),
            DemoRoutineSpec("evening", "Evening Wind-down", "Reflect, read, and sleep well.", "moon", "indigo", 21 * 60, 22 * 60 + 30),
            // Intentionally left empty for UI testing of collapsed empty routine cards.
            DemoRoutineSpec("weekend", "Weekend Routine", "Reset and prepare for the upcoming week.", "star", "teal", 9 * 60, 12 * 60)
        )
        val baseOrder = database.habitRoutineDao().getNextSortOrder()
        val ids = mutableMapOf<String, Long>()
        specs.forEachIndexed { idx, spec ->
            val uniqueName = if (database.habitRoutineDao().getByNameIgnoringCase(spec.name) == null) {
                spec.name
            } else {
                "${spec.name} (Demo)"
            }
            val id = database.habitRoutineDao().insert(
                HabitRoutineEntity(
                    name = uniqueName,
                    description = spec.description,
                    iconKey = spec.iconKey,
                    colorKey = spec.colorKey,
                    sortOrder = baseOrder + idx,
                    startTimeMinutes = spec.startMinutes,
                    endTimeMinutes = spec.endMinutes,
                    createdAtEpochMillis = createdAtBase + (idx * 500L),
                    isDemo = true
                )
            )
            ids[spec.key] = id
        }
        return ids
    }

    private fun isScheduledDay(spec: DemoHabitSpec, date: LocalDate): Boolean {
        if (spec.frequencyType == HabitFrequencyType.DAILY) return true
        if (spec.frequencyType == HabitFrequencyType.CUSTOM_WEEKLY) return true
        val bit = 1 shl (date.dayOfWeek.value - 1)
        return (spec.weekdaysMask and bit) != 0
    }

    /**
     * Deterministic pseudo-random roll in `0..99` so demo datasets are repeatable.
     */
    private fun deterministicRoll(habitIndex: Int, dayOffset: Int): Int {
        val raw = (habitIndex * 37 + dayOffset * 17 + (habitIndex * dayOffset * 3) + 13) % 100
        return if (raw < 0) raw + 100 else raw
    }

    private data class DemoRoutineSpec(
        val key: String,
        val name: String,
        val description: String,
        val iconKey: String,
        val colorKey: String,
        val startMinutes: Int,
        val endMinutes: Int
    )

    private data class DemoHabitSpec(
        val name: String,
        val description: String,
        val categoryName: String,
        val iconKey: String,
        val colorKey: String,
        val frequencyType: HabitFrequencyType = HabitFrequencyType.DAILY,
        val weekdaysMask: Int = ALL_DAYS_MASK,
        val weeklyTargetCount: Int = 7,
        val routineKey: String? = null,
        val routineSortOrder: Int = 0,
        val trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
        val targetValueScaled: Long? = null,
        val targetUnit: String = "",
        val targetDescription: String = "",
        val completionRatePercent: Int = 75
    )

    private fun buildDemoHabitSpecs(): List<DemoHabitSpec> {
        val monToFri = (1 shl (DayOfWeek.MONDAY.value - 1)) or
            (1 shl (DayOfWeek.TUESDAY.value - 1)) or
            (1 shl (DayOfWeek.WEDNESDAY.value - 1)) or
            (1 shl (DayOfWeek.THURSDAY.value - 1)) or
            (1 shl (DayOfWeek.FRIDAY.value - 1))

        return listOf(
            // 7 Standard habits
            DemoHabitSpec("Morning Walk", "Brisk 20-minute outdoor walk", "Fitness", "flame", "emerald", routineKey = "morning", routineSortOrder = 0, completionRatePercent = 82),
            DemoHabitSpec("Meditation", "Mindful breathing practice", "Mindfulness", "moon", "teal", routineKey = "morning", routineSortOrder = 1, completionRatePercent = 76),
            DemoHabitSpec("Daily Planning", "Review top 3 priorities", "Focus", "bolt", "amber", frequencyType = HabitFrequencyType.SELECTED_WEEKDAYS, weekdaysMask = monToFri, routineKey = "morning", routineSortOrder = 2, completionRatePercent = 85),
            DemoHabitSpec("Reading", "Evening book reading", "Learning", "book", "blue", routineKey = "evening", routineSortOrder = 0, completionRatePercent = 72),
            DemoHabitSpec("Exercise", "Full-body workout session", "Fitness", "flame", "coral", frequencyType = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 4, routineKey = "fitness", routineSortOrder = 0, completionRatePercent = 65),
            DemoHabitSpec("Journaling", "Write 3 highlights and reflections", "Mindfulness", "star", "indigo", routineKey = "evening", routineSortOrder = 1, completionRatePercent = 68),
            DemoHabitSpec("Sleep Before 11 PM", "Lights out for restful sleep", "Health", "moon", "indigo", routineKey = "evening", routineSortOrder = 2, completionRatePercent = 60),

            // 5 Numeric habits
            DemoHabitSpec("Drink Water", "Stay hydrated throughout the day", "Health", "drop", "teal", routineKey = "morning", routineSortOrder = 3, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 2_000_000L, targetUnit = "ml", targetDescription = "2,000 ml daily", completionRatePercent = 78),
            DemoHabitSpec("Read 30 pages", "Track pages completed", "Learning", "book", "blue", routineKey = "study", routineSortOrder = 0, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 30_000L, targetUnit = "pages", targetDescription = "30 pages per day", completionRatePercent = 64),
            DemoHabitSpec("Walk 10,000 steps", "Daily step target", "Fitness", "flame", "emerald", routineKey = "fitness", routineSortOrder = 1, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 10_000_000L, targetUnit = "steps", targetDescription = "10,000 steps daily", completionRatePercent = 70),
            DemoHabitSpec("Study 120 minutes", "Accumulated study minutes", "Learning", "bolt", "indigo", frequencyType = HabitFrequencyType.SELECTED_WEEKDAYS, weekdaysMask = monToFri, routineKey = "study", routineSortOrder = 1, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 120_000L, targetUnit = "min", targetDescription = "120 min on weekdays", completionRatePercent = 58),
            DemoHabitSpec("Save ₹500", "Daily savings goal", "Personal", "star", "amber", trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 500_000L, targetUnit = "₹", targetDescription = "Emergency fund", completionRatePercent = 74),

            // 3 Duration habits (seconds stored)
            DemoHabitSpec("Exercise for 30 minutes", "Timed cardio or strength", "Fitness", "bolt", "coral", routineKey = "fitness", routineSortOrder = 2, trackingType = HabitTrackingType.DURATION, targetValueScaled = 30L * 60L, targetUnit = "min", targetDescription = "30 min timed workout", completionRatePercent = 67),
            DemoHabitSpec("Study for 60 minutes", "Deep-work timer session", "Focus", "book", "blue", routineKey = "study", routineSortOrder = 2, trackingType = HabitTrackingType.DURATION, targetValueScaled = 60L * 60L, targetUnit = "min", targetDescription = "60 min focus block", completionRatePercent = 56),
            DemoHabitSpec("Meditation for 15 minutes", "Quiet timed mindfulness", "Mindfulness", "moon", "teal", routineKey = "evening", routineSortOrder = 3, trackingType = HabitTrackingType.DURATION, targetValueScaled = 15L * 60L, targetUnit = "min", targetDescription = "15 min calm session", completionRatePercent = 75)
        )
    }

    companion object {
        const val HISTORY_DAYS: Int = 30
        private const val ALL_DAYS_MASK: Int = 127
    }
}
