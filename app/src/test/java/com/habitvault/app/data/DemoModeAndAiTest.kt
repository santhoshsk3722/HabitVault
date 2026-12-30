package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.ai.AiCredentialStore
import com.habitvault.app.data.ai.AiPreferencesStore
import com.habitvault.app.data.ai.AiRepositoryImpl
import com.habitvault.app.data.ai.CredentialCipher
import com.habitvault.app.data.ai.OpenAiCompatibleCloudProvider
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.demo.DemoDataManager
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.ai.AiCoachingStyle
import com.habitvault.app.domain.ai.AiConfiguration
import com.habitvault.app.domain.ai.AiError
import com.habitvault.app.domain.ai.AiErrorKind
import com.habitvault.app.domain.ai.AiPreferences
import com.habitvault.app.domain.ai.AiProvider
import com.habitvault.app.domain.ai.AiRequest
import com.habitvault.app.domain.ai.AiResponse
import com.habitvault.app.domain.ai.AiResponseValidator
import com.habitvault.app.domain.ai.AiResult
import com.habitvault.app.domain.ai.LocalInsightEngine
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

private class TestDateProvider(initial: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(initial)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

private class TestReminderScheduler : HabitReminderScheduler {
    override fun scheduleReminder(habit: Habit) = Unit
    override fun cancelReminder(habitId: Long) = Unit
    override fun rescheduleAll(habits: List<Habit>) = Unit
}

private class TestXorCipher : CredentialCipher {
    override fun encrypt(plaintext: String): Pair<String, String> {
        val masked = plaintext.toByteArray(Charsets.UTF_8).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        return Base64.getEncoder().encodeToString(masked) to Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4))
    }

    override fun decrypt(ciphertextBase64: String, ivBase64: String): String? {
        val masked = Base64.getDecoder().decode(ciphertextBase64)
        val raw = masked.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        return String(raw, Charsets.UTF_8)
    }
}

private class FakeAiProvider(
    private var handler: suspend (AiConfiguration, String, AiRequest) -> AiResult<AiResponse>
) : AiProvider {
    var lastRequest: AiRequest? = null

    override suspend fun complete(
        configuration: AiConfiguration,
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> {
        lastRequest = request
        return handler(configuration, apiKey, request)
    }

    override suspend fun testConnection(configuration: AiConfiguration, apiKey: String): AiResult<String> =
        when (val res = complete(configuration, apiKey, AiRequest("ping", "ping"))) {
            is AiResult.Success -> AiResult.Success("Connected")
            is AiResult.Failure -> res
        }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DemoModeAndAiTest {

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var demoManager: DemoDataManager
    private lateinit var widgetRefreshes: AtomicInteger
    private val today = LocalDate.of(2026, 3, 18)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AiPreferencesStore(context).resetToDefaults()
        AiCredentialStore(context, TestXorCipher()).removeApiKey()
        widgetRefreshes = AtomicInteger(0)
        database = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(database = database, onDataChanged = { widgetRefreshes.incrementAndGet() })
        demoManager = DemoDataManager(
            database = database,
            currentDateProvider = TestDateProvider(today),
            onDataChanged = { widgetRefreshes.incrementAndGet() },
            zoneIdProvider = { ZoneId.of("UTC") }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun demoDataLoadsIdempotentlyWithoutFutureDatesOrRemindersAndPreservesGenuineRecords() = runTest {
        // Seed one genuine user habit before loading demo data.
        val genuineId = repository.createHabit(
            HabitDraft(
                name = "My Personal Habit",
                description = "Do not touch",
                categoryId = 1L,
                icon = HabitIcon.CHECK,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(),
                reminderTime = LocalTime.of(8, 0),
                startDate = today
            )
        )
        repository.setHabitCompletion(genuineId, today, true)

        val firstLoad = demoManager.loadDemoData()
        assertTrue(firstLoad.status.isLoaded)
        assertEquals(15, firstLoad.status.demoHabitCount)
        assertEquals(5, firstLoad.status.demoRoutineCount)
        assertTrue(firstLoad.status.demoCompletionLogCount > 50)
        assertTrue(firstLoad.status.demoProgressEntryCount > 40)

        // Repeated load must be idempotent (no duplicates).
        val secondLoad = demoManager.loadDemoData()
        assertEquals(firstLoad.status, secondLoad.status)

        // Verify all tracking types, zero demo reminders, and zero future dates.
        val allHabits = database.habitDao().getAllHabits()
        val demoHabits = allHabits.filter { it.isDemo }
        assertEquals(15, demoHabits.size)
        assertEquals(7, demoHabits.count { it.trackingType == HabitTrackingType.STANDARD.key })
        assertEquals(5, demoHabits.count { it.trackingType == HabitTrackingType.NUMERIC.key })
        assertEquals(3, demoHabits.count { it.trackingType == HabitTrackingType.DURATION.key })
        assertTrue(demoHabits.all { it.reminderMinutesOfDay == null })
        assertTrue(database.habitCompletionLogDao().getAllLogs().all { it.dateEpochDay <= today.toEpochDay() })
        assertTrue(database.habitProgressEntryDao().getAllEntries().all { it.dateEpochDay <= today.toEpochDay() })

        // Verify empty routine exists for UI testing ("Weekend Routine").
        val weekend = database.habitRoutineDao().getByNameIgnoringCase("Weekend Routine")
        assertNotNull(weekend)
        assertEquals(0, database.habitRoutineDao().countHabitsInRoutine(weekend!!.id))

        // Verify user backups strictly exclude demo data!
        val backupManager = LocalBackupManager(
            context = context,
            database = database,
            habitRepository = repository,
            reminderScheduler = TestReminderScheduler(),
            currentDateProvider = TestDateProvider(today)
        )
        val backup = backupManager.buildBackupPayload()
        assertEquals(1, backup.habits.size)
        assertEquals("My Personal Habit", backup.habits.single().name)
        assertTrue(backup.routines.isEmpty())
        assertEquals(1, backup.completionLogs.size)
        assertTrue(backup.progressEntries.isEmpty())

        // Reset produces exact same deterministic counts.
        val reset = demoManager.resetDemoData()
        assertEquals(firstLoad.status.demoHabitCount, reset.status.demoHabitCount)
        assertEquals(firstLoad.status.demoCompletionLogCount, reset.status.demoCompletionLogCount)
        assertEquals(firstLoad.status.demoProgressEntryCount, reset.status.demoProgressEntryCount)

        // Remove deletes ALL demo records while leaving genuine user habit & log intact.
        val removed = demoManager.removeDemoData()
        assertFalse(removed.status.isLoaded)
        assertEquals(0, database.habitDao().countDemoHabits())
        assertEquals(0, database.habitRoutineDao().countDemoRoutines())
        assertEquals(0, database.habitCompletionLogDao().countDemoLogs())
        assertEquals(0, database.habitProgressEntryDao().countDemoEntries())
        assertEquals(1, database.habitDao().getGenuineHabits().size)
        assertEquals(genuineId, database.habitDao().getGenuineHabits().single().id)
        assertEquals(1, database.habitCompletionLogDao().getGenuineLogs().size)
    }

    @Test
    fun localInsightEngineComputesRealStatsWithoutFabrication() = runTest {
        demoManager.loadDemoData()
        val habits = repository.observeAllHabits().first()
        val routines = repository.observeRoutines().first()
        val logs = repository.observeAllCompletionLogs().first()
        val entries = repository.observeAllProgressEntries().first()

        val report = LocalInsightEngine.analyze(
            today = today,
            habits = habits,
            routines = routines,
            completedDatesByHabit = logs.groupBy { it.habitId }.mapValues { (_, l) -> l.map { it.date }.toSet() },
            progressEntriesByHabit = entries.groupBy { it.habitId }
        )

        assertEquals(15, report.activeHabitCount)
        assertTrue(report.weeklyScheduledCount > 0)
        assertNotNull(report.weeklyCompletionPercent)
        assertTrue(report.goalAverages.isNotEmpty())
        assertTrue(report.routineStats.isNotEmpty())
        assertTrue(report.insights.isNotEmpty())
    }

    @Test
    fun endpointValidationRejectsInsecureUrlsAndCredentialStoreEncryptsAndRemoves() {
        assertNull(OpenAiCompatibleCloudProvider.validateHttpsEndpoint("http://api.openai.com/v1/chat/completions"))
        assertNull(OpenAiCompatibleCloudProvider.validateHttpsEndpoint("https://user:pass@api.openai.com/v1"))
        assertNull(OpenAiCompatibleCloudProvider.validateHttpsEndpoint("not-a-url"))
        assertNotNull(OpenAiCompatibleCloudProvider.validateHttpsEndpoint("https://api.openai.com/v1/chat/completions"))

        val store = AiCredentialStore(context, TestXorCipher())
        assertFalse(store.hasApiKey())
        store.saveApiKey("sk-test-secret-1234")
        assertTrue(store.hasApiKey())
        assertEquals("sk-test-secret-1234", store.readApiKey())
        store.removeApiKey()
        assertFalse(store.hasApiKey())
        assertNull(store.readApiKey())
    }

    @Test
    fun responseValidatorRejectsMalformedJsonAndSanitizesPromptInjection() {
        val malformed = AiResponseValidator.parseHabitSuggestions("Sure! Here are some habits:")
        assertTrue(malformed is AiResult.Failure)

        val injectedJson = """
            {"habits":[{
                "name":"Read <script>alert(1)</script> DROP TABLE habits",
                "description":"Read daily",
                "trackingType":"NUMERIC",
                "target":20,
                "unit":"pages",
                "frequency":"SELECTED_WEEKDAYS",
                "weekdays":["MON","WED","FRI"],
                "reminderTime":"21:00",
                "explanation":"Helps wind down"
            }]}
        """.trimIndent()
        val parsed = AiResponseValidator.parseHabitSuggestions(injectedJson)
        assertTrue(parsed is AiResult.Success)
        val item = (parsed as AiResult.Success).value.single()
        assertFalse(item.name.contains("script", ignoreCase = true))
        assertFalse(item.name.contains("DROP TABLE", ignoreCase = true))
        assertEquals(HabitTrackingType.NUMERIC, item.trackingType)
        assertEquals(20_000L, item.targetValueScaled)
        assertEquals("pages", item.targetUnit)
        assertEquals(3, item.selectedWeekdays.size)
        assertEquals(LocalTime.of(21, 0), item.suggestedReminderTime)
    }

    @Test
    fun cloudAiRespectsDisabledDefaultPrivacyModeAndErrorHandling() = runTest {
        val prefsStore = AiPreferencesStore(context)
        val credStore = AiCredentialStore(context, TestXorCipher())
        val fakeProvider = FakeAiProvider { _, _, _ ->
            AiResult.Success(
                AiResponse(
                    rawText = """{"interpretation":"Keep going","recommendations":["Focus on mornings"]}""",
                    modelUsed = "test-model",
                    providerHost = "example.com"
                )
            )
        }
        val repo = AiRepositoryImpl(prefsStore, credStore, fakeProvider)

        // Disabled by default -> refuses without hitting network!
        val disabledRes = repo.testConnection()
        assertTrue(disabledRes is AiResult.Failure)
        assertEquals(AiErrorKind.DISABLED, (disabledRes as AiResult.Failure).error.kind)
        assertNull(fakeProvider.lastRequest)

        // Enable cloud AI + add credential -> verify aggregated stats by default (no habit names leaked!).
        prefsStore.save(AiPreferences(cloudAiEnabled = true, allowDetailedHabitSharing = false, coachingStyle = AiCoachingStyle.DIRECT))
        credStore.saveApiKey("sk-demo-key")
        val report = LocalInsightEngine.analyze(today, emptyList(), emptyList(), emptyMap(), emptyMap())
        val coachRes = repo.askCoach("How am I doing?", report, prefsStore.read())
        assertTrue(coachRes is AiResult.Success)
        assertFalse((coachRes as AiResult.Success).value.sharedDetailedData)
        assertFalse(fakeProvider.lastRequest!!.userPrompt.contains("Neglected habits:"))

        // Rate-limit / timeout error propagation.
        val errorRepo = AiRepositoryImpl(
            prefsStore,
            credStore,
            FakeAiProvider { _, _, _ -> AiResult.Failure(AiError(AiErrorKind.RATE_LIMITED, "HTTP 429")) }
        )
        val errRes = errorRepo.askCoach("Test", report, prefsStore.read())
        assertTrue(errRes is AiResult.Failure)
        assertEquals(AiErrorKind.RATE_LIMITED, (errRes as AiResult.Failure).error.kind)
    }
}
