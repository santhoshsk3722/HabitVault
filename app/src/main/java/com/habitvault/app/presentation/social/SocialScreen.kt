package com.habitvault.app.presentation.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.presentation.common.BentoCard
import com.habitvault.app.presentation.common.ModernEmptyState
import com.habitvault.app.presentation.common.OfflineBanner
import com.habitvault.app.presentation.theme.HvModuleColors
import com.habitvault.app.presentation.theme.HvRadius
import com.habitvault.app.presentation.theme.HvSpacing
import com.habitvault.app.presentation.theme.HvTeal

enum class SocialTab(val label: String) {
    OVERVIEW("Overview"),
    FRIENDS("Friends"),
    CHAT("Chat"),
    ACCOUNTABILITY("Accountability")
}

data class SocialPrivacySettings(
    val shareHabitMilestones: Boolean = false,
    val allowAccountabilityNudges: Boolean = false,
    val shareFinancialData: Boolean = false // Locked off by default for privacy
)

/**
 * Optional, self-contained Social & Accountability module.
 * Offline-first: never fabricates friends or simulates message delivery without a live backend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    modifier: Modifier = Modifier,
    backendAvailable: Boolean = false,
    onOpenProfilePrivacy: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableStateOf(SocialTab.OVERVIEW) }
    var privacy by rememberSaveable { mutableStateOf(false to false) }
    var draftMessage by rememberSaveable { mutableStateOf("") }
    var composeError by rememberSaveable { mutableStateOf<String?>(null) }

    val privacySettings = SocialPrivacySettings(
        shareHabitMilestones = privacy.first,
        allowAccountabilityNudges = privacy.second,
        shareFinancialData = false
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text("Social", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Optional accountability • Privacy-first",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = HvSpacing.ScreenHorizontal,
                end = HvSpacing.ScreenHorizontal,
                top = HvSpacing.Sm,
                bottom = HvSpacing.Xl
            ),
            verticalArrangement = Arrangement.spacedBy(HvSpacing.Md)
        ) {
            item(key = "social_hero") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(HvRadius.Hero),
                    color = HvModuleColors.Social
                ) {
                    Column(
                        modifier = Modifier.padding(HvSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SOCIAL & ACCOUNTABILITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = if (backendAvailable) "Connected" else "Offline-First Mode",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = "Social features are completely optional. Habits, Money, and Analytics continue working 100% locally without an account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
            }

            if (!backendAvailable) {
                item(key = "social_offline_notice") {
                    OfflineBanner(
                        title = "Online social sync unavailable",
                        message = "No cloud friend/chat backend is configured in this offline-first build. Invitations and real-time messaging cannot be sent."
                    )
                }
            }

            item(key = "social_tabs") {
                ScrollableTabRow(
                    selectedTabIndex = SocialTab.entries.indexOf(selectedTab),
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    SocialTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            text = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }
            }

            when (selectedTab) {
                SocialTab.OVERVIEW -> {
                    item(key = "overview_summary") {
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Overview", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                SocialMetric("Friends", "0")
                                SocialMetric("Invitations", "0")
                                SocialMetric("Conversations", "0")
                            }
                        }
                    }
                    item(key = "overview_privacy") {
                        PrivacyDefaultsCard(
                            settings = privacySettings,
                            onToggleMilestones = { privacy = it to privacy.second },
                            onToggleNudges = { privacy = privacy.first to it },
                            onOpenProfilePrivacy = onOpenProfilePrivacy
                        )
                    }
                }

                SocialTab.FRIENDS -> {
                    item(key = "friends_empty") {
                        ModernEmptyState(
                            iconRes = R.drawable.ic_nav_social,
                            title = "No friends connected",
                            body = "When an online social server is enabled, friend requests and accountability partners will appear here."
                        )
                    }
                    item(key = "invitations_empty") {
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Invitations", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "0 pending invitations. Offline builds do not generate simulated friend requests.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                SocialTab.CHAT -> {
                    item(key = "chat_empty") {
                        ModernEmptyState(
                            iconRes = R.drawable.ic_nav_social,
                            title = "No conversations",
                            body = "Online messaging requires a connected backend. Messages are never simulated locally."
                        )
                    }
                    item(key = "chat_composer") {
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Message Composer", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = draftMessage,
                                onValueChange = {
                                    draftMessage = it
                                    composeError = null
                                },
                                label = { Text("Write encouragement") },
                                enabled = backendAvailable,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            composeError?.let { err ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    composeError = if (!backendAvailable) {
                                        "Cannot send: online chat service is unavailable in offline mode."
                                    } else null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Message")
                            }
                        }
                    }
                }

                SocialTab.ACCOUNTABILITY -> {
                    item(key = "accountability_empty") {
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Shared Habit Milestones", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (privacySettings.shareHabitMilestones) {
                                    "Opted in locally (no online recipients connected)."
                                } else {
                                    "Paused by default. Enable sharing below only if you want to share milestones."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item(key = "accountability_privacy") {
                        PrivacyDefaultsCard(
                            settings = privacySettings,
                            onToggleMilestones = { privacy = it to privacy.second },
                            onToggleNudges = { privacy = privacy.first to it },
                            onOpenProfilePrivacy = onOpenProfilePrivacy
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialMetric(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = HvTeal
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrivacyDefaultsCard(
    settings: SocialPrivacySettings,
    onToggleMilestones: (Boolean) -> Unit,
    onToggleNudges: (Boolean) -> Unit,
    onOpenProfilePrivacy: () -> Unit
) {
    BentoCard(modifier = Modifier.fillMaxWidth()) {
        Text("Privacy & Sharing Controls", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Financial data is never shared. Habit sharing is off by default and revocable anytime.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Share habit milestones", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Off by default",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = settings.shareHabitMilestones, onCheckedChange = onToggleMilestones)
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Allow encouragement nudges", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Off by default",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = settings.allowAccountabilityNudges, onCheckedChange = onToggleNudges)
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Share financial data", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Locked off • Money Vault stays 100% private",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = false, onCheckedChange = {}, enabled = false)
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenProfilePrivacy, modifier = Modifier.fillMaxWidth()) {
            Text("Manage in Profile & Privacy")
        }
    }
}
