package com.habitvault.app.data.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

class AndroidCurrentDateProvider(
    private val context: Context? = null,
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : CurrentDateProvider {

    private val _currentDate = MutableStateFlow(nowProvider().toLocalDate())
    override val currentDate: StateFlow<LocalDate> = _currentDate.asStateFlow()

    private var midnightJob: Job? = null
    private var receiverRegistered = false

    private val dateChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            refreshNow()
        }
    }

    fun start() {
        registerReceiverIfPossible()
        refreshNow()
    }

    override fun refreshNow() {
        val now = nowProvider()
        val today = now.toLocalDate()
        if (_currentDate.value != today) {
            _currentDate.value = today
        }
        scheduleNextMidnightTick(now)
    }

    private fun scheduleNextMidnightTick(now: ZonedDateTime) {
        midnightJob?.cancel()
        val nextMidnight = now.toLocalDate()
            .plusDays(1)
            .atStartOfDay(now.zone)
        val delayMillis = Duration.between(now, nextMidnight)
            .toMillis()
            .coerceAtLeast(1_000L) + 250L

        midnightJob = scope.launch {
            delay(delayMillis)
            refreshNow()
        }
    }

    private fun registerReceiverIfPossible() {
        val appContext = context?.applicationContext ?: return
        if (receiverRegistered) return

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            dateChangeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }
}
