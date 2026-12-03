package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FinanceMath
import com.example.ui.components.BalanceHeroCard
import com.example.ui.components.CashFlowGroupedBarChart
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.ReadOnlyMemberBanner
import com.example.ui.components.SavingsTrendLineChart
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralNegative
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.FamilyWorkspaceData
import com.example.ui.viewmodel.TimePeriodFilter

enum class AppDestination(val route: String, val label: String) {
    DASHBOARD("dashboard", "Dashboard"),
    INCOME("income", "Income"),
    EXPENSES("expenses", "Expenses"),
    BUDGETS("budgets", "Budgets"),
    LOANS("loans", "Loans"),
    CARDS("cards", "Cards"),
    GOALS("goals", "Goals"),
    BILLS("bills", "Bills"),
    INVESTMENTS("investments", "Stocks"),
    ANALYTICS("analytics", "Analytics"),
    FAMILY("family", "Family"),
    AI("ai", "AI Advisor"),
    NOTIFICATIONS("notifications", "Alerts"),
    SETTINGS("settings", "Settings"),
    HISTORY("history", "Transactions")
}

@Composable
fun DashboardScreen(
    workspace: FamilyWorkspaceData,
    selectedPeriod: TimePeriodFilter,
    rateSyncStatus: String?,
    onPeriodSelected: (TimePeriodFilter) -> Unit,
    onRefreshRates: () -> Unit,
    onNavigate: (AppDestination) -> Unit
) {
    val d = workspace.dashboard
    val c = d.baseCurrency
    val fam = workspace.activeFamily ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!workspace.myRole.canWrite()) {
            item { ReadOnlyMemberBanner() }
        }

        // Period Filter Chips + Live Rate Sync
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimePeriodFilter.entries.forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { onPeriodSelected(period) },
                        label = { Text(period.label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("period_chip_${period.name.lowercase()}")
                    )
                }
                AssistChip(
                    onClick = onRefreshRates,
                    label = { Text("Sync FX") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Sync,
                            contentDescription = "Refresh currency rates",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_rates_chip")
                )
            }
            if (!rateSyncStatus.isNullOrBlank()) {
                Text(
                    text = rateSyncStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        if (d.missingRateCurrencies.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Missing exchange rates",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Exchange rate unavailable for ${d.missingRateCurrencies.joinToString(", ")}. Tap 'Sync FX' to fetch live rates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Balance Hero Card
        item {
            BalanceHeroCard(
                familyName = fam.name,
                baseCurrency = c,
                availableBalanceMinor = d.availableBalanceMinor,
                netWorthMinor = d.netWorthMinor,
                savingsPercent = d.monthlySavingsPercent
            )
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AssistChip(
                    onClick = { onNavigate(AppDestination.INCOME) },
                    label = { Text("Add Income") },
                    leadingIcon = { Icon(Icons.Default.AddCircle, null, tint = EmeraldPositive, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("quick_add_income")
                )
                AssistChip(
                    onClick = { onNavigate(AppDestination.EXPENSES) },
                    label = { Text("Add Expense") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, null, tint = CoralNegative, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("quick_add_expense")
                )
                AssistChip(
                    onClick = { onNavigate(AppDestination.AI) },
                    label = { Text("Ask AI Advisor") },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, null, tint = TealSecondary, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("quick_ask_ai")
                )
                AssistChip(
                    onClick = { onNavigate(AppDestination.HISTORY) },
                    label = { Text("All Transactions") },
                    leadingIcon = { Icon(Icons.Default.AccountBalance, null, tint = NavyPrimary, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("quick_all_transactions")
                )
            }
        }

        // KPI Grid Row 1: Income & Expense
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiMetricCard(
                    title = "Total Income",
                    valueText = FinanceMath.formatCompactMoney(d.totalIncomeMinor, c),
                    subtitle = "Salary: ${FinanceMath.formatCompactMoney(d.monthlySalaryMinor, c)}",
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accentColor = EmeraldPositive,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppDestination.INCOME) }
                )
                KpiMetricCard(
                    title = "Total Expenses",
                    valueText = FinanceMath.formatCompactMoney(d.totalExpenseMinor, c),
                    subtitle = "Other Inc: ${FinanceMath.formatCompactMoney(d.otherIncomeMinor, c)}",
                    icon = Icons.AutoMirrored.Filled.TrendingDown,
                    accentColor = CoralNegative,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppDestination.EXPENSES) }
                )
            }
        }

        // KPI Grid Row 2: Savings & Investments
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiMetricCard(
                    title = "Total Savings",
                    valueText = FinanceMath.formatCompactMoney(d.totalSavingsMinor, c),
                    subtitle = "${workspace.savingsGoals.size} active goals",
                    icon = Icons.Default.Savings,
                    accentColor = TealSecondary,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppDestination.GOALS) }
                )
                KpiMetricCard(
                    title = "Investments",
                    valueText = FinanceMath.formatCompactMoney(d.totalInvestmentValueMinor, c),
                    subtitle = "P&L: ${FinanceMath.formatCompactMoney(d.unrealizedPnlMinor, c)}",
                    icon = Icons.AutoMirrored.Filled.ShowChart,
                    accentColor = EmeraldPositive,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppDestination.INVESTMENTS) }
                )
            }
        }

        // KPI Grid Row 3: Loans & Credit Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiMetricCard(
                    title = "Loans Outstanding",
                    valueText = FinanceMath.formatCompactMoney(d.totalOutstandingLoansMinor, c),
                    subtitle = "${d.upcomingEmisCount} active EMIs",
                    icon = Icons.Default.AccountBalance,
                    accentColor = AmberWarning,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppDestination.LOANS) }
                )
                KpiMetricCard(
                    title = "Card Outstanding",
                    valueText = FinanceMath.formatCompactMoney(d.totalCardOutstandingMinor, c),
                    subtitle = "${d.upcomingBillsCount} due · ${d.overdueBillsCount} overdue bills",
                    icon = Icons.Default.CreditCard,
                    accentColor = CoralNegative,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppDestination.CARDS) }
                )
            }
        }

        // Upcoming Bills & Alerts Snapshot
        if (d.overdueBillsCount > 0 || d.upcomingBillsCount > 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = "Upcoming Bills",
                                tint = if (d.overdueBillsCount > 0) CoralNegative else AmberWarning
                            )
                            Column {
                                Text(
                                    text = "${d.upcomingBillsCount} Upcoming · ${d.overdueBillsCount} Overdue Bills",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${d.upcomingEmisCount} loans with active EMI schedules",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        AssistChip(
                            onClick = { onNavigate(AppDestination.BILLS) },
                            label = { Text("View Bills") }
                        )
                    }
                }
            }
        }

        // Income vs Expense 6-Month Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Income vs Expenses (6 Months)",
                        actionLabel = "Analytics",
                        onActionClick = { onNavigate(AppDestination.ANALYTICS) }
                    )
                    CashFlowGroupedBarChart(points = d.monthlyTrend, currencyCode = c)
                }
            }
        }

        // Category Breakdown Donut
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Expense Breakdown",
                        actionLabel = "Budgets",
                        onActionClick = { onNavigate(AppDestination.BUDGETS) }
                    )
                    CategoryDonutChart(
                        items = d.expenseByCategory,
                        currencyCode = c,
                        centerLabel = selectedPeriod.label
                    )
                }
            }
        }

        // Savings Trend
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Monthly Net Savings Trend")
                    SavingsTrendLineChart(points = d.monthlyTrend, currencyCode = c)
                }
            }
        }

        // Member Spending Summary
        if (d.spendingByMember.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Family Member Spending",
                            actionLabel = "Members",
                            onActionClick = { onNavigate(AppDestination.FAMILY) }
                        )
                        val maxMember = d.spendingByMember.maxOf { it.second }.coerceAtLeast(1L)
                        d.spendingByMember.forEach { (member, spent) ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(member.ifBlank { "Member" }, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        FinanceMath.formatMoney(spent, c),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (spent.toFloat() / maxMember.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                    color = TealSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            SectionHeader(
                title = "Recent Transactions",
                actionLabel = "See All",
                onActionClick = { onNavigate(AppDestination.HISTORY) }
            )
        }

        if (workspace.unifiedTransactions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No transactions yet",
                    description = "Record your first family salary, expense, loan EMI, or investment to see live calculations here.",
                    actionLabel = if (workspace.myRole.canWrite()) "Record Expense" else null,
                    onAction = if (workspace.myRole.canWrite()) ({ onNavigate(AppDestination.EXPENSES) }) else null
                )
            }
        } else {
            items(workspace.unifiedTransactions.take(6), key = { "${it.type}_${it.id}" }) { tx ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${tx.type} · ${tx.category} · ${FinanceMath.formatDate(tx.dateMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${if (tx.isInflow) "+" else "-"}${FinanceMath.formatMoney(tx.amountMinor, tx.currency)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (tx.isInflow) EmeraldPositive else CoralNegative
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}
