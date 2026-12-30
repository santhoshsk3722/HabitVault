package com.habitvault.app.data.backup

import com.habitvault.app.domain.backup.BackupBudget
import com.habitvault.app.domain.backup.BackupCategory
import com.habitvault.app.domain.backup.BackupCompletionLog
import com.habitvault.app.domain.backup.BackupFinanceBundle
import com.habitvault.app.domain.backup.BackupFinanceCategory
import com.habitvault.app.domain.backup.BackupHabit
import com.habitvault.app.domain.backup.BackupHabitSavingsRule
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.backup.BackupPreferences
import com.habitvault.app.domain.backup.BackupProgressEntry
import com.habitvault.app.domain.backup.BackupRecurringRule
import com.habitvault.app.domain.backup.BackupRoutine
import com.habitvault.app.domain.backup.BackupSavingsContribution
import com.habitvault.app.domain.backup.BackupSavingsGoal
import com.habitvault.app.domain.backup.BackupTransaction
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitTrackingType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object BackupJsonCodec {

    private val VALID_FREQUENCY_TYPES = HabitFrequencyType.entries.map { it.key }.toSet()
    private val VALID_TRACKING_TYPES = HabitTrackingType.entries.map { it.key }.toSet()

    fun encode(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("format", payload.format)
        root.put("backupVersion", payload.backupVersion)
        root.put("dbSchemaVersion", payload.dbSchemaVersion)
        root.put("exportedAtEpochMillis", payload.exportedAtEpochMillis)
        root.put("appVersionName", payload.appVersionName)

        val categoriesArray = JSONArray()
        for (cat in payload.categories) {
            categoriesArray.put(
                JSONObject().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("iconKey", cat.iconKey)
                    put("colorKey", cat.colorKey)
                    put("sortOrder", cat.sortOrder)
                }
            )
        }
        root.put("categories", categoriesArray)

        val routinesArray = JSONArray()
        for (routine in payload.routines) {
            routinesArray.put(
                JSONObject().apply {
                    put("id", routine.id)
                    put("name", routine.name)
                    put("description", routine.description)
                    put("iconKey", routine.iconKey)
                    put("colorKey", routine.colorKey)
                    put("sortOrder", routine.sortOrder)
                    put("startTimeMinutes", routine.startTimeMinutes)
                    put("endTimeMinutes", routine.endTimeMinutes)
                    put("createdAtEpochMillis", routine.createdAtEpochMillis)
                }
            )
        }
        root.put("routines", routinesArray)

        val habitsArray = JSONArray()
        for (habit in payload.habits) {
            habitsArray.put(
                JSONObject().apply {
                    put("id", habit.id)
                    put("name", habit.name)
                    put("description", habit.description)
                    put("isArchived", habit.isArchived)
                    put("createdAtEpochMillis", habit.createdAtEpochMillis)
                    put("categoryId", habit.categoryId)
                    put("iconKey", habit.iconKey)
                    put("colorKey", habit.colorKey)
                    put("frequencyType", habit.frequencyType)
                    put("weekdaysMask", habit.weekdaysMask)
                    put("weeklyTargetCount", habit.weeklyTargetCount)
                    if (habit.reminderMinutesOfDay != null) {
                        put("reminderMinutesOfDay", habit.reminderMinutesOfDay)
                    } else {
                        put("reminderMinutesOfDay", JSONObject.NULL)
                    }
                    put("startDateEpochDay", habit.startDateEpochDay)
                    if (habit.routineId != null) {
                        put("routineId", habit.routineId)
                    } else {
                        put("routineId", JSONObject.NULL)
                    }
                    put("routineSortOrder", habit.routineSortOrder)
                    put("trackingType", habit.trackingType)
                    if (habit.targetValueScaled != null) {
                        put("targetValueScaled", habit.targetValueScaled)
                    } else {
                        put("targetValueScaled", JSONObject.NULL)
                    }
                    put("targetUnit", habit.targetUnit)
                    put("targetDescription", habit.targetDescription)
                }
            )
        }
        root.put("habits", habitsArray)

        val logsArray = JSONArray()
        for (log in payload.completionLogs) {
            logsArray.put(
                JSONObject().apply {
                    put("id", log.id)
                    put("habitId", log.habitId)
                    put("dateEpochDay", log.dateEpochDay)
                    put("completedAtEpochMillis", log.completedAtEpochMillis)
                }
            )
        }
        root.put("completionLogs", logsArray)

        val entriesArray = JSONArray()
        for (entry in payload.progressEntries) {
            entriesArray.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("habitId", entry.habitId)
                    put("dateEpochDay", entry.dateEpochDay)
                    put("valueScaled", entry.valueScaled)
                    put("note", entry.note)
                    put("createdAtEpochMillis", entry.createdAtEpochMillis)
                }
            )
        }
        root.put("progressEntries", entriesArray)

        payload.finance?.let { fin ->
            val finObj = JSONObject()
            finObj.put(
                "categories",
                JSONArray().apply {
                    fin.categories.forEach { c ->
                        put(
                            JSONObject().apply {
                                put("id", c.id)
                                put("name", c.name)
                                put("type", c.type)
                                put("iconKey", c.iconKey)
                                put("colorKey", c.colorKey)
                                put("sortOrder", c.sortOrder)
                            }
                        )
                    }
                }
            )
            finObj.put(
                "recurringRules",
                JSONArray().apply {
                    fin.recurringRules.forEach { r ->
                        put(
                            JSONObject().apply {
                                put("id", r.id)
                                put("type", r.type)
                                put("title", r.title)
                                put("amountMinor", r.amountMinor)
                                put("currencyCode", r.currencyCode)
                                put("categoryId", r.categoryId)
                                put("paymentMethod", r.paymentMethod)
                                put("frequency", r.frequency)
                                put("intervalCount", r.intervalCount)
                                put("startDateEpochDay", r.startDateEpochDay)
                                put("nextOccurrenceEpochDay", r.nextOccurrenceEpochDay)
                                put("endDateEpochDay", r.endDateEpochDay ?: JSONObject.NULL)
                                put("status", r.status)
                                put("createdAtEpochMillis", r.createdAtEpochMillis)
                            }
                        )
                    }
                }
            )
            finObj.put(
                "transactions",
                JSONArray().apply {
                    fin.transactions.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("id", t.id)
                                put("type", t.type)
                                put("amountMinor", t.amountMinor)
                                put("currencyCode", t.currencyCode)
                                put("categoryId", t.categoryId ?: JSONObject.NULL)
                                put("merchant", t.merchant)
                                put("note", t.note)
                                put("paymentMethod", t.paymentMethod)
                                put("accountLast4", t.accountLast4)
                                put("occurredDateEpochDay", t.occurredDateEpochDay)
                                put("occurredAtEpochMillis", t.occurredAtEpochMillis)
                                put("recurringRuleId", t.recurringRuleId ?: JSONObject.NULL)
                                put("recurringOccurrenceDay", t.recurringOccurrenceDay ?: JSONObject.NULL)
                                put("createdAtEpochMillis", t.createdAtEpochMillis)
                            }
                        )
                    }
                }
            )
            finObj.put(
                "budgets",
                JSONArray().apply {
                    fin.budgets.forEach { b ->
                        put(
                            JSONObject().apply {
                                put("id", b.id)
                                put("yearMonth", b.yearMonth)
                                put("categoryId", b.categoryId ?: JSONObject.NULL)
                                put("limitMinor", b.limitMinor)
                                put("currencyCode", b.currencyCode)
                                put("alertThresholdPercent", b.alertThresholdPercent)
                                put("rolloverEnabled", b.rolloverEnabled)
                            }
                        )
                    }
                }
            )
            finObj.put(
                "savingsGoals",
                JSONArray().apply {
                    fin.savingsGoals.forEach { g ->
                        put(
                            JSONObject().apply {
                                put("id", g.id)
                                put("name", g.name)
                                put("description", g.description)
                                put("targetMinor", g.targetMinor)
                                put("currencyCode", g.currencyCode)
                                put("targetDateEpochDay", g.targetDateEpochDay ?: JSONObject.NULL)
                                put("iconKey", g.iconKey)
                                put("colorKey", g.colorKey)
                                put("status", g.status)
                                put("isArchived", g.isArchived)
                                put("createdAtEpochMillis", g.createdAtEpochMillis)
                            }
                        )
                    }
                }
            )
            finObj.put(
                "savingsContributions",
                JSONArray().apply {
                    fin.savingsContributions.forEach { sc ->
                        put(
                            JSONObject().apply {
                                put("id", sc.id)
                                put("goalId", sc.goalId)
                                put("type", sc.type)
                                put("amountMinor", sc.amountMinor)
                                put("currencyCode", sc.currencyCode)
                                put("dateEpochDay", sc.dateEpochDay)
                                put("note", sc.note)
                                put("sourceHabitId", sc.sourceHabitId ?: JSONObject.NULL)
                                put("sourceRuleId", sc.sourceRuleId ?: JSONObject.NULL)
                                put("status", sc.status)
                                put("createdAtEpochMillis", sc.createdAtEpochMillis)
                            }
                        )
                    }
                }
            )
            finObj.put(
                "habitSavingsRules",
                JSONArray().apply {
                    fin.habitSavingsRules.forEach { hr ->
                        put(
                            JSONObject().apply {
                                put("id", hr.id)
                                put("habitId", hr.habitId)
                                put("goalId", hr.goalId)
                                put("triggerType", hr.triggerType)
                                put("amountMinor", hr.amountMinor)
                                put("currencyCode", hr.currencyCode)
                                put("requiresConfirmation", hr.requiresConfirmation)
                                put("isEnabled", hr.isEnabled)
                            }
                        )
                    }
                }
            )
            root.put("finance", finObj)
        }

        val prefsObj = JSONObject().apply {
            put("hasPromptedExactAlarm", payload.preferences.hasPromptedExactAlarm)
            if (payload.preferences.reminderDedupEpochDay != null) {
                put("reminderDedupEpochDay", payload.preferences.reminderDedupEpochDay)
            } else {
                put("reminderDedupEpochDay", JSONObject.NULL)
            }
            val sentIds = JSONArray()
            for (id in payload.preferences.reminderDedupHabitIds.sorted()) {
                sentIds.put(id)
            }
            put("reminderDedupHabitIds", sentIds)
        }
        root.put("preferences", prefsObj)

        return root.toString(2)
    }

    fun decodeAndValidate(rawJson: String): BackupParseResult {
        if (rawJson.isBlank()) {
            return BackupParseResult.Failure("Backup file is empty.")
        }

        return try {
            val root = JSONObject(rawJson)
            val format = root.optString("format", "")
            if (format != BackupPayload.FORMAT_ID) {
                return BackupParseResult.Failure(
                    "Invalid backup format. Expected '${BackupPayload.FORMAT_ID}'."
                )
            }

            if (!root.has("backupVersion") || root.isNull("backupVersion")) {
                return BackupParseResult.Failure("Backup file is missing backupVersion.")
            }
            val backupVersion = root.getInt("backupVersion")
            if (backupVersion != BackupPayload.CURRENT_BACKUP_VERSION) {
                return BackupParseResult.Failure(
                    "Unsupported backup version: $backupVersion."
                )
            }

            val dbSchemaVersion = root.optInt("dbSchemaVersion", BackupPayload.CURRENT_DB_SCHEMA_VERSION)
            if (dbSchemaVersion <= 0 || dbSchemaVersion > BackupPayload.CURRENT_DB_SCHEMA_VERSION) {
                return BackupParseResult.Failure("Unsupported dbSchemaVersion: $dbSchemaVersion.")
            }

            val exportedAt = root.optLong("exportedAtEpochMillis", 0L)
            val appVersionName = root.optString("appVersionName", "unknown")

            val categoriesJson = root.optJSONArray("categories")
                ?: return BackupParseResult.Failure("Backup file is missing categories.")
            if (categoriesJson.length() == 0) {
                return BackupParseResult.Failure("Backup must contain at least one category.")
            }

            val categories = mutableListOf<BackupCategory>()
            val categoryIds = mutableSetOf<Long>()
            val categoryNames = mutableSetOf<String>()
            for (i in 0 until categoriesJson.length()) {
                val obj = categoriesJson.getJSONObject(i)
                val id = obj.getLong("id")
                val name = obj.getString("name").trim()
                val iconKey = obj.optString("iconKey", "star")
                val colorKey = obj.optString("colorKey", "teal")
                val sortOrder = obj.getInt("sortOrder")

                if (id <= 0L) return BackupParseResult.Failure("Invalid category ID: $id.")
                if (name.isEmpty()) return BackupParseResult.Failure("Category name cannot be blank.")
                if (!categoryIds.add(id)) {
                    return BackupParseResult.Failure("Duplicate category ID in backup: $id.")
                }
                if (!categoryNames.add(name.lowercase())) {
                    return BackupParseResult.Failure("Duplicate category name in backup: '$name'.")
                }
                categories.add(
                    BackupCategory(
                        id = id,
                        name = name,
                        iconKey = iconKey,
                        colorKey = colorKey,
                        sortOrder = sortOrder
                    )
                )
            }

            val routines = mutableListOf<BackupRoutine>()
            val routineIds = mutableSetOf<Long>()
            val routineNames = mutableSetOf<String>()
            val routinesJson = root.optJSONArray("routines")
            if (routinesJson != null) {
                for (i in 0 until routinesJson.length()) {
                    val obj = routinesJson.getJSONObject(i)
                    val id = obj.getLong("id")
                    val name = obj.getString("name").trim()
                    val description = obj.optString("description", "")
                    val iconKey = obj.optString("iconKey", "star")
                    val colorKey = obj.optString("colorKey", "teal")
                    val sortOrder = obj.getInt("sortOrder")
                    val startTimeMinutes = obj.getInt("startTimeMinutes")
                    val endTimeMinutes = obj.getInt("endTimeMinutes")
                    val createdAt = obj.optLong("createdAtEpochMillis", 0L)

                    if (id <= 0L) return BackupParseResult.Failure("Invalid routine ID: $id.")
                    if (name.isEmpty()) return BackupParseResult.Failure("Routine name cannot be blank.")
                    if (!routineIds.add(id)) {
                        return BackupParseResult.Failure("Duplicate routine ID in backup: $id.")
                    }
                    if (!routineNames.add(name.lowercase())) {
                        return BackupParseResult.Failure("Duplicate routine name in backup: '$name'.")
                    }
                    if (startTimeMinutes !in 0..1439 || endTimeMinutes !in 0..1439) {
                        return BackupParseResult.Failure(
                            "Routine '$name' has invalid time range ($startTimeMinutes..$endTimeMinutes)."
                        )
                    }
                    if (startTimeMinutes == endTimeMinutes) {
                        return BackupParseResult.Failure(
                            "Routine '$name' start and end times cannot be identical."
                        )
                    }
                    routines.add(
                        BackupRoutine(
                            id = id,
                            name = name,
                            description = description,
                            iconKey = iconKey,
                            colorKey = colorKey,
                            sortOrder = sortOrder,
                            startTimeMinutes = startTimeMinutes,
                            endTimeMinutes = endTimeMinutes,
                            createdAtEpochMillis = createdAt
                        )
                    )
                }
            }

            val habitsJson = root.optJSONArray("habits")
                ?: return BackupParseResult.Failure("Backup file is missing habits.")
            val habits = mutableListOf<BackupHabit>()
            val habitIds = mutableSetOf<Long>()
            for (i in 0 until habitsJson.length()) {
                val obj = habitsJson.getJSONObject(i)
                val id = obj.getLong("id")
                val name = obj.getString("name").trim()
                val description = obj.optString("description", "")
                val isArchived = obj.optBoolean("isArchived", false)
                val createdAt = obj.getLong("createdAtEpochMillis")
                val categoryId = obj.getLong("categoryId")
                val iconKey = obj.optString("iconKey", "check")
                val colorKey = obj.optString("colorKey", "teal")
                val frequencyType = obj.getString("frequencyType")
                val weekdaysMask = obj.getInt("weekdaysMask")
                val weeklyTargetCount = obj.getInt("weeklyTargetCount")
                val reminderMinutes: Int? = if (obj.isNull("reminderMinutesOfDay") || !obj.has("reminderMinutesOfDay")) {
                    null
                } else {
                    obj.getInt("reminderMinutesOfDay")
                }
                val startDateEpochDay = obj.getLong("startDateEpochDay")
                val routineId: Long? = if (obj.isNull("routineId") || !obj.has("routineId")) {
                    null
                } else {
                    obj.getLong("routineId")
                }
                val routineSortOrder = obj.optInt("routineSortOrder", 0)
                val trackingType = obj.optString("trackingType", HabitTrackingType.STANDARD.key)
                val targetValueScaled: Long? =
                    if (obj.isNull("targetValueScaled") || !obj.has("targetValueScaled")) {
                        null
                    } else {
                        obj.getLong("targetValueScaled")
                    }
                val targetUnit = obj.optString("targetUnit", "")
                val targetDescription = obj.optString("targetDescription", "")

                if (trackingType !in VALID_TRACKING_TYPES) {
                    return BackupParseResult.Failure(
                        "Habit '$name' has invalid tracking type '$trackingType'."
                    )
                }
                if (trackingType != HabitTrackingType.STANDARD.key &&
                    (targetValueScaled == null || targetValueScaled <= 0L)
                ) {
                    return BackupParseResult.Failure(
                        "Measurable habit '$name' must have a positive target value."
                    )
                }

                if (id <= 0L) return BackupParseResult.Failure("Invalid habit ID: $id.")
                if (!habitIds.add(id)) {
                    return BackupParseResult.Failure("Duplicate habit ID in backup: $id.")
                }
                if (name.isEmpty()) return BackupParseResult.Failure("Habit name cannot be blank.")
                if (categoryId !in categoryIds) {
                    return BackupParseResult.Failure(
                        "Habit '$name' references missing category ID $categoryId."
                    )
                }
                if (routineId != null && routineId !in routineIds) {
                    return BackupParseResult.Failure(
                        "Habit '$name' references missing routine ID $routineId."
                    )
                }
                if (frequencyType !in VALID_FREQUENCY_TYPES) {
                    return BackupParseResult.Failure(
                        "Habit '$name' has invalid frequency type '$frequencyType'."
                    )
                }
                if (weekdaysMask !in 0..127 ||
                    (frequencyType == HabitFrequencyType.SELECTED_WEEKDAYS.key && weekdaysMask == 0)
                ) {
                    return BackupParseResult.Failure(
                        "Habit '$name' has invalid weekdays mask $weekdaysMask."
                    )
                }
                if (weeklyTargetCount !in 1..7) {
                    return BackupParseResult.Failure(
                        "Habit '$name' has invalid weekly target count $weeklyTargetCount."
                    )
                }
                if (reminderMinutes != null && reminderMinutes !in 0..1439) {
                    return BackupParseResult.Failure(
                        "Habit '$name' has invalid reminder time $reminderMinutes."
                    )
                }

                habits.add(
                    BackupHabit(
                        id = id,
                        name = name,
                        description = description,
                        isArchived = isArchived,
                        createdAtEpochMillis = createdAt,
                        categoryId = categoryId,
                        iconKey = iconKey,
                        colorKey = colorKey,
                        frequencyType = frequencyType,
                        weekdaysMask = weekdaysMask,
                        weeklyTargetCount = weeklyTargetCount,
                        reminderMinutesOfDay = reminderMinutes,
                        startDateEpochDay = startDateEpochDay,
                        routineId = routineId,
                        routineSortOrder = routineSortOrder,
                        trackingType = trackingType,
                        targetValueScaled = targetValueScaled,
                        targetUnit = targetUnit,
                        targetDescription = targetDescription
                    )
                )
            }

            val logsJson = root.optJSONArray("completionLogs")
                ?: return BackupParseResult.Failure("Backup file is missing completionLogs.")
            val logs = mutableListOf<BackupCompletionLog>()
            val logIds = mutableSetOf<Long>()
            val logPairs = mutableSetOf<Pair<Long, Long>>()
            for (i in 0 until logsJson.length()) {
                val obj = logsJson.getJSONObject(i)
                val id = obj.getLong("id")
                val habitId = obj.getLong("habitId")
                val dateEpochDay = obj.getLong("dateEpochDay")
                val completedAt = obj.getLong("completedAtEpochMillis")

                if (id <= 0L) return BackupParseResult.Failure("Invalid completion log ID: $id.")
                if (!logIds.add(id)) {
                    return BackupParseResult.Failure("Duplicate completion log ID in backup: $id.")
                }
                if (habitId !in habitIds) {
                    return BackupParseResult.Failure(
                        "Completion log $id references missing habit ID $habitId."
                    )
                }
                if (!logPairs.add(habitId to dateEpochDay)) {
                    return BackupParseResult.Failure(
                        "Duplicate completion log for habit ID $habitId on epoch day $dateEpochDay."
                    )
                }

                logs.add(
                    BackupCompletionLog(
                        id = id,
                        habitId = habitId,
                        dateEpochDay = dateEpochDay,
                        completedAtEpochMillis = completedAt
                    )
                )
            }

            val progressEntries = mutableListOf<BackupProgressEntry>()
            val entryIds = mutableSetOf<Long>()
            val entriesJson = root.optJSONArray("progressEntries")
            if (entriesJson != null) {
                for (i in 0 until entriesJson.length()) {
                    val obj = entriesJson.getJSONObject(i)
                    val id = obj.getLong("id")
                    val habitId = obj.getLong("habitId")
                    val dateEpochDay = obj.getLong("dateEpochDay")
                    val valueScaled = obj.getLong("valueScaled")
                    val note = obj.optString("note", "")
                    val createdAt = obj.optLong("createdAtEpochMillis", 0L)

                    if (id <= 0L) return BackupParseResult.Failure("Invalid progress entry ID: $id.")
                    if (!entryIds.add(id)) {
                        return BackupParseResult.Failure("Duplicate progress entry ID in backup: $id.")
                    }
                    if (habitId !in habitIds) {
                        return BackupParseResult.Failure(
                            "Progress entry $id references missing habit ID $habitId."
                        )
                    }
                    if (valueScaled <= 0L) {
                        return BackupParseResult.Failure(
                            "Progress entry $id must have a positive value."
                        )
                    }
                    progressEntries.add(
                        BackupProgressEntry(
                            id = id,
                            habitId = habitId,
                            dateEpochDay = dateEpochDay,
                            valueScaled = valueScaled,
                            note = note,
                            createdAtEpochMillis = createdAt
                        )
                    )
                }
            }

            val financeBundle: BackupFinanceBundle? = root.optJSONObject("finance")?.let { finObj ->
                val finCategories = mutableListOf<BackupFinanceCategory>()
                val finCatIds = mutableSetOf<Long>()
                finObj.optJSONArray("categories")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.getLong("id")
                        if (id <= 0L || !finCatIds.add(id)) {
                            return BackupParseResult.Failure("Invalid or duplicate finance category ID: $id.")
                        }
                        finCategories.add(
                            BackupFinanceCategory(
                                id = id,
                                name = o.getString("name").trim(),
                                type = o.getString("type"),
                                iconKey = o.optString("iconKey", "check"),
                                colorKey = o.optString("colorKey", "slate"),
                                sortOrder = o.optInt("sortOrder", i)
                            )
                        )
                    }
                }
                val recRules = mutableListOf<BackupRecurringRule>()
                val recIds = mutableSetOf<Long>()
                finObj.optJSONArray("recurringRules")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.getLong("id")
                        val catId = o.getLong("categoryId")
                        if (id <= 0L || !recIds.add(id)) {
                            return BackupParseResult.Failure("Invalid or duplicate recurring rule ID: $id.")
                        }
                        if (catId !in finCatIds) {
                            return BackupParseResult.Failure("Recurring rule $id references missing finance category $catId.")
                        }
                        recRules.add(
                            BackupRecurringRule(
                                id = id,
                                type = o.getString("type"),
                                title = o.getString("title").trim(),
                                amountMinor = o.getLong("amountMinor"),
                                currencyCode = o.optString("currencyCode", "INR"),
                                categoryId = catId,
                                paymentMethod = o.optString("paymentMethod", "UPI"),
                                frequency = o.getString("frequency"),
                                intervalCount = o.optInt("intervalCount", 1),
                                startDateEpochDay = o.getLong("startDateEpochDay"),
                                nextOccurrenceEpochDay = o.getLong("nextOccurrenceEpochDay"),
                                endDateEpochDay = if (o.isNull("endDateEpochDay") || !o.has("endDateEpochDay")) null else o.getLong("endDateEpochDay"),
                                status = o.optString("status", "ACTIVE"),
                                createdAtEpochMillis = o.optLong("createdAtEpochMillis", 0L)
                            )
                        )
                    }
                }
                val txList = mutableListOf<BackupTransaction>()
                val txIds = mutableSetOf<Long>()
                finObj.optJSONArray("transactions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.getLong("id")
                        val catId = if (o.isNull("categoryId") || !o.has("categoryId")) null else o.getLong("categoryId")
                        val recId = if (o.isNull("recurringRuleId") || !o.has("recurringRuleId")) null else o.getLong("recurringRuleId")
                        if (id <= 0L || !txIds.add(id)) {
                            return BackupParseResult.Failure("Invalid or duplicate transaction ID: $id.")
                        }
                        if (catId != null && catId !in finCatIds) {
                            return BackupParseResult.Failure("Transaction $id references missing finance category $catId.")
                        }
                        if (o.getLong("amountMinor") <= 0L) {
                            return BackupParseResult.Failure("Transaction $id amount must be positive.")
                        }
                        txList.add(
                            BackupTransaction(
                                id = id,
                                type = o.getString("type"),
                                amountMinor = o.getLong("amountMinor"),
                                currencyCode = o.optString("currencyCode", "INR"),
                                categoryId = catId,
                                merchant = o.optString("merchant", ""),
                                note = o.optString("note", ""),
                                paymentMethod = o.optString("paymentMethod", "UPI"),
                                accountLast4 = o.optString("accountLast4", ""),
                                occurredDateEpochDay = o.getLong("occurredDateEpochDay"),
                                occurredAtEpochMillis = o.optLong("occurredAtEpochMillis", 0L),
                                recurringRuleId = recId?.takeIf { it in recIds },
                                recurringOccurrenceDay = if (o.isNull("recurringOccurrenceDay") || !o.has("recurringOccurrenceDay")) null else o.getLong("recurringOccurrenceDay"),
                                createdAtEpochMillis = o.optLong("createdAtEpochMillis", 0L)
                            )
                        )
                    }
                }
                val budgetList = mutableListOf<BackupBudget>()
                val budgetIds = mutableSetOf<Long>()
                finObj.optJSONArray("budgets")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val bId = o.getLong("id")
                        if (bId <= 0L || !budgetIds.add(bId)) {
                            return BackupParseResult.Failure("Invalid or duplicate budget ID: $bId.")
                        }
                        val ymStr = o.getString("yearMonth")
                        if (runCatching { java.time.YearMonth.parse(ymStr) }.isFailure) {
                            return BackupParseResult.Failure("Invalid budget yearMonth: '$ymStr'.")
                        }
                        val limitMinor = o.getLong("limitMinor")
                        if (limitMinor <= 0L) {
                            return BackupParseResult.Failure("Budget $bId limit must be positive.")
                        }
                        val catId = if (o.isNull("categoryId") || !o.has("categoryId")) null else o.getLong("categoryId")
                        if (catId != null && catId !in finCatIds) {
                            return BackupParseResult.Failure("Budget references missing finance category $catId.")
                        }
                        budgetList.add(
                            BackupBudget(
                                id = bId,
                                yearMonth = ymStr,
                                categoryId = catId,
                                limitMinor = limitMinor,
                                currencyCode = o.optString("currencyCode", "INR"),
                                alertThresholdPercent = o.optInt("alertThresholdPercent", 80).coerceIn(10, 100),
                                rolloverEnabled = o.optBoolean("rolloverEnabled", false)
                            )
                        )
                    }
                }
                val goalList = mutableListOf<BackupSavingsGoal>()
                val goalIds = mutableSetOf<Long>()
                finObj.optJSONArray("savingsGoals")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.getLong("id")
                        val goalName = o.getString("name").trim()
                        val targetMinor = o.getLong("targetMinor")
                        if (id <= 0L || !goalIds.add(id)) {
                            return BackupParseResult.Failure("Invalid or duplicate savings goal ID: $id.")
                        }
                        if (goalName.isEmpty()) {
                            return BackupParseResult.Failure("Savings goal name cannot be blank.")
                        }
                        if (targetMinor <= 0L) {
                            return BackupParseResult.Failure("Savings goal '$goalName' target must be positive.")
                        }
                        goalList.add(
                            BackupSavingsGoal(
                                id = id,
                                name = goalName,
                                description = o.optString("description", ""),
                                targetMinor = targetMinor,
                                currencyCode = o.optString("currencyCode", "INR"),
                                targetDateEpochDay = if (o.isNull("targetDateEpochDay") || !o.has("targetDateEpochDay")) null else o.getLong("targetDateEpochDay"),
                                iconKey = o.optString("iconKey", "star"),
                                colorKey = o.optString("colorKey", "emerald"),
                                status = o.optString("status", if (o.optBoolean("isArchived", false)) "ARCHIVED" else "ACTIVE"),
                                isArchived = o.optBoolean("isArchived", false),
                                createdAtEpochMillis = o.optLong("createdAtEpochMillis", 0L)
                            )
                        )
                    }
                }
                val contribList = mutableListOf<BackupSavingsContribution>()
                val contribIds = mutableSetOf<Long>()
                finObj.optJSONArray("savingsContributions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val cId = o.getLong("id")
                        if (cId <= 0L || !contribIds.add(cId)) {
                            return BackupParseResult.Failure("Invalid or duplicate savings contribution ID: $cId.")
                        }
                        val amountMinor = o.getLong("amountMinor")
                        if (amountMinor <= 0L) {
                            return BackupParseResult.Failure("Savings contribution $cId amount must be positive.")
                        }
                        val goalId = o.getLong("goalId")
                        if (goalId !in goalIds) {
                            return BackupParseResult.Failure("Savings contribution references missing goal $goalId.")
                        }
                        val srcHabit = if (o.isNull("sourceHabitId") || !o.has("sourceHabitId")) null else o.getLong("sourceHabitId")
                        val srcRule = if (o.isNull("sourceRuleId") || !o.has("sourceRuleId")) null else o.getLong("sourceRuleId")
                        contribList.add(
                            BackupSavingsContribution(
                                id = cId,
                                goalId = goalId,
                                type = o.getString("type"),
                                amountMinor = amountMinor,
                                currencyCode = o.optString("currencyCode", "INR"),
                                dateEpochDay = o.getLong("dateEpochDay"),
                                note = o.optString("note", ""),
                                sourceHabitId = srcHabit?.takeIf { it in habitIds },
                                sourceRuleId = srcRule,
                                status = o.optString("status", "CONFIRMED"),
                                createdAtEpochMillis = o.optLong("createdAtEpochMillis", 0L)
                            )
                        )
                    }
                }
                val ruleList = mutableListOf<BackupHabitSavingsRule>()
                finObj.optJSONArray("habitSavingsRules")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val hId = o.getLong("habitId")
                        val gId = o.getLong("goalId")
                        val amountMinor = o.getLong("amountMinor")
                        if (hId !in habitIds || gId !in goalIds) continue
                        if (amountMinor <= 0L) {
                            return BackupParseResult.Failure("Habit savings rule amount must be positive.")
                        }
                        ruleList.add(
                            BackupHabitSavingsRule(
                                id = o.getLong("id"),
                                habitId = hId,
                                goalId = gId,
                                triggerType = o.optString("triggerType", "DAILY_COMPLETION"),
                                amountMinor = amountMinor,
                                currencyCode = o.optString("currencyCode", "INR"),
                                requiresConfirmation = o.optBoolean("requiresConfirmation", true),
                                isEnabled = o.optBoolean("isEnabled", true)
                            )
                        )
                    }
                }
                BackupFinanceBundle(
                    categories = finCategories,
                    recurringRules = recRules,
                    transactions = txList,
                    budgets = budgetList,
                    savingsGoals = goalList,
                    savingsContributions = contribList,
                    habitSavingsRules = ruleList
                )
            }

            val preferences = root.optJSONObject("preferences")?.let { prefsObj ->
                val hasPrompted = prefsObj.optBoolean("hasPromptedExactAlarm", false)
                val dedupDay = if (prefsObj.isNull("reminderDedupEpochDay") || !prefsObj.has("reminderDedupEpochDay")) {
                    null
                } else {
                    prefsObj.getLong("reminderDedupEpochDay")
                }
                val dedupIds = mutableSetOf<Long>()
                val idsArray = prefsObj.optJSONArray("reminderDedupHabitIds")
                if (idsArray != null) {
                    for (i in 0 until idsArray.length()) {
                        val habitId = idsArray.getLong(i)
                        if (habitId in habitIds) {
                            dedupIds.add(habitId)
                        }
                    }
                }
                BackupPreferences(
                    hasPromptedExactAlarm = hasPrompted,
                    reminderDedupEpochDay = dedupDay,
                    reminderDedupHabitIds = dedupIds
                )
            } ?: BackupPreferences()

            BackupParseResult.Success(
                BackupPayload(
                    format = format,
                    backupVersion = backupVersion,
                    dbSchemaVersion = dbSchemaVersion,
                    exportedAtEpochMillis = exportedAt,
                    appVersionName = appVersionName,
                    categories = categories,
                    routines = routines,
                    habits = habits,
                    completionLogs = logs,
                    progressEntries = progressEntries,
                    finance = financeBundle,
                    preferences = preferences
                )
            )
        } catch (e: JSONException) {
            BackupParseResult.Failure("Backup file is corrupted or unreadable: ${e.message}")
        } catch (e: IllegalArgumentException) {
            BackupParseResult.Failure("Backup validation failed: ${e.message}")
        }
    }
}
