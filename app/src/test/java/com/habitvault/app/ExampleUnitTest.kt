package com.habitvault.app

import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitWithCategory
import com.habitvault.app.data.mapper.toDomain
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class ExampleUnitTest {
    @Test
    fun habitWithCategoryMapsToDomainModel() {
        val startDate = LocalDate.of(2026, 12, 1)
        val row = HabitWithCategory(
            habit = HabitEntity(
                id = 7L,
                name = "Morning walk",
                description = "20 minutes outdoors",
                isArchived = false,
                createdAtEpochMillis = 1_700_000_000_000L,
                categoryId = 2L,
                iconKey = "heart",
                colorKey = "emerald",
                frequencyType = "SELECTED_WEEKDAYS",
                weekdaysMask = 0b0010101, // Mon, Wed, Fri
                weeklyTargetCount = 3,
                reminderMinutesOfDay = 7 * 60 + 30,
                startDateEpochDay = startDate.toEpochDay()
            ),
            categoryName = "Health"
        )

        val domain = row.toDomain()

        assertEquals(7L, domain.id)
        assertEquals("Morning walk", domain.name)
        assertEquals("20 minutes outdoors", domain.description)
        assertEquals(2L, domain.categoryId)
        assertEquals("Health", domain.categoryName)
        assertEquals(HabitIcon.HEART, domain.icon)
        assertEquals(HabitColor.EMERALD, domain.color)
        assertEquals(HabitFrequencyType.SELECTED_WEEKDAYS, domain.frequency.type)
        assertEquals(
            setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            domain.frequency.selectedDays
        )
        assertEquals(LocalTime.of(7, 30), domain.reminderTime)
        assertEquals(startDate, domain.startDate)
    }
}
