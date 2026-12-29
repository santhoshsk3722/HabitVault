package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import java.time.LocalDate
import java.time.ZonedDateTime

object ReminderScheduleCalculator {

    /**
     * Computes the next epoch millisecond trigger time strictly after [now],
     * respecting habit active status, start date, reminder time, and frequency.
     *
     * Returns null when the habit should not have an active reminder scheduled.
     */
    fun computeNextTriggerMillis(
        habit: Habit,
        now: ZonedDateTime
    ): Long? {
        if (habit.isArchived) return null
        val reminderTime = habit.reminderTime ?: return null
        if (habit.frequency.type == HabitFrequencyType.SELECTED_WEEKDAYS &&
            habit.frequency.selectedDays.isEmpty()
        ) {
            return null
        }

        val today = now.toLocalDate()
        val firstCandidateDate: LocalDate = if (today.isBefore(habit.startDate)) {
            habit.startDate
        } else {
            today
        }

        for (dayOffset in 0L..7L) {
            val candidateDate = firstCandidateDate.plusDays(dayOffset)
            if (!habit.frequency.isScheduledOn(candidateDate)) continue

            val candidateDateTime = candidateDate.atTime(reminderTime).atZone(now.zone)
            if (candidateDateTime.isAfter(now)) {
                return candidateDateTime.toInstant().toEpochMilli()
            }
        }
        return null
    }

    /**
     * Checks whether a reminder that just fired at [now] is still eligible to notify.
     */
    fun shouldNotifyNow(
        habit: Habit,
        isCompletedToday: Boolean,
        now: ZonedDateTime
    ): Boolean {
        if (habit.isArchived) return false
        if (habit.reminderTime == null) return false
        if (isCompletedToday) return false
        val today = now.toLocalDate()
        if (today.isBefore(habit.startDate)) return false
        if (!habit.frequency.isScheduledOn(today)) return false
        return true
    }
}
