package com.habitvault.app.domain.time

import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

interface CurrentDateProvider {
    val currentDate: StateFlow<LocalDate>
    fun refreshNow()
}
