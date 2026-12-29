package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.repository.CategoryDeleteOutcome
import com.habitvault.app.domain.usecase.SaveCategoryResult
import com.habitvault.app.domain.usecase.SaveCategoryUseCase
import com.habitvault.app.domain.usecase.SaveHabitResult
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitDatabaseAndRepositoryTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_habitvault_${System.nanoTime()}.db")
        database = openDatabase()
        repository = HabitRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        database.close()
        dbFile.delete()
    }

    private fun openDatabase(): HabitVaultDatabase =
        Room.databaseBuilder(context, HabitVaultDatabase::class.java, dbFile.absolutePath)
            .addMigrations(HabitVaultDatabase.MIGRATION_1_2, HabitVaultDatabase.MIGRATION_2_3)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()

    @Test
    fun createEditAndPersistHabitAcrossDatabaseReopen() = runTest {
        val categories = repository.observeCategories().first()
        assertTrue(categories.isNotEmpty())

        val healthCategoryId = categories.first { it.name == "Health" }.id
        val createdId = repository.createHabit(
            HabitDraft(
                name = "Drink water",
                description = "2L daily",
                categoryId = healthCategoryId,
                icon = HabitIcon.DROP,
                color = HabitColor.BLUE,
                frequency = HabitFrequency(type = HabitFrequencyType.DAILY),
                reminderTime = LocalTime.of(8, 15),
                startDate = LocalDate.of(2026, 12, 20)
            )
        )

        val saved = repository.observeHabitById(createdId).first()
        assertNotNull(saved)
        assertEquals("Drink water", saved!!.name)
        assertEquals("Health", saved.categoryName)
        assertEquals(HabitIcon.DROP, saved.icon)
        assertEquals(HabitColor.BLUE, saved.color)
        assertEquals(LocalTime.of(8, 15), saved.reminderTime)

        repository.updateHabit(
            createdId,
            HabitDraft(
                name = "Hydrate well",
                description = "2.5L daily",
                categoryId = healthCategoryId,
                icon = HabitIcon.HEART,
                color = HabitColor.EMERALD,
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
                    weeklyTargetCount = 2
                ),
                reminderTime = LocalTime.of(9, 0),
                startDate = LocalDate.of(2026, 12, 21)
            )
        )

        database.close()
        database = openDatabase()
        repository = HabitRepositoryImpl(database)

        val reloaded = repository.observeHabitById(createdId).first()
        assertNotNull(reloaded)
        assertEquals("Hydrate well", reloaded!!.name)
        assertEquals("2.5L daily", reloaded.description)
        assertEquals(HabitIcon.HEART, reloaded.icon)
        assertEquals(HabitColor.EMERALD, reloaded.color)
        assertEquals(
            setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
            reloaded.frequency.selectedDays
        )
        assertEquals(LocalTime.of(9, 0), reloaded.reminderTime)
        assertEquals(LocalDate.of(2026, 12, 21), reloaded.startDate)
    }

    @Test
    fun completionUncompletionAndDuplicatePrevention() = runTest {
        val date = LocalDate.of(2026, 12, 29)
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Read",
                description = "20 pages",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.BOOK,
                color = HabitColor.INDIGO,
                frequency = HabitFrequency(),
                reminderTime = null,
                startDate = date.minusDays(2)
            )
        )

        assertTrue(repository.setHabitCompletion(habitId, date, completed = true))
        assertFalse(repository.setHabitCompletion(habitId, date, completed = true))
        assertEquals(1, repository.observeAllCompletionLogs().first().size)

        assertFalse(repository.toggleHabitCompletion(habitId, date))
        assertEquals(0, repository.observeAllCompletionLogs().first().size)

        assertTrue(repository.toggleHabitCompletion(habitId, date))
        assertEquals(1, repository.observeAllCompletionLogs().first().size)
    }

    @Test
    fun deleteHabitCascadesCompletionLogs() = runTest {
        val date = LocalDate.of(2026, 12, 29)
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Stretch",
                description = "",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.FLAME,
                color = HabitColor.CORAL,
                frequency = HabitFrequency(),
                reminderTime = null,
                startDate = date
            )
        )
        repository.setHabitCompletion(habitId, date, completed = true)
        repository.setHabitCompletion(habitId, date.minusDays(1), completed = true)
        assertEquals(2, repository.observeAllCompletionLogs().first().size)

        repository.deleteHabit(habitId)

        assertNull(repository.observeHabitById(habitId).first())
        assertEquals(0, repository.observeAllCompletionLogs().first().size)
    }

    @Test
    fun saveHabitUseCaseValidatesRequiredNameAndWeekdays() = runTest {
        val useCase = SaveHabitUseCase(repository)

        val blankName = useCase(
            HabitDraft(
                name = "   ",
                description = "",
                categoryId = 1L,
                icon = HabitIcon.CHECK,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(),
                reminderTime = null,
                startDate = LocalDate.of(2026, 12, 29)
            )
        )
        assertTrue(blankName is SaveHabitResult.ValidationError)
        assertNotNull((blankName as SaveHabitResult.ValidationError).nameError)

        val emptyWeekdays = useCase(
            HabitDraft(
                name = "Gym",
                description = "",
                categoryId = 1L,
                icon = HabitIcon.BOLT,
                color = HabitColor.AMBER,
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = emptySet(),
                    weeklyTargetCount = 0
                ),
                reminderTime = null,
                startDate = LocalDate.of(2026, 12, 29)
            )
        )
        assertTrue(emptyWeekdays is SaveHabitResult.ValidationError)
        assertNotNull((emptyWeekdays as SaveHabitResult.ValidationError).scheduleError)
    }

    @Test
    fun customCategoryCrudReorderAndDeleteProtection() = runTest {
        val saveCategoryUseCase = SaveCategoryUseCase(repository)

        // Create custom category.
        val createResult = saveCategoryUseCase(
            HabitCategoryDraft(name = "Music", icon = HabitIcon.STAR, color = HabitColor.ROSE)
        )
        assertTrue(createResult is SaveCategoryResult.Success)
        val musicId = (createResult as SaveCategoryResult.Success).categoryId

        // Reject case-insensitive duplicate name.
        val dupResult = saveCategoryUseCase(
            HabitCategoryDraft(name = "music", icon = HabitIcon.BOLT, color = HabitColor.BLUE)
        )
        assertTrue(dupResult is SaveCategoryResult.ValidationError)

        // Edit custom category icon, color, and name.
        val editResult = saveCategoryUseCase(
            HabitCategoryDraft(name = "Practice", icon = HabitIcon.FLAME, color = HabitColor.AMBER),
            editingCategoryId = musicId
        )
        assertTrue(editResult is SaveCategoryResult.Success)

        // Move Practice to index 0 and verify persistence across reopen.
        val beforeOrder = repository.observeCategories().first().map { it.id }
        val newOrder = listOf(musicId) + beforeOrder.filterNot { it == musicId }
        repository.reorderCategories(newOrder)

        database.close()
        database = openDatabase()
        repository = HabitRepositoryImpl(database)

        val afterCategories = repository.observeCategories().first()
        assertEquals(musicId, afterCategories.first().id)
        assertEquals("Practice", afterCategories.first().name)
        assertEquals(HabitIcon.FLAME, afterCategories.first().icon)
        assertEquals(HabitColor.AMBER.key, afterCategories.first().colorKey)

        // Protect category referenced by an existing habit.
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Guitar",
                description = "30 mins",
                categoryId = musicId,
                icon = HabitIcon.STAR,
                color = HabitColor.AMBER,
                frequency = HabitFrequency(),
                reminderTime = null,
                startDate = LocalDate.of(2026, 12, 29)
            )
        )
        val blocked = repository.deleteCategoryIfUnused(musicId)
        assertTrue(blocked is CategoryDeleteOutcome.InUse)
        assertEquals(1, (blocked as CategoryDeleteOutcome.InUse).habitCount)

        // Removing the referencing habit allows deleting the category.
        repository.deleteHabit(habitId)
        assertEquals(CategoryDeleteOutcome.Deleted, repository.deleteCategoryIfUnused(musicId))
    }
}
