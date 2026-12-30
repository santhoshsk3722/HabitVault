package com.habitvault.app.presentation.money

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.detection.DetectionConfidence
import com.habitvault.app.domain.detection.PendingConfirmationDraft
import com.habitvault.app.domain.detection.PendingTransaction
import com.habitvault.app.domain.finance.BudgetStatus
import com.habitvault.app.domain.finance.CombinedInsight
import com.habitvault.app.domain.finance.DEFAULT_PAYMENT_METHODS
import com.habitvault.app.domain.finance.FinanceCategory
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceTransaction
import com.habitvault.app.domain.finance.HabitSavingsRule
import com.habitvault.app.domain.finance.HabitSavingsTriggerType
import com.habitvault.app.domain.finance.InsightTone
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringOverviewSummary
import com.habitvault.app.domain.finance.RecurringRule
import com.habitvault.app.domain.finance.RecurringStatus
import com.habitvault.app.domain.finance.SavingsContribution
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoal
import com.habitvault.app.domain.finance.SavingsGoalProgress
import com.habitvault.app.domain.finance.SavingsGoalStatus
import com.habitvault.app.domain.finance.SpendingIntelligenceReport
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.presentation.common.BentoCard
import com.habitvault.app.presentation.common.GradientHeroCard
import com.habitvault.app.presentation.theme.HvAmber
import com.habitvault.app.presentation.theme.HvCoral
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvIndigo
import com.habitvault.app.presentation.theme.HvPurple
import com.habitvault.app.presentation.theme.HvTeal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val TxDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyVaultScreen(
    uiState: MoneyVaultUiState,
    initialQuickAddType: TransactionType? = null,
    onQuickAddHandled: () -> Unit = {},
    initialOpenPending: Boolean = false,
    onOpenPendingHandled: () -> Unit = {},
    onSelectTab: (MoneyVaultTab) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectTypeFilter: (TransactionType?) -> Unit,
    onSaveTransaction: (Long?, TransactionType, Long, Long?, String, String, String, LocalDate) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onSaveBudget: (Long?, Long, Int, Boolean) -> Unit,
    onCopyBudgetsFromPreviousMonth: () -> Unit = {},
    onDeleteBudget: (Long) -> Unit,
    onCreateRecurring: (FinanceCategoryType, String, Long, Long, String, RecurringFrequency, LocalDate) -> Unit,
    onUpdateRecurring: (Long, FinanceCategoryType, String, Long, Long, String, RecurringFrequency) -> Unit = { _, _, _, _, _, _, _ -> },
    onSetRecurringStatus: (Long, RecurringStatus) -> Unit,
    onDeleteRecurring: (Long) -> Unit,
    onCreateGoal: (String, String, Long, LocalDate?) -> Unit,
    onUpdateGoal: (Long, String, String, Long, LocalDate?) -> Unit = { _, _, _, _, _ -> },
    onSetGoalStatus: (Long, SavingsGoalStatus) -> Unit = { _, _ -> },
    onReverseContribution: (Long) -> Unit = {},
    onAddContribution: (Long, SavingsContributionType, Long, String) -> Unit,
    onDeleteGoal: (Long) -> Unit,
    onConfirmReward: (Long) -> Unit,
    onDismissReward: (Long) -> Unit,
    onCreateHabitRule: (Long, Long, HabitSavingsTriggerType, Long, Boolean) -> Unit,
    onToggleHabitRule: (Long, Boolean) -> Unit,
    onDeleteHabitRule: (Long) -> Unit,
    onConfirmPending: (Long, PendingConfirmationDraft) -> Unit = { _, _ -> },
    onIgnorePending: (Long) -> Unit = {},
    onMarkPendingAlreadyRecorded: (Long) -> Unit = {},
    onFeedbackShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var editingTx by remember { mutableStateOf<FinanceTransaction?>(null) }
    var showTxDialog by remember { mutableStateOf(false) }
    var defaultTxType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<BudgetStatus?>(null) }
    var showRecurringDialog by remember { mutableStateOf(false) }
    var editingRecurring by remember { mutableStateOf<RecurringRule?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var contribGoal by remember { mutableStateOf<Pair<SavingsGoal, SavingsContributionType>?>(null) }
    var showHabitRuleDialog by remember { mutableStateOf(false) }
    var pendingToConfirm by remember { mutableStateOf<PendingTransaction?>(null) }
    var showQuickExpenseSheet by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val csvContent = com.habitvault.app.domain.finance.FinanceCsvExporter.exportTransactionsCsv(
                transactions = uiState.transactions,
                categoriesById = uiState.categories.associateBy { it.id }
            )
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(csvContent.toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    if (ok) "Exported transactions CSV." else "Failed to export CSV."
                )
            }
        }
    }

    LaunchedEffect(initialQuickAddType) {
        if (initialQuickAddType != null) {
            if (initialQuickAddType == TransactionType.EXPENSE) {
                showQuickExpenseSheet = true
            } else {
                defaultTxType = initialQuickAddType
                editingTx = null
                showTxDialog = true
            }
            onQuickAddHandled()
        }
    }

    LaunchedEffect(initialOpenPending) {
        if (initialOpenPending) {
            onSelectTab(MoneyVaultTab.PENDING)
            onOpenPendingHandled()
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onFeedbackShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (uiState.selectedTab != MoneyVaultTab.PENDING && uiState.selectedTab != MoneyVaultTab.INSIGHTS) {
                val fabLabel = when (uiState.selectedTab) {
                    MoneyVaultTab.OVERVIEW -> "Quick Expense"
                    MoneyVaultTab.TRANSACTIONS -> "Add Entry"
                    MoneyVaultTab.PENDING -> "Review"
                    MoneyVaultTab.INSIGHTS -> "Insights"
                    MoneyVaultTab.BUDGETS -> "Set Budget"
                    MoneyVaultTab.RECURRING -> "New Rule"
                    MoneyVaultTab.SAVINGS -> "New Goal"
                    MoneyVaultTab.HABIT_RULES -> "Link Habit"
                }
                ExtendedFloatingActionButton(
                    onClick = {
                        when (uiState.selectedTab) {
                            MoneyVaultTab.OVERVIEW -> showQuickExpenseSheet = true
                            MoneyVaultTab.TRANSACTIONS -> {
                                editingTx = null
                                defaultTxType = TransactionType.EXPENSE
                                showTxDialog = true
                            }
                            MoneyVaultTab.PENDING, MoneyVaultTab.INSIGHTS -> Unit
                            MoneyVaultTab.BUDGETS -> {
                                editingBudget = null
                                showBudgetDialog = true
                            }
                            MoneyVaultTab.RECURRING -> {
                                editingRecurring = null
                                showRecurringDialog = true
                            }
                            MoneyVaultTab.SAVINGS -> {
                                editingGoal = null
                                showGoalDialog = true
                            }
                            MoneyVaultTab.HABIT_RULES -> showHabitRuleDialog = true
                        }
                    },
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(fabLabel) },
                    containerColor = HvIndigo,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp)
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Money Vault",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Offline INR cashflow, budgets & goals",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPreviousMonth) {
                            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "Previous month")
                        }
                        Text(
                            text = uiState.selectedMonth.format(MonthFormatter),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = onNextMonth) {
                            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "Next month")
                        }
                    }
                }
            }

            if (uiState.isLoading) {
                item(key = "loading") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Text("Loading Money Vault…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            uiState.overview?.let { overview ->
                item(key = "hero") {
                    val m = overview.monthSummary
                    GradientHeroCard(
                        colors = listOf(Color(0xFF0F766E), HvTeal),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "NET CASHFLOW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = MoneyFormatter.format(m.netCashflowMinor),
                                    style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                                    color = Color.White
                                )
                                m.savingsRatePercent?.let { rate ->
                                    Text(
                                        text = "$rate% savings rate",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text("SAVED", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        text = MoneyFormatter.formatCompact(overview.totalConfirmedSavingsMinor),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HeroMiniStat("Income", MoneyFormatter.formatCompact(m.incomeMinor), HvEmerald, Modifier.weight(1f))
                            HeroMiniStat("Expenses", MoneyFormatter.formatCompact(m.netExpenseMinor), HvCoral, Modifier.weight(1f))
                            HeroMiniStat("Transfers", MoneyFormatter.formatCompact(m.transferMinor), Color.White, Modifier.weight(1f))
                        }
                    }
                }
            }

            if (uiState.pendingTransactions.isNotEmpty() && uiState.selectedTab != MoneyVaultTab.PENDING) {
                item(key = "pending_detected_banner") {
                    GradientHeroCard(
                        colors = listOf(HvIndigo, HvPurple),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectTab(MoneyVaultTab.PENDING) },
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${uiState.pendingTransactions.size} detected transaction(s) to review",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = "Nothing is saved automatically. Tap to confirm or ignore.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            Text(
                                text = "Review",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (uiState.pendingRewards.isNotEmpty()) {
                item(key = "pending_rewards") {
                    PendingRewardsBanner(
                        rewards = uiState.pendingRewards,
                        onConfirm = onConfirmReward,
                        onDismiss = onDismissReward
                    )
                }
            }

            item(key = "subtabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MoneyVaultTab.entries.forEach { tab ->
                        val chipLabel = if (tab == MoneyVaultTab.PENDING && uiState.pendingTransactions.isNotEmpty()) {
                            "Pending (${uiState.pendingTransactions.size})"
                        } else {
                            tab.label
                        }
                        FilterChip(
                            selected = uiState.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            label = { Text(chipLabel, maxLines = 1) }
                        )
                    }
                }
            }

            when (uiState.selectedTab) {
                MoneyVaultTab.OVERVIEW -> {
                    val m = uiState.overview?.monthSummary
                    item(key = "overview_summary_card") {
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Monthly Overview", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Income", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(MoneyFormatter.format(m?.incomeMinor ?: 0L), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = HvEmerald)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Expenses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(MoneyFormatter.format(m?.netExpenseMinor ?: 0L), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = HvCoral)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Net Balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(MoneyFormatter.format(m?.netCashflowMinor ?: 0L), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
                            }
                            m?.overallBudgetStatus?.let { bs ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Budget Remaining", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(MoneyFormatter.format(bs.remainingMinor), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { showQuickExpenseSheet = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Quick Expense Entry")
                            }
                        }
                    }
                    val topCats = m?.spendByCategory.orEmpty().take(3)
                    if (topCats.isNotEmpty()) {
                        item(key = "overview_top_cats") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Top Categories", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(6.dp))
                                topCats.forEach { cat ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(cat.categoryName, style = MaterialTheme.typography.bodySmall)
                                        Text(MoneyFormatter.format(cat.netSpendMinor), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
                                    }
                                }
                            }
                        }
                    }
                }

                MoneyVaultTab.TRANSACTIONS -> {
                    item(key = "tx_filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = { Text("Search merchant, category, note…") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = uiState.selectedTypeFilter == null,
                                    onClick = { onSelectTypeFilter(null) },
                                    label = { Text("All") }
                                )
                                TransactionType.entries.forEach { type ->
                                    FilterChip(
                                        selected = uiState.selectedTypeFilter == type,
                                        onClick = { onSelectTypeFilter(type) },
                                        label = { Text(type.label) }
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        csvExportLauncher.launch("HabitVault-transactions-${uiState.selectedMonth}.csv")
                                    }
                                ) {
                                    Text("Export CSV")
                                }
                            }
                        }
                    }
                    if (uiState.filteredTransactions.isEmpty()) {
                        item(key = "tx_empty") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("No transactions in this view", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Tap Add Entry to record income, expenses, refunds, or transfers. Transfers are excluded from spending and budgets.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val catMap = uiState.categories.associateBy { it.id }
                        items(uiState.filteredTransactions, key = { "tx_${it.id}" }) { tx ->
                            TransactionRowCard(
                                tx = tx,
                                category = tx.categoryId?.let { catMap[it] },
                                onEdit = {
                                    editingTx = tx
                                    defaultTxType = tx.type
                                    showTxDialog = true
                                },
                                onDelete = { onDeleteTransaction(tx.id) }
                            )
                        }
                    }
                }

                MoneyVaultTab.PENDING -> {
                    if (uiState.pendingTransactions.isEmpty()) {
                        item(key = "pending_empty") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Pending inbox is empty", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Detected SMS and payment app notifications appear here for your confirmation before anything is saved. Enable detection in Settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val catMap = uiState.categories.associateBy { it.id }
                        items(uiState.pendingTransactions, key = { "pending_${it.id}" }) { candidate ->
                            PendingTransactionCard(
                                candidate = candidate,
                                suggestedCategoryName = candidate.suggestedCategoryId?.let { catMap[it]?.name },
                                onReview = { pendingToConfirm = candidate },
                                onIgnore = { onIgnorePending(candidate.id) },
                                onAlreadyRecorded = { onMarkPendingAlreadyRecorded(candidate.id) }
                            )
                        }
                    }
                }

                MoneyVaultTab.INSIGHTS -> {
                    item(key = "insights_panel") {
                        FinancialIntelligencePanel(
                            report = uiState.intelligenceReport,
                            recurringOverview = uiState.recurringOverview,
                            insights = uiState.financialInsights
                        )
                    }
                }

                MoneyVaultTab.BUDGETS -> {
                    item(key = "budget_rollover_action") {
                        OutlinedButton(
                            onClick = onCopyBudgetsFromPreviousMonth,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Copy budgets from previous month")
                        }
                    }
                    val m = uiState.overview?.monthSummary
                    if (m?.overallBudgetStatus == null && m?.categoryBudgetStatuses.isNullOrEmpty()) {
                        item(key = "budgets_empty") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("No budgets for ${uiState.selectedMonth.format(MonthFormatter)}", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Set an overall monthly budget or category limits with configurable alert thresholds and optional rollover.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        m?.overallBudgetStatus?.let { status ->
                            item(key = "overall_budget") {
                                BudgetStatusCard(
                                    status = status,
                                    isOverall = true,
                                    onEdit = { editingBudget = status; showBudgetDialog = true },
                                    onDelete = { onDeleteBudget(status.budget.id) }
                                )
                            }
                        }
                        items(m?.categoryBudgetStatuses.orEmpty(), key = { "budget_${it.budget.id}" }) { status ->
                            BudgetStatusCard(
                                status = status,
                                isOverall = false,
                                onEdit = { editingBudget = status; showBudgetDialog = true },
                                onDelete = { onDeleteBudget(status.budget.id) }
                            )
                        }
                    }
                }

                MoneyVaultTab.RECURRING -> {
                    uiState.recurringOverview?.let { recOv ->
                        item(key = "rec_summary") {
                            BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                                Text("Monthly Recurring & Subscriptions", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Est. Expenses: ${MoneyFormatter.format(recOv.activeMonthlyExpenseMinor)}", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = HvCoral)
                                    Text("Est. Income: ${MoneyFormatter.format(recOv.activeMonthlyIncomeMinor)}", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = HvEmerald)
                                }
                                Text(
                                    text = "${recOv.activeCount} active • ${recOv.pausedCount} paused • ${recOv.overdueItems.size} overdue",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (recOv.overdueItems.isNotEmpty()) HvAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Active rules auto-post idempotently when due (zero duplicates; edits affect future occurrences only).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (uiState.recurringRules.isEmpty()) {
                        item(key = "rec_empty") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("No recurring transactions", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Automate salary, rent, subscriptions, or bills with duplicate-safe occurrence generation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val catMap = uiState.categories.associateBy { it.id }
                        items(uiState.recurringRules, key = { "rec_${it.id}" }) { rule ->
                            RecurringRuleCard(
                                rule = rule,
                                categoryName = catMap[rule.categoryId]?.name ?: "Category",
                                onEdit = { editingRecurring = rule; showRecurringDialog = true },
                                onPauseResume = {
                                    val next = if (rule.status == RecurringStatus.ACTIVE) RecurringStatus.PAUSED else RecurringStatus.ACTIVE
                                    onSetRecurringStatus(rule.id, next)
                                },
                                onCancel = { onSetRecurringStatus(rule.id, RecurringStatus.CANCELLED) },
                                onDelete = { onDeleteRecurring(rule.id) }
                            )
                        }
                    }
                }

                MoneyVaultTab.SAVINGS -> {
                    val progressList = uiState.overview?.goalProgressList.orEmpty()
                    if (progressList.isEmpty()) {
                        item(key = "goals_empty") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Start a savings goal", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Track deposits, withdrawals, contribution history, and habit-linked rewards in one place.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(progressList, key = { "goal_${it.goal.id}" }) { progress ->
                            SavingsGoalCard(
                                progress = progress,
                                onDeposit = { contribGoal = progress.goal to SavingsContributionType.CONTRIBUTION },
                                onWithdraw = { contribGoal = progress.goal to SavingsContributionType.WITHDRAWAL },
                                onEdit = { editingGoal = progress.goal; showGoalDialog = true },
                                onChangeStatus = { status -> onSetGoalStatus(progress.goal.id, status) },
                                onReverseContribution = onReverseContribution,
                                onDelete = { onDeleteGoal(progress.goal.id) }
                            )
                        }
                    }
                }

                MoneyVaultTab.HABIT_RULES -> {
                    if (uiState.habitSavingsRules.isEmpty()) {
                        item(key = "hr_empty") {
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Link habits to savings", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Example: Complete Workout -> save ₹50 toward Emergency Fund. Rewards require your approval by default, with optional auto-credit per rule.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val habitMap = uiState.habits.associateBy { it.id }
                        val goalMap = uiState.savingsGoals.associateBy { it.id }
                        items(uiState.habitSavingsRules, key = { "hr_${it.id}" }) { rule ->
                            HabitSavingsRuleCard(
                                rule = rule,
                                habitName = habitMap[rule.habitId]?.name ?: "Habit",
                                goalName = goalMap[rule.goalId]?.name ?: "Goal",
                                onToggle = { onToggleHabitRule(rule.id, it) },
                                onDelete = { onDeleteHabitRule(rule.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTxDialog) {
        TransactionEditorDialog(
            editing = editingTx,
            defaultType = defaultTxType,
            categories = uiState.categories,
            onSave = { type, amountMinor, catId, merchant, note, method, date ->
                onSaveTransaction(editingTx?.id, type, amountMinor, catId, merchant, note, method, date)
                showTxDialog = false
            },
            onDismiss = { showTxDialog = false }
        )
    }

    if (showBudgetDialog) {
        BudgetEditorDialog(
            editing = editingBudget,
            categories = uiState.categories.filter { it.type == FinanceCategoryType.EXPENSE },
            onSave = { catId, limitMinor, alertPct, rollover ->
                onSaveBudget(catId, limitMinor, alertPct, rollover)
                showBudgetDialog = false
                editingBudget = null
            },
            onDismiss = { showBudgetDialog = false; editingBudget = null }
        )
    }

    if (showRecurringDialog) {
        RecurringEditorDialog(
            editing = editingRecurring,
            categories = uiState.categories,
            onSave = { type, title, amountMinor, catId, method, freq, start ->
                val cur = editingRecurring
                if (cur != null) {
                    onUpdateRecurring(cur.id, type, title, amountMinor, catId, method, freq)
                } else {
                    onCreateRecurring(type, title, amountMinor, catId, method, freq, start)
                }
                showRecurringDialog = false
                editingRecurring = null
            },
            onDismiss = { showRecurringDialog = false; editingRecurring = null }
        )
    }

    if (showGoalDialog) {
        GoalEditorDialog(
            editing = editingGoal,
            onSave = { name, desc, targetMinor, targetDate ->
                val cur = editingGoal
                if (cur != null) {
                    onUpdateGoal(cur.id, name, desc, targetMinor, targetDate)
                } else {
                    onCreateGoal(name, desc, targetMinor, targetDate)
                }
                showGoalDialog = false
                editingGoal = null
            },
            onDismiss = { showGoalDialog = false; editingGoal = null }
        )
    }

    contribGoal?.let { (goal, type) ->
        ContributionDialog(
            goal = goal,
            type = type,
            onSave = { amountMinor, note ->
                onAddContribution(goal.id, type, amountMinor, note)
                contribGoal = null
            },
            onDismiss = { contribGoal = null }
        )
    }

    if (showHabitRuleDialog) {
        HabitRuleEditorDialog(
            habits = uiState.habits,
            goals = uiState.savingsGoals,
            onSave = { habitId, goalId, trigger, amountMinor, requiresConfirm ->
                onCreateHabitRule(habitId, goalId, trigger, amountMinor, requiresConfirm)
                showHabitRuleDialog = false
            },
            onDismiss = { showHabitRuleDialog = false }
        )
    }

    pendingToConfirm?.let { candidate ->
        PendingConfirmationDialog(
            candidate = candidate,
            categories = uiState.categories,
            onConfirmSave = { draft ->
                onConfirmPending(candidate.id, draft)
                pendingToConfirm = null
            },
            onIgnore = {
                onIgnorePending(candidate.id)
                pendingToConfirm = null
            },
            onAlreadyRecorded = {
                onMarkPendingAlreadyRecorded(candidate.id)
                pendingToConfirm = null
            },
            onReviewLater = { pendingToConfirm = null }
        )
    }

    if (showQuickExpenseSheet) {
        QuickExpenseBottomSheet(
            categories = uiState.categories.filter { it.type == FinanceCategoryType.EXPENSE },
            onSave = { minor, catId, merchant, note ->
                onSaveTransaction(
                    null,
                    TransactionType.EXPENSE,
                    minor,
                    catId,
                    merchant,
                    note,
                    "UPI",
                    LocalDate.now()
                )
                showQuickExpenseSheet = false
            },
            onDismiss = { showQuickExpenseSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickExpenseBottomSheet(
    categories: List<FinanceCategory>,
    onSave: (Long, Long?, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.id) }
    var showOptional by remember { mutableStateOf(false) }
    var merchant by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(
            topStart = com.habitvault.app.presentation.theme.HvRadius.BottomSheet,
            topEnd = com.habitvault.app.presentation.theme.HvRadius.BottomSheet
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Quick Expense", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; error = null },
                label = { Text("Amount (₹) *") },
                placeholder = { Text("0.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (categories.isNotEmpty()) {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { c ->
                        FilterChip(
                            selected = selectedCatId == c.id,
                            onClick = { selectedCatId = c.id },
                            label = { Text(c.name) }
                        )
                    }
                }
            }
            TextButton(onClick = { showOptional = !showOptional }) {
                Text(if (showOptional) "Hide optional details" else "Add merchant / note (optional)")
            }
            if (showOptional) {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val minor = MoneyFormatter.parseToMinorUnits(amountText)
                    if (minor == null) {
                        error = "Enter a valid positive amount (up to 2 decimals)."
                    } else {
                        onSave(minor, selectedCatId, merchant, note)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Expense")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PendingTransactionCard(
    candidate: PendingTransaction,
    suggestedCategoryName: String?,
    onReview: () -> Unit,
    onIgnore: () -> Unit,
    onAlreadyRecorded: () -> Unit
) {
    val accent = when (candidate.type) {
        TransactionType.INCOME -> HvEmerald
        TransactionType.EXPENSE -> HvCoral
        TransactionType.REFUND -> HvTeal
        TransactionType.TRANSFER -> HvIndigo
    }
    val confColor = when (candidate.confidence) {
        DetectionConfidence.HIGH -> HvEmerald
        DetectionConfidence.MEDIUM -> HvAmber
        DetectionConfidence.LOW -> HvCoral
    }
    BentoCard(modifier = Modifier.fillMaxWidth(), onClick = onReview, contentPadding = 14.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = candidate.merchant.ifBlank { candidate.sourceApp },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildList {
                        add(candidate.type.label)
                        suggestedCategoryName?.let { add("Suggested: $it") }
                        add(candidate.sourceApp)
                        add(candidate.detectionSource.label)
                    }.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${candidate.occurredDate.format(TxDateFormatter)} • ${candidate.confidence.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = confColor
                )
            }
            Text(
                text = MoneyFormatter.format(candidate.amountMinor, candidate.currencyCode),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                color = accent
            )
        }
        candidate.duplicateHint?.let { hint ->
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = HvAmber.copy(alpha = 0.16f)
            ) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = HvAmber,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onReview, modifier = Modifier.weight(1f)) {
                Text("Confirm", maxLines = 1)
            }
            TextButton(onClick = onAlreadyRecorded) {
                Text("Recorded", maxLines = 1)
            }
            TextButton(onClick = onIgnore) {
                Text("Ignore", color = HvCoral, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PendingConfirmationDialog(
    candidate: PendingTransaction,
    categories: List<FinanceCategory>,
    onConfirmSave: (PendingConfirmationDraft) -> Unit,
    onIgnore: () -> Unit,
    onAlreadyRecorded: () -> Unit,
    onReviewLater: () -> Unit
) {
    var editMode by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(candidate.type) }
    var amountText by remember { mutableStateOf(MoneyFormatter.toPlainInputString(candidate.amountMinor)) }
    var merchant by remember { mutableStateOf(candidate.merchant) }
    var method by remember { mutableStateOf(candidate.paymentMethod) }
    var note by remember { mutableStateOf("") }
    val matchingCats = categories.filter {
        when (type) {
            TransactionType.INCOME -> it.type == FinanceCategoryType.INCOME
            TransactionType.EXPENSE, TransactionType.REFUND -> it.type == FinanceCategoryType.EXPENSE
            TransactionType.TRANSFER -> false
        }
    }
    var selectedCatId by remember(type) {
        mutableStateOf(
            candidate.suggestedCategoryId?.takeIf { id -> matchingCats.any { it.id == id } }
                ?: matchingCats.firstOrNull()?.id
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onReviewLater,
        title = {
            Column {
                Text("Transaction detected", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Detected from ${candidate.sourceApp} (${candidate.detectionSource.label}) — review before saving",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!editMode) {
                    GradientHeroCard(colors = listOf(HvIndigo, HvPurple), modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        Text("DETECTED AMOUNT", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text(
                            text = MoneyFormatter.format(candidate.amountMinor, candidate.currencyCode),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Merchant: ${merchant.ifBlank { candidate.sourceApp }}", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text(
                            text = "Suggested: ${type.label} • ${matchingCats.firstOrNull { it.id == selectedCatId }?.name ?: "Uncategorized"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    candidate.duplicateHint?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = HvAmber)
                    }
                    Text(
                        text = "Not saved yet. Confirm to record in your Money Vault, or edit details first.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransactionType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; error = null },
                        label = { Text("Amount (${candidate.currencyCode}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = { Text("Merchant / Sender") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (matchingCats.isNotEmpty()) {
                        Text("Category", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            matchingCats.forEach { c ->
                                FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name) })
                            }
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DEFAULT_PAYMENT_METHODS.forEach { pm ->
                            FilterChip(selected = method == pm, onClick = { method = pm }, label = { Text(pm) })
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editMode = !editMode }) {
                        Text(if (editMode) "Summary" else "Edit Details")
                    }
                    TextButton(onClick = onAlreadyRecorded) {
                        Text("Already recorded")
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val minor = MoneyFormatter.parseToMinorUnits(amountText)
                if (minor == null) {
                    error = "Enter a valid positive amount."
                } else {
                    onConfirmSave(
                        PendingConfirmationDraft(
                            type = type,
                            amountMinor = minor,
                            categoryId = selectedCatId,
                            merchant = merchant,
                            paymentMethod = method,
                            occurredDate = candidate.occurredDate,
                            note = note
                        )
                    )
                }
            }) { Text("Confirm & Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onIgnore) { Text("Ignore", color = HvCoral) }
                TextButton(onClick = onReviewLater) { Text("Later") }
            }
        }
    )
}

@Composable
private fun HeroMiniStat(label: String, value: String, dotColor: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.22f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PendingRewardsBanner(
    rewards: List<SavingsContribution>,
    onConfirm: (Long) -> Unit,
    onDismiss: (Long) -> Unit
) {
    GradientHeroCard(colors = listOf(Color(0xFF4338CA), HvPurple), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${rewards.size} habit reward(s) ready to confirm",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        rewards.take(3).forEach { r ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(r.note.ifBlank { "Habit reward" }, style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(MoneyFormatter.format(r.amountMinor), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = Color.White.copy(alpha = 0.85f))
                }
                TextButton(onClick = { onDismiss(r.id) }) { Text("Skip", color = Color.White.copy(alpha = 0.8f)) }
                Button(onClick = { onConfirm(r.id) }) { Text("Approve") }
            }
        }
    }
}

@Composable
private fun TransactionRowCard(
    tx: FinanceTransaction,
    category: FinanceCategory?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val (accent, sign) = when (tx.type) {
        TransactionType.INCOME -> HvEmerald to "+"
        TransactionType.EXPENSE -> HvCoral to "-"
        TransactionType.REFUND -> HvTeal to "+"
        TransactionType.TRANSFER -> HvIndigo to ""
    }
    BentoCard(modifier = Modifier.fillMaxWidth(), onClick = onEdit, contentPadding = 14.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tx.type.label.take(1),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.merchant.ifBlank { category?.name ?: tx.type.label },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildList {
                        add(category?.name ?: tx.type.label)
                        add(tx.paymentMethod)
                        add(tx.occurredDate.format(TxDateFormatter))
                        if (tx.recurringRuleId != null) add("Auto")
                    }.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$sign${MoneyFormatter.format(tx.amountMinor)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = accent
                )
                Text(
                    text = "Delete",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onDelete).padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun FinancialIntelligencePanel(
    report: SpendingIntelligenceReport?,
    recurringOverview: RecurringOverviewSummary?,
    insights: List<CombinedInsight>
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (report == null || (report.totalIncomeMinor == 0L && report.totalNetExpenseMinor == 0L && insights.isEmpty())) {
            BentoCard(modifier = Modifier.fillMaxWidth()) {
                Text("No financial history for this month", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Add confirmed income or expenses to see spending trends, top merchants, month-over-month deltas, and offline insights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        report.monthComparison?.let { cmp ->
            GradientHeroCard(colors = listOf(HvIndigo, HvPurple), modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Text("MONTH-OVER-MONTH", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Avg Daily Spend", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text(MoneyFormatter.format(report.averageDailyExpenseMinor), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"), color = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        val deltaPct = cmp.expenseDeltaPercent
                        Text("vs ${cmp.previousMonth}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text(
                            text = when {
                                deltaPct == null -> "No prior data"
                                deltaPct > 0 -> "+$deltaPct% spend"
                                deltaPct < 0 -> "$deltaPct% spend"
                                else -> "Flat spend"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        insights.forEach { insight ->
            val accent = when (insight.tone) {
                InsightTone.POSITIVE -> HvEmerald
                InsightTone.WARNING -> HvCoral
                InsightTone.INFO -> HvTeal
            }
            BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Text(insight.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = accent)
                Spacer(modifier = Modifier.height(2.dp))
                Text(insight.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (report.topMerchants.isNotEmpty()) {
            BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Text("Top Merchants", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Spacer(modifier = Modifier.height(6.dp))
                report.topMerchants.take(5).forEach { m ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${m.merchant} (${m.transactionCount})", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(MoneyFormatter.format(m.netSpendMinor), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = HvCoral)
                    }
                }
            }
        }

        if (report.largestTransactions.isNotEmpty()) {
            BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Text("Largest Expenses", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Spacer(modifier = Modifier.height(6.dp))
                report.largestTransactions.take(4).forEach { tx ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tx.merchant.ifBlank { tx.paymentMethod }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(MoneyFormatter.format(tx.amountMinor), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = HvAmber)
                    }
                }
            }
        }

        recurringOverview?.let { rec ->
            if (rec.overdueItems.isNotEmpty() || rec.upcoming30Days.isNotEmpty()) {
                BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    Text("Upcoming Recurring (30d)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Spacer(modifier = Modifier.height(6.dp))
                    (rec.overdueItems + rec.upcoming30Days).take(5).forEach { item ->
                        val label = when {
                            item.isOverdue -> "Overdue"
                            item.daysUntilDue == 0L -> "Today"
                            else -> "In ${item.daysUntilDue}d"
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.rule.title} • $label", style = MaterialTheme.typography.bodySmall, color = if (item.isOverdue) HvCoral else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            Text(MoneyFormatter.format(item.rule.amountMinor), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetStatusCard(status: BudgetStatus, isOverall: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val barColor = when {
        status.isExceeded -> HvCoral
        status.isAlertTriggered -> HvAmber
        else -> HvEmerald
    }
    BentoCard(modifier = Modifier.fillMaxWidth(), onClick = onEdit) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = status.categoryName,
                    style = if (isOverall) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${MoneyFormatter.format(status.spentMinor)} of ${MoneyFormatter.format(status.budget.limitMinor)}" +
                        if (status.budget.rolloverEnabled) " • Rollover" else "",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${status.percentUsed}%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = barColor
            )
            IconButton(onClick = onDelete) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete budget", modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (status.percentUsed / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = barColor.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (status.isExceeded) {
                "Exceeded by ${MoneyFormatter.format(status.exceededMinor)}"
            } else {
                "${MoneyFormatter.format(status.remainingMinor)} remaining • alert at ${status.budget.alertThresholdPercent}% • Tap to edit"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (status.isExceeded) HvCoral else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RecurringRuleCard(
    rule: RecurringRule,
    categoryName: String,
    onEdit: () -> Unit,
    onPauseResume: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = if (rule.type == FinanceCategoryType.INCOME) HvEmerald else HvCoral
    BentoCard(modifier = Modifier.fillMaxWidth(), onClick = onEdit) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(rule.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "$categoryName • ${rule.frequency.label} • Next: ${rule.nextOccurrenceDate}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = MoneyFormatter.format(rule.amountMinor),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = accent
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(rule.status.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("Edit") }
            if (rule.status != RecurringStatus.CANCELLED) {
                TextButton(onClick = onPauseResume) {
                    Text(if (rule.status == RecurringStatus.ACTIVE) "Pause" else "Resume")
                }
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
            TextButton(onClick = onDelete) { Text("Delete", color = HvCoral) }
        }
    }
}

@Composable
private fun SavingsGoalCard(
    progress: SavingsGoalProgress,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onChangeStatus: (SavingsGoalStatus) -> Unit,
    onReverseContribution: (Long) -> Unit,
    onDelete: () -> Unit
) {
    var showHistory by remember { mutableStateOf(false) }
    BentoCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${progress.goal.name} • ${progress.goal.status.label}", style = MaterialTheme.typography.titleMedium)
                if (progress.goal.description.isNotBlank()) {
                    Text(progress.goal.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    text = "${MoneyFormatter.format(progress.confirmedSavedMinor)} / ${MoneyFormatter.format(progress.goal.targetMinor)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${progress.percentComplete}%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = HvEmerald
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress.progressFraction },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = HvEmerald,
            trackColor = HvEmerald.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round
        )
        val infoParts = buildList {
            if (progress.habitRewardMinor > 0L) add("Habit rewards: ${MoneyFormatter.format(progress.habitRewardMinor)}")
            if (progress.pendingMinor > 0L) add("Pending: ${MoneyFormatter.format(progress.pendingMinor)}")
            progress.estimatedDaysToTarget?.let { add("~${it}d at current pace") }
        }
        if (infoParts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(infoParts.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = HvTeal)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDeposit, modifier = Modifier.weight(1f)) { Text("+ Add") }
            OutlinedButton(onClick = onWithdraw, modifier = Modifier.weight(1f)) { Text("Withdraw") }
            IconButton(onClick = onEdit) {
                Icon(painterResource(R.drawable.ic_edit), contentDescription = "Edit goal")
            }
            IconButton(onClick = onDelete) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete goal", tint = HvCoral)
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { showHistory = !showHistory }) {
                Text(if (showHistory) "Hide history" else "History (${progress.contributions.size})")
            }
            if (progress.goal.status == SavingsGoalStatus.ACTIVE) {
                TextButton(onClick = { onChangeStatus(SavingsGoalStatus.PAUSED) }) { Text("Pause") }
                TextButton(onClick = { onChangeStatus(SavingsGoalStatus.COMPLETED) }) { Text("Complete") }
            } else {
                TextButton(onClick = { onChangeStatus(SavingsGoalStatus.ACTIVE) }) { Text("Resume") }
            }
            TextButton(onClick = { onChangeStatus(SavingsGoalStatus.ARCHIVED) }) { Text("Archive") }
        }
        if (showHistory && progress.contributions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                progress.contributions.take(6).forEach { c ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${c.date.format(TxDateFormatter)} • ${c.type.label}${if (c.note.isNotBlank()) " (${c.note})" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = MoneyFormatter.format(c.amountMinor),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
                        )
                        TextButton(onClick = { onReverseContribution(c.id) }) {
                            Text("Reverse", color = HvCoral, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitSavingsRuleCard(
    rule: HabitSavingsRule,
    habitName: String,
    goalName: String,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    BentoCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("$habitName -> $goalName", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${MoneyFormatter.format(rule.amountMinor)} • ${rule.triggerType.label} • ${if (rule.requiresConfirmation) "Requires approval" else "Auto-credit"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = rule.isEnabled, onCheckedChange = onToggle)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDelete) { Text("Remove", color = HvCoral) }
        }
    }
}

@Composable
private fun TransactionEditorDialog(
    editing: FinanceTransaction?,
    defaultType: TransactionType,
    categories: List<FinanceCategory>,
    onSave: (TransactionType, Long, Long?, String, String, String, LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(editing?.type ?: defaultType) }
    var amountText by remember { mutableStateOf(editing?.let { MoneyFormatter.toPlainInputString(it.amountMinor) } ?: "") }
    var merchant by remember { mutableStateOf(editing?.merchant ?: "") }
    var note by remember { mutableStateOf(editing?.note ?: "") }
    var method by remember { mutableStateOf(editing?.paymentMethod ?: "UPI") }
    val matchingCats = categories.filter {
        when (type) {
            TransactionType.INCOME -> it.type == FinanceCategoryType.INCOME
            TransactionType.EXPENSE, TransactionType.REFUND -> it.type == FinanceCategoryType.EXPENSE
            TransactionType.TRANSFER -> false
        }
    }
    var selectedCatId by remember(type) { mutableStateOf(editing?.categoryId?.takeIf { id -> matchingCats.any { it.id == id } } ?: matchingCats.firstOrNull()?.id) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Add transaction" else "Edit transaction") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text(if (type == TransactionType.INCOME) "Source" else "Merchant / Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (matchingCats.isNotEmpty()) {
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        matchingCats.forEach { c ->
                            FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name) })
                        }
                    }
                }
                Text("Payment method", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DEFAULT_PAYMENT_METHODS.forEach { pm ->
                        FilterChip(selected = method == pm, onClick = { method = pm }, label = { Text(pm) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val minor = MoneyFormatter.parseToMinorUnits(amountText)
                if (minor == null) {
                    error = "Enter a valid positive amount (up to 2 decimals)."
                } else {
                    onSave(type, minor, selectedCatId, merchant, note, method, editing?.occurredDate ?: LocalDate.now())
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BudgetEditorDialog(
    editing: BudgetStatus? = null,
    categories: List<FinanceCategory>,
    onSave: (Long?, Long, Int, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCatId by remember { mutableStateOf(editing?.budget?.categoryId) }
    var limitText by remember { mutableStateOf(editing?.let { MoneyFormatter.toPlainInputString(it.budget.limitMinor) } ?: "") }
    var alertText by remember { mutableStateOf((editing?.budget?.alertThresholdPercent ?: 80).toString()) }
    var rollover by remember { mutableStateOf(editing?.budget?.rolloverEnabled ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Set monthly budget" else "Edit monthly budget") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Scope", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = selectedCatId == null, onClick = { selectedCatId = null }, label = { Text("Overall") })
                    categories.forEach { c ->
                        FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name) })
                    }
                }
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it; error = null },
                    label = { Text("Monthly limit (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = alertText,
                    onValueChange = { alertText = it },
                    label = { Text("Alert threshold (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Enable rollover hint", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = rollover, onCheckedChange = { rollover = it })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val limitMinor = MoneyFormatter.parseToMinorUnits(limitText)
                val alert = alertText.toIntOrNull()?.coerceIn(10, 100) ?: 80
                if (limitMinor == null) error = "Enter a valid positive limit."
                else onSave(selectedCatId, limitMinor, alert, rollover)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecurringEditorDialog(
    editing: RecurringRule? = null,
    categories: List<FinanceCategory>,
    onSave: (FinanceCategoryType, String, Long, Long, String, RecurringFrequency, LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(editing?.type ?: FinanceCategoryType.EXPENSE) }
    var title by remember { mutableStateOf(editing?.title ?: "") }
    var amountText by remember { mutableStateOf(editing?.let { MoneyFormatter.toPlainInputString(it.amountMinor) } ?: "") }
    var frequency by remember { mutableStateOf(editing?.frequency ?: RecurringFrequency.MONTHLY) }
    val matching = categories.filter { it.type == type }
    var catId by remember(type) { mutableStateOf(editing?.categoryId?.takeIf { id -> matching.any { it.id == id } } ?: matching.firstOrNull()?.id) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "New recurring rule" else "Edit recurring rule") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinanceCategoryType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it; error = null }, label = { Text("Title (e.g. Rent, Salary) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountText, onValueChange = { amountText = it; error = null }, label = { Text("Amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecurringFrequency.entries.forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f.label) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    matching.forEach { c ->
                        FilterChip(selected = catId == c.id, onClick = { catId = c.id }, label = { Text(c.name) })
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val minor = MoneyFormatter.parseToMinorUnits(amountText)
                val resolvedCat = catId
                when {
                    title.isBlank() -> error = "Title is required."
                    minor == null -> error = "Enter a valid positive amount."
                    resolvedCat == null -> error = "Select a category."
                    else -> onSave(type, title, minor, resolvedCat, editing?.paymentMethod ?: "UPI", frequency, editing?.startDate ?: LocalDate.now())
                }
            }) { Text(if (editing == null) "Create" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun GoalEditorDialog(
    editing: SavingsGoal? = null,
    onSave: (String, String, Long, LocalDate?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var description by remember { mutableStateOf(editing?.description ?: "") }
    var targetText by remember { mutableStateOf(editing?.let { MoneyFormatter.toPlainInputString(it.targetMinor) } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "New savings goal" else "Edit savings goal") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = null }, label = { Text("Goal name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetText, onValueChange = { targetText = it; error = null }, label = { Text("Target amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val minor = MoneyFormatter.parseToMinorUnits(targetText)
                when {
                    name.isBlank() -> error = "Goal name is required."
                    minor == null -> error = "Enter a valid positive target."
                    else -> onSave(name, description, minor, editing?.targetDate)
                }
            }) { Text(if (editing == null) "Create" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ContributionDialog(
    goal: SavingsGoal,
    type: SavingsContributionType,
    onSave: (Long, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val isWithdraw = type == SavingsContributionType.WITHDRAWAL

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isWithdraw) "Withdraw from ${goal.name}" else "Add to ${goal.name}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = amountText, onValueChange = { amountText = it; error = null }, label = { Text("Amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val minor = MoneyFormatter.parseToMinorUnits(amountText)
                if (minor == null) error = "Enter a valid positive amount."
                else onSave(minor, note)
            }) { Text(if (isWithdraw) "Withdraw" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun HabitRuleEditorDialog(
    habits: List<Habit>,
    goals: List<SavingsGoal>,
    onSave: (Long, Long, HabitSavingsTriggerType, Long, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedHabitId by remember { mutableStateOf(habits.firstOrNull()?.id) }
    var selectedGoalId by remember { mutableStateOf(goals.firstOrNull()?.id) }
    var trigger by remember { mutableStateOf(HabitSavingsTriggerType.DAILY_COMPLETION) }
    var amountText by remember { mutableStateOf("50") }
    var requiresConfirm by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link habit to savings") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (habits.isEmpty() || goals.isEmpty()) {
                    Text("Create at least one active habit and one savings goal first.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Habit", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        habits.forEach { h ->
                            FilterChip(selected = selectedHabitId == h.id, onClick = { selectedHabitId = h.id }, label = { Text(h.name, maxLines = 1) })
                        }
                    }
                    Text("Savings goal", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        goals.forEach { g ->
                            FilterChip(selected = selectedGoalId == g.id, onClick = { selectedGoalId = g.id }, label = { Text(g.name, maxLines = 1) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HabitSavingsTriggerType.entries.forEach { t ->
                            FilterChip(selected = trigger == t, onClick = { trigger = t }, label = { Text(if (t == HabitSavingsTriggerType.DAILY_COMPLETION) "Daily" else "Weekly target") })
                        }
                    }
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Reward amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require approval", style = MaterialTheme.typography.bodyMedium)
                            Text("Keep off only if you want auto-credit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = requiresConfirm, onCheckedChange = { requiresConfirm = it })
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = habits.isNotEmpty() && goals.isNotEmpty(),
                onClick = {
                    val minor = MoneyFormatter.parseToMinorUnits(amountText)
                    val hId = selectedHabitId
                    val gId = selectedGoalId
                    when {
                        hId == null || gId == null -> error = "Choose a habit and goal."
                        minor == null -> error = "Enter a valid positive amount."
                        else -> onSave(hId, gId, trigger, minor, requiresConfirm)
                    }
                }
            ) { Text("Save rule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
