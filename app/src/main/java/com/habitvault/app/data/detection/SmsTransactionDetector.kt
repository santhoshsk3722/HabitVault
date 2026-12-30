package com.habitvault.app.data.detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.habitvault.app.HabitVaultApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Listens for newly delivered SMS broadcasts ONLY when the user explicitly opts in and grants
 * `RECEIVE_SMS`. Never reads historical SMS inbox threads and never logs message contents.
 */
class SmsTransactionDetector : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!DetectionPermissionsHelper.hasSmsPermission(context)) return

        val app = context.applicationContext as? HabitVaultApplication ?: return
        val prefs = app.container.detectionPreferencesStore.read()
        if (!prefs.isSmsActive) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return

        val grouped = messages.groupBy { it.displayOriginatingAddress ?: "Bank" }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for ((sender, parts) in grouped) {
                    val combinedBody = parts.joinToString(separator = "") { it.displayMessageBody.orEmpty() }
                    val timestamp = parts.maxOfOrNull { it.timestampMillis } ?: System.currentTimeMillis()
                    app.container.pendingTransactionManager.processIncomingSms(
                        sender = sender,
                        body = combinedBody,
                        timestampMillis = timestamp,
                        isRealAndroidEvent = true
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
