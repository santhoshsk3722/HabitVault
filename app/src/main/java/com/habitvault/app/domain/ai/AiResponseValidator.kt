package com.habitvault.app.domain.ai

import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.domain.model.HabitTrackingType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.UUID

/**
 * Treats all cloud AI responses as untrusted input.
 * Validates JSON structure, allowed enum values, numeric bounds, time formats,
 * string lengths, and removes suspicious script/SQL injection fragments.
 */
object AiResponseValidator {

    private const val MAX_HABIT_SUGGESTIONS = 6
    private const val MAX_NAME_LENGTH = 60
    private const val MAX_DESCRIPTION_LENGTH = 160
    private const val MAX_EXPLANATION_LENGTH = 260
    private const val MAX_UNIT_LENGTH = 16
    private const val MAX_ACTIVITIES = 10
    private const val MAX_LIST_ITEMS = 6
    private const val MAX_TEXT_BLOCK_LENGTH = 1200

    private val UNSAFE_PATTERNS = listOf(
        Regex("(?i)<\\s*script[^>]*>.*?</\\s*script\\s*>"),
        Regex("(?i)\\b(drop\\s+table|delete\\s+from|insert\\s+into|alter\\s+table|exec\\s*\\()\\b"),
        Regex("(?i)javascript:")
    )

    fun extractJsonObject(raw: String): JSONObject? {
        val trimmed = raw.trim()
        val unwrapped = trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = unwrapped.indexOf('{')
        val end = unwrapped.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return try {
            JSONObject(unwrapped.substring(start, end + 1))
        } catch (_: JSONException) {
            null
        }
    }

    fun parseHabitSuggestions(raw: String): AiResult<List<AiHabitSuggestion>> {
        val root = extractJsonObject(raw)
            ?: return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Cloud AI did not return valid JSON."))
        val arr = root.optJSONArray("habits")
            ?: return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Missing 'habits' array in AI response."))

        val results = mutableListOf<AiHabitSuggestion>()
        val limit = arr.length().coerceAtMost(MAX_HABIT_SUGGESTIONS)
        for (i in 0 until limit) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = sanitizeText(obj.optString("name", ""), MAX_NAME_LENGTH)
            if (name.isBlank()) continue

            val description = sanitizeText(obj.optString("description", ""), MAX_DESCRIPTION_LENGTH)
            val trackingType = HabitTrackingType.fromKey(obj.optString("trackingType", "STANDARD"))
            val rawTarget = if (obj.has("target") && !obj.isNull("target")) obj.optDouble("target", Double.NaN) else Double.NaN
            val unit = sanitizeText(obj.optString("unit", ""), MAX_UNIT_LENGTH)

            val (safeTrackingType, scaledTarget, safeUnit) = when (trackingType) {
                HabitTrackingType.STANDARD -> Triple(HabitTrackingType.STANDARD, null, "")
                HabitTrackingType.NUMERIC -> {
                    val parsed = if (rawTarget.isFinite() && rawTarget > 0.0 && rawTarget <= 1_000_000.0) {
                        HabitProgressFormat.parseNumericToScaled(rawTarget.toString())
                    } else null
                    if (parsed == null || unit.isBlank()) {
                        Triple(HabitTrackingType.STANDARD, null, "")
                    } else {
                        Triple(HabitTrackingType.NUMERIC, parsed, unit)
                    }
                }
                HabitTrackingType.DURATION -> {
                    val secs = if (rawTarget.isFinite() && rawTarget > 0.0 && rawTarget <= 720.0) {
                        HabitProgressFormat.parseDurationMinutesToSeconds(rawTarget.toString())
                    } else null
                    if (secs == null) {
                        Triple(HabitTrackingType.STANDARD, null, "")
                    } else {
                        Triple(HabitTrackingType.DURATION, secs, "min")
                    }
                }
            }

            val freqType = HabitFrequencyType.fromKey(obj.optString("frequency", "DAILY"))
            val weekdays = parseWeekdays(obj.optJSONArray("weekdays"))
            val finalFreq = if (freqType == HabitFrequencyType.SELECTED_WEEKDAYS && weekdays.isEmpty()) {
                HabitFrequencyType.DAILY
            } else {
                freqType
            }
            val weeklyTarget = obj.optInt("weeklyTarget", 3).coerceIn(1, 7)
            val routineName = obj.optString("routine", "").let { sanitizeText(it, MAX_NAME_LENGTH) }.ifBlank { null }
            val reminderTime = parseLocalTime(obj.optString("reminderTime", ""))
            val explanation = sanitizeText(obj.optString("explanation", ""), MAX_EXPLANATION_LENGTH)

            results.add(
                AiHabitSuggestion(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    description = description,
                    trackingType = safeTrackingType,
                    targetValueScaled = scaledTarget,
                    targetUnit = safeUnit,
                    frequencyType = finalFreq,
                    selectedWeekdays = weekdays,
                    weeklyTargetCount = weeklyTarget,
                    suggestedRoutineName = routineName,
                    suggestedReminderTime = reminderTime,
                    explanation = explanation
                )
            )
        }

        if (results.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "AI response contained no valid habit suggestions."))
        }
        return AiResult.Success(results)
    }

    fun parseRoutineSuggestion(raw: String): AiResult<AiRoutineSuggestion> {
        val root = extractJsonObject(raw)
            ?: return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Cloud AI did not return valid JSON."))
        val name = sanitizeText(root.optString("name", ""), MAX_NAME_LENGTH)
        if (name.isBlank()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "AI routine suggestion is missing a valid name."))
        }
        val description = sanitizeText(root.optString("description", ""), MAX_DESCRIPTION_LENGTH)
        val startTime = parseLocalTime(root.optString("startTime", "")) ?: LocalTime.of(7, 0)
        val endTime = parseLocalTime(root.optString("endTime", "")) ?: startTime.plusMinutes(45)
        if (startTime == endTime) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Routine start and end times must differ."))
        }

        val activities = mutableListOf<AiRoutineActivity>()
        val activitiesArr = root.optJSONArray("activities")
        if (activitiesArr != null) {
            for (i in 0 until activitiesArr.length().coerceAtMost(MAX_ACTIVITIES)) {
                val act = activitiesArr.optJSONObject(i) ?: continue
                val title = sanitizeText(act.optString("title", ""), MAX_NAME_LENGTH)
                val mins = act.optInt("estimatedMinutes", 10).coerceIn(1, 360)
                if (title.isNotBlank()) activities.add(AiRoutineActivity(title, mins))
            }
        }

        val habitNames = parseStringList(root.optJSONArray("suggestedHabits"), MAX_NAME_LENGTH)
        val explanation = sanitizeText(root.optString("explanation", ""), MAX_EXPLANATION_LENGTH)

        return AiResult.Success(
            AiRoutineSuggestion(
                name = name,
                description = description,
                startTime = startTime,
                endTime = endTime,
                activities = activities,
                suggestedHabitNames = habitNames,
                explanation = explanation
            )
        )
    }

    fun parseCoachAnswer(
        raw: String,
        verifiedStatsSummary: String,
        modelUsed: String,
        providerHost: String,
        sharedDetailedData: Boolean
    ): AiResult<AiCoachAnswer> {
        val root = extractJsonObject(raw)
        if (root != null) {
            val interpretation = sanitizeText(root.optString("interpretation", ""), MAX_TEXT_BLOCK_LENGTH)
            val recs = parseStringList(root.optJSONArray("recommendations"), MAX_EXPLANATION_LENGTH)
            if (interpretation.isNotBlank() || recs.isNotEmpty()) {
                return AiResult.Success(
                    AiCoachAnswer(
                        verifiedStatsSummary = verifiedStatsSummary,
                        interpretation = interpretation.ifBlank { "No additional interpretation returned." },
                        recommendations = recs,
                        modelUsed = modelUsed,
                        providerHost = providerHost,
                        sharedDetailedData = sharedDetailedData
                    )
                )
            }
        }
        return AiResult.Failure(
            AiError(AiErrorKind.MALFORMED_RESPONSE, "AI coach response did not match the expected JSON format.")
        )
    }

    fun parseWeeklySummary(
        raw: String,
        verifiedStatsSummary: String,
        modelUsed: String,
        providerHost: String
    ): AiResult<AiWeeklySummary> {
        val root = extractJsonObject(raw)
            ?: return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Cloud AI did not return valid summary JSON."))
        val highlight = sanitizeText(root.optString("highlight", ""), MAX_TEXT_BLOCK_LENGTH)
        val improvements = parseStringList(root.optJSONArray("improvements"), MAX_EXPLANATION_LENGTH)
        if (highlight.isBlank() && improvements.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Summary response was empty."))
        }
        return AiResult.Success(
            AiWeeklySummary(
                verifiedStatsSummary = verifiedStatsSummary,
                highlight = highlight,
                improvements = improvements,
                modelUsed = modelUsed,
                providerHost = providerHost
            )
        )
    }

    fun parseWeeklyReviewExplanation(
        raw: String,
        verifiedStatsSummary: String,
        modelUsed: String,
        providerHost: String,
        sharedDetailedData: Boolean
    ): AiResult<AiWeeklyReviewExplanation> {
        val root = extractJsonObject(raw)
            ?: return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Cloud AI did not return valid review explanation JSON."))
        val trend = sanitizeText(root.optString("trendExplanation", ""), MAX_TEXT_BLOCK_LENGTH)
        val patterns = parseStringList(root.optJSONArray("patterns"), MAX_EXPLANATION_LENGTH)
        val priorities = parseStringList(root.optJSONArray("priorities"), MAX_EXPLANATION_LENGTH)
        if (trend.isBlank() && patterns.isEmpty() && priorities.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "AI weekly review explanation was empty."))
        }
        return AiResult.Success(
            AiWeeklyReviewExplanation(
                verifiedStatsSummary = verifiedStatsSummary,
                trendExplanation = trend.ifBlank { "No additional trend notes returned." },
                patterns = patterns,
                priorities = priorities,
                modelUsed = modelUsed,
                providerHost = providerHost,
                sharedDetailedData = sharedDetailedData
            )
        )
    }

    fun parseImprovementPlan(
        raw: String,
        verifiedStatsSummary: String,
        modelUsed: String,
        providerHost: String,
        sharedDetailedData: Boolean
    ): AiResult<AiImprovementPlan> {
        val root = extractJsonObject(raw)
            ?: return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Cloud AI did not return valid improvement plan JSON."))
        val overview = sanitizeText(root.optString("overview", ""), MAX_TEXT_BLOCK_LENGTH)
        val workloadNote = sanitizeText(root.optString("workloadNote", ""), MAX_EXPLANATION_LENGTH)
        val itemsArr = root.optJSONArray("priorities")
        val items = mutableListOf<AiImprovementPlanItem>()
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length().coerceAtMost(4)) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                val title = sanitizeText(obj.optString("title", ""), MAX_NAME_LENGTH)
                val dailyAction = sanitizeText(obj.optString("dailyAction", ""), MAX_DESCRIPTION_LENGTH)
                val adjustment = sanitizeText(obj.optString("suggestedAdjustment", ""), MAX_DESCRIPTION_LENGTH)
                val explanation = sanitizeText(obj.optString("explanation", ""), MAX_EXPLANATION_LENGTH)
                if (title.isNotBlank() && (dailyAction.isNotBlank() || adjustment.isNotBlank())) {
                    items.add(AiImprovementPlanItem(title, dailyAction, adjustment, explanation))
                }
            }
        }
        if (items.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "AI improvement plan contained no valid priorities."))
        }
        return AiResult.Success(
            AiImprovementPlan(
                verifiedStatsSummary = verifiedStatsSummary,
                overview = overview,
                items = items,
                workloadNote = workloadNote,
                modelUsed = modelUsed,
                providerHost = providerHost,
                sharedDetailedData = sharedDetailedData
            )
        )
    }

    fun sanitizeText(input: String, maxLength: Int): String {
        var cleaned = input.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), " ")
        for (pattern in UNSAFE_PATTERNS) {
            cleaned = cleaned.replace(pattern, "")
        }
        return cleaned.trim().replace(Regex("\\s+"), " ").take(maxLength)
    }

    private fun parseWeekdays(arr: JSONArray?): Set<DayOfWeek> {
        if (arr == null) return emptySet()
        val result = mutableSetOf<DayOfWeek>()
        for (i in 0 until arr.length().coerceAtMost(7)) {
            val token = arr.optString(i, "").trim().uppercase()
            val mapped = when (token) {
                "MON", "MONDAY" -> DayOfWeek.MONDAY
                "TUE", "TUESDAY" -> DayOfWeek.TUESDAY
                "WED", "WEDNESDAY" -> DayOfWeek.WEDNESDAY
                "THU", "THURSDAY" -> DayOfWeek.THURSDAY
                "FRI", "FRIDAY" -> DayOfWeek.FRIDAY
                "SAT", "SATURDAY" -> DayOfWeek.SATURDAY
                "SUN", "SUNDAY" -> DayOfWeek.SUNDAY
                else -> null
            }
            if (mapped != null) result.add(mapped)
        }
        return result
    }

    private fun parseLocalTime(raw: String): LocalTime? {
        val cleaned = raw.trim()
        val match = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$").matchEntire(cleaned) ?: return null
        return LocalTime.of(match.groupValues[1].toInt(), match.groupValues[2].toInt())
    }

    private fun parseStringList(arr: JSONArray?, maxItemLength: Int): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length().coerceAtMost(MAX_LIST_ITEMS)) {
            val item = sanitizeText(arr.optString(i, ""), maxItemLength)
            if (item.isNotBlank()) list.add(item)
        }
        return list
    }
}
