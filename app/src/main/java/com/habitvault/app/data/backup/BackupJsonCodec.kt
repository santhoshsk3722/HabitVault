package com.habitvault.app.data.backup

import com.habitvault.app.domain.backup.BackupCategory
import com.habitvault.app.domain.backup.BackupCompletionLog
import com.habitvault.app.domain.backup.BackupHabit
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.backup.BackupPreferences
import com.habitvault.app.domain.model.HabitFrequencyType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object BackupJsonCodec {

    private val VALID_FREQUENCY_TYPES = HabitFrequencyType.entries.map { it.key }.toSet()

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
            if (dbSchemaVersion <= 0) {
                return BackupParseResult.Failure("Invalid dbSchemaVersion: $dbSchemaVersion.")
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
                        startDateEpochDay = startDateEpochDay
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
                    habits = habits,
                    completionLogs = logs,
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
