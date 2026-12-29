package com.habitvault.app.domain

import com.habitvault.app.domain.logic.ReminderScheduleCalculator
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderScheduleCalculatorTest {

    private fun habit(
        reminderTime: LocalTime? = LocalTime.of(9, 0),
        startDate: LocalDate = LocalDate.of(2026, 12, 1),
        frequency: HabitFrequency = HabitFrequency(),
        isArchived: Boolean = false
    ): Habit = Habit(
        id = 1L,
        name = "Morning habit",
        description = "",
        categoryId = 1L,
        categoryName = "General",
        icon = HabitIcon.CHECK,
        color = HabitColor.TEAL,
        frequency = frequency,
        reminderTime = reminderTime,
        startDate = startDate,
        isArchived = isArchived,
        createdAtEpochMillis = 0L
    )

    @Test
    fun dailyReminderSchedulesLaterTodayOrTomorrow() {
        val zone = ZoneId.of("UTC")
        val daily = habit(reminderTime = LocalTime.of(9, 30))

        val before = ZonedDateTime.of(2026, 12, 29, 8, 0, 0, 0, zone)
        val triggerToday = ReminderScheduleCalculator.computeNextTriggerMillis(daily, before)!!
        assertEquals(
            ZonedDateTime.of(2026, 12, 29, 9, 30, 0, 0, zone),
            Instant.ofEpochMilli(triggerToday).atZone(zone)
        )

        val after = ZonedDateTime.of(2026, 12, 29, 10, 0, 0, 0, zone)
        val triggerTomorrow = ReminderScheduleCalculator.computeNextTriggerMillis(daily, after)!!
        assertEquals(
            ZonedDateTime.of(2026, 12, 30, 9, 30, 0, 0, zone),
            Instant.ofEpochMilli(triggerTomorrow).atZone(zone)
        )
    }

    @Test
    fun reminderRespectsStartDateArchivedAndMissingTime() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 29, 8, 0, 0, 0, zone)

        val futureStart = habit(startDate = LocalDate.of(2027, 1, 2), reminderTime = LocalTime.of(7, 0))
        val futureTrigger = ReminderScheduleCalculator.computeNextTriggerMillis(futureStart, now)!!
        assertEquals(
            ZonedDateTime.of(2027, 1, 2, 7, 0, 0, 0, zone),
            Instant.ofEpochMilli(futureTrigger).atZone(zone)
        )

        assertNull(ReminderScheduleCalculator.computeNextTriggerMillis(habit(isArchived = true), now))
        assertNull(ReminderScheduleCalculator.computeNextTriggerMillis(habit(reminderTime = null), now))
    }

    @Test
    fun selectedWeekdaysSkipsUnscheduledDays() {
        val zone = ZoneId.of("UTC")
        // Tuesday Dec 29, 2026 at 10:00 -> next Mon/Wed/Fri is Wednesday Dec 30.
        val tuesday = ZonedDateTime.of(2026, 12, 29, 10, 0, 0, 0, zone)
        val mwf = habit(
            reminderTime = LocalTime.of(8, 0),
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )

        val next = ReminderScheduleCalculator.computeNextTriggerMillis(mwf, tuesday)!!
        assertEquals(
            ZonedDateTime.of(2026, 12, 30, 8, 0, 0, 0, zone),
            Instant.ofEpochMilli(next).atZone(zone)
        )

        // Wednesday Dec 30 after 08:00 -> skips Thursday -> Friday Jan 1, 2027.
        val wedAfter = ZonedDateTime.of(2026, 12, 30, 9, 0, 0, 0, zone)
        val afterNext = ReminderScheduleCalculator.computeNextTriggerMillis(mwf, wedAfter)!!
        assertEquals(
            ZonedDateTime.of(2027, 1, 1, 8, 0, 0, 0, zone),
            Instant.ofEpochMilli(afterNext).atZone(zone)
        )
    }

    @Test
    fun timezoneChangeAdjustsTriggerInstant() {
        val daily = habit(reminderTime = LocalTime.of(9, 0))
        val utcNow = ZonedDateTime.of(2026, 12, 29, 2, 0, 0, 0, ZoneId.of("UTC"))
        val istNow = ZonedDateTime.of(2026, 12, 29, 2, 0, 0, 0, ZoneId.of("Asia/Kolkata"))

        val utcTrigger = ReminderScheduleCalculator.computeNextTriggerMillis(daily, utcNow)!!
        val istTrigger = ReminderScheduleCalculator.computeNextTriggerMillis(daily, istNow)!!
        assertNotEquals(utcTrigger, istTrigger)
    }

    @Test
    fun shouldNotifyNowChecksActiveCompletedStartDateAndWeekday() {
        val zone = ZoneId.of("UTC")
        val tuesday = ZonedDateTime.of(2026, 12, 29, 9, 0, 0, 0, zone)
        val daily = habit()
        val mwf = habit(
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )

        assertTrue(ReminderScheduleCalculator.shouldNotifyNow(daily, isCompletedToday = false, now = tuesday))
        assertFalse(ReminderScheduleCalculator.shouldNotifyNow(daily, isCompletedToday = true, now = tuesday))
        assertFalse(ReminderScheduleCalculator.shouldNotifyNow(mwf, isCompletedToday = false, now = tuesday))
        assertFalse(
            ReminderScheduleCalculator.shouldNotifyNow(
                habit(startDate = LocalDate.of(2026, 12, 30)),
                isCompletedToday = false,
                now = tuesday
            )
        )
    }
}
