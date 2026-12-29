package com.habitvault.app.domain.model

import java.time.LocalDate

data class HabitCompletionLog(
    val id: Long,
    val habitId: Long,
    val date: LocalDate,
    val completedAtEpochMillis: Long
)
