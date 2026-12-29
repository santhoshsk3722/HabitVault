package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitWithProgress
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

data class RoutinePlannerGroup(
    val routine: HabitRoutine?, // null represents the Unassigned group.
    val habits: List<HabitWithProgress>,
    val completedCount: Int,
    val scheduledCount: Int,
    val completionPercent: Int,
    val eligibleIncompleteIds: List<Long>,
    val isCurrent: Boolean,
    val isUpcoming: Boolean
)

data class DailyPlannerSnapshot(
    val date: LocalDate,
    val summary: DailyProgressSummary,
    val remainingScheduledCount: Int,
    val currentRoutine: HabitRoutine?,
    val upcomingRoutine: HabitRoutine?,
    val routineGroups: List<RoutinePlannerGroup>,
    val unassignedGroup: RoutinePlannerGroup?
)

object RoutinePlannerCalculator {

    fun calculateDailyPlanner(
        date: LocalDate,
        nowTime: LocalTime,
        routines: List<HabitRoutine>,
        habits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        entriesOnDateByHabit: Map<Long, List<HabitProgressEntry>> = emptyMap()
    ): DailyPlannerSnapshot {
        val activeHabits = habits.filter { !it.isArchived }
        val completedIdsOnDate = completedDatesByHabit
            .filterValues { date in it }
            .keys

        // Reuse the single source-of-truth daily progress calculator.
        val summary = HabitStreakCalculator.calculateDailyProgress(
            date = date,
            habits = activeHabits,
            completedHabitIdsOnDate = completedIdsOnDate
        )

        val scheduledWithProgress = activeHabits
            .map { habit ->
                val base = HabitStreakCalculator.calculateHabitWithProgress(
                    habit = habit,
                    completedDates = completedDatesByHabit[habit.id].orEmpty(),
                    selectedDate = date
                )
                val habitEntries = entriesOnDateByHabit[habit.id].orEmpty()
                val measurable = HabitProgressCalculator.calculateDailySummary(
                    habit = habit,
                    entries = habitEntries,
                    date = date
                )
                base.copy(
                    measurableProgress = measurable,
                    entriesOnSelectedDate = habitEntries
                )
            }
            .filter { it.isScheduledOnSelectedDate }

        val orderedRoutines = routines.sortedWith(
            compareBy<HabitRoutine> { it.sortOrder }.thenBy { it.name.lowercase() }
        )
        val routineIds = orderedRoutines.mapTo(mutableSetOf()) { it.id }

        val currentRoutine = orderedRoutines.firstOrNull { it.containsTime(nowTime) }
        val upcomingRoutine = orderedRoutines
            .filter { it.id != currentRoutine?.id }
            .minByOrNull { it.minutesUntilStart(nowTime) }

        val habitsByRoutineId = scheduledWithProgress
            .filter { it.habit.routineId != null && it.habit.routineId in routineIds }
            .groupBy { it.habit.routineId }

        val routineGroups = orderedRoutines.map { routine ->
            val routineHabits = habitsByRoutineId[routine.id].orEmpty()
                .sortedWith(
                    compareBy<HabitWithProgress> { it.habit.routineSortOrder }
                        .thenByDescending { it.habit.createdAtEpochMillis }
                        .thenByDescending { it.habit.id }
                )
            buildGroup(
                routine = routine,
                habits = routineHabits,
                isCurrent = routine.id == currentRoutine?.id,
                isUpcoming = routine.id == upcomingRoutine?.id
            )
        }

        val unassignedHabits = scheduledWithProgress
            .filter { it.habit.routineId == null || it.habit.routineId !in routineIds }
            .sortedWith(
                compareBy<HabitWithProgress> { it.habit.routineSortOrder }
                    .thenByDescending { it.habit.createdAtEpochMillis }
                    .thenByDescending { it.habit.id }
            )

        val unassignedGroup = if (unassignedHabits.isNotEmpty() || orderedRoutines.isEmpty()) {
            if (unassignedHabits.isEmpty()) {
                null
            } else {
                buildGroup(
                    routine = null,
                    habits = unassignedHabits,
                    isCurrent = false,
                    isUpcoming = false
                )
            }
        } else {
            null
        }

        return DailyPlannerSnapshot(
            date = date,
            summary = summary,
            remainingScheduledCount = (summary.scheduledTodayCount - summary.completedTodayCount).coerceAtLeast(0),
            currentRoutine = currentRoutine,
            upcomingRoutine = upcomingRoutine,
            routineGroups = routineGroups,
            unassignedGroup = unassignedGroup
        )
    }

    private fun buildGroup(
        routine: HabitRoutine?,
        habits: List<HabitWithProgress>,
        isCurrent: Boolean,
        isUpcoming: Boolean
    ): RoutinePlannerGroup {
        val scheduledCount = habits.size
        val completedCount = habits.count { it.isCompletedOnSelectedDate }
        val percent = if (scheduledCount == 0) {
            0
        } else {
            ((completedCount * 100f) / scheduledCount).roundToInt().coerceIn(0, 100)
        }
        val eligibleIncomplete = habits
            .filter { !it.isCompletedOnSelectedDate }
            .map { it.habit.id }

        return RoutinePlannerGroup(
            routine = routine,
            habits = habits,
            completedCount = completedCount,
            scheduledCount = scheduledCount,
            completionPercent = percent,
            eligibleIncompleteIds = eligibleIncomplete,
            isCurrent = isCurrent,
            isUpcoming = isUpcoming
        )
    }
}
