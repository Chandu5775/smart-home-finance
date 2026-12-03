package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.FinanceMath
import com.example.data.model.BillRecord
import com.example.data.model.BillStatus
import com.example.data.model.FinanceCategories
import com.example.data.model.SavingsGoalRecord
import com.example.ui.components.DropdownPickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReadOnlyMemberBanner
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralNegative
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.FamilyWorkspaceData

@Composable
fun BudgetsScreen(
    workspace: FamilyWorkspaceData,
    onSaveBudget: (category: String, limitStr: String, currency: String, assignedMember: String?) -> Unit,
    onDeleteBudget: (String) -> Unit
) {
    val canManage = workspace.myRole.isAdminOrOwner()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    modifier = Modifier.testTag("add_budget_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Set Budget")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!canManage) {
                item { ReadOnlyMemberBanner() }
            }

            if (workspace.dashboard.budgetUtilization.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.PieChart,
                        title = "No monthly budgets configured",
                        description = "Set category or total household budgets to receive 80% warning and 100% overspend alerts.",
                        actionLabel = if (canManage) "Create Budget" else null,
                        onAction = if (canManage) ({ showAdd = true }) else null
                    )
                }
            } else {
                items(workspace.dashboard.budgetUtilization, key = { it.budget.id }) { item ->
                    val b = item.budget
                    val barColor = when {
                        item.percentUsed >= 100 -> CoralNegative
                        item.percentUsed >= 80 -> AmberWarning
                        else -> EmeraldPositive
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (b.category == "TOTAL") "Total Household Budget" else b.category,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Limit: ${FinanceMath.formatMoney(b.limitMinor, b.currency)}" +
                                            if (!b.assignedMemberName.isNullOrBlank()) " · ${b.assignedMemberName}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = barColor.copy(alpha = 0.16f),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "${item.percentUsed}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = barColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (canManage) {
                                        IconButton(onClick = { onDeleteBudget(b.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete budget", tint = CoralNegative)
                                        }
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (item.percentUsed / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = barColor
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Spent: ${FinanceMath.formatMoney(item.spentMinor, baseCur)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                Text(
                                    text = if (item.remainingMinor >= 0) {
                                        "Left: ${FinanceMath.formatMoney(item.remainingMinor, baseCur)}"
                                    } else {
                                        "Over: ${FinanceMath.formatMoney(-item.remainingMinor, baseCur)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (item.remainingMinor >= 0) EmeraldPositive else CoralNegative
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAdd) {
        var category by remember { mutableStateOf("TOTAL") }
        var limitStr by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(baseCur) }
        var member by remember { mutableStateOf("All Members") }
        val cats = listOf("TOTAL") + FinanceCategories.EXPENSE_CATEGORIES
        val memberOptions = listOf("All Members") + workspace.members.map { it.displayName }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Set Monthly Budget") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropdownPickerField("Category", category, cats, { category = it })
                    OutlinedTextField(
                        value = limitStr,
                        onValueChange = { limitStr = it },
                        label = { Text("Monthly Limit") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("budget_limit_input")
                    )
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    DropdownPickerField("Assigned Member", member, memberOptions, { member = it })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBudget(category, limitStr, currency, if (member == "All Members") null else member)
                        showAdd = false
                    },
                    enabled = limitStr.isNotBlank(),
                    modifier = Modifier.testTag("save_budget_button")
                ) { Text("Save Budget") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun BillsScreen(
    workspace: FamilyWorkspaceData,
    onAddBill: (name: String, category: String, amountStr: String, currency: String, daysUntilDue: Int, frequency: String, reminderDays: Int) -> Unit,
    onMarkBillPaid: (BillRecord) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    modifier = Modifier.testTag("add_bill_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Bill Reminder")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!canWrite) item { ReadOnlyMemberBanner() }

            if (workspace.bills.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "No recurring bills scheduled",
                        description = "Track electricity, internet, water, rent, school fees, and insurance premiums.",
                        actionLabel = if (canWrite) "Add Bill" else null,
                        onAction = if (canWrite) ({ showAdd = true }) else null
                    )
                }
            } else {
                items(workspace.bills, key = { it.id }) { bill ->
                    val status = bill.statusEnum()
                    val statusColor = when (status) {
                        BillStatus.PAID -> EmeraldPositive
                        BillStatus.OVERDUE -> CoralNegative
                        BillStatus.DUE_TODAY -> AmberWarning
                        BillStatus.UPCOMING -> TealSecondary
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(bill.name, style = MaterialTheme.typography.titleMedium)
                                    Surface(color = statusColor.copy(alpha = 0.16f), shape = MaterialTheme.shapes.small) {
                                        Text(
                                            status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${bill.category} · Due ${FinanceMath.formatDate(bill.dueDateMillis)} · ${bill.frequency}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    FinanceMath.formatMoney(bill.amountMinor, bill.currency),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                            if (canWrite && status != BillStatus.PAID) {
                                OutlinedButton(
                                    onClick = { onMarkBillPaid(bill) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("mark_bill_paid_${bill.id}")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPositive)
                                    Text(" Pay")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(FinanceCategories.BILL_CATEGORIES.first()) }
        var amountStr by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(baseCur) }
        var daysStr by remember { mutableStateOf("5") }
        var frequency by remember { mutableStateOf("MONTHLY") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Bill Reminder") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Bill Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownPickerField("Category", category, FinanceCategories.BILL_CATEGORIES, { category = it })
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    OutlinedTextField(
                        value = daysStr,
                        onValueChange = { daysStr = it },
                        label = { Text("Days until due (0 = today, negative = overdue)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownPickerField("Frequency", frequency, FinanceCategories.FREQUENCIES, { frequency = it })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddBill(name, category, amountStr, currency, daysStr.toIntOrNull() ?: 5, frequency, 3)
                        showAdd = false
                    },
                    enabled = name.isNotBlank() && amountStr.isNotBlank()
                ) { Text("Save Bill") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SavingsGoalsScreen(
    workspace: FamilyWorkspaceData,
    onAddGoal: (name: String, category: String, targetStr: String, currentStr: String, monthlyStr: String, currency: String, monthsToTarget: Int) -> Unit,
    onContribute: (SavingsGoalRecord, String) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAdd by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<SavingsGoalRecord?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    modifier = Modifier.testTag("add_goal_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Savings Goal")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!canWrite) item { ReadOnlyMemberBanner() }

            if (workspace.savingsGoals.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Savings,
                        title = "No financial goals yet",
                        description = "Create family goals for emergency reserves, education, home purchase, or retirement.",
                        actionLabel = if (canWrite) "Create Goal" else null,
                        onAction = if (canWrite) ({ showAdd = true }) else null
                    )
                }
            } else {
                items(workspace.savingsGoals, key = { it.id }) { goal ->
                    val pct = if (goal.targetAmountMinor > 0L) {
                        ((goal.currentAmountMinor * 100L) / goal.targetAmountMinor).toInt().coerceIn(0, 100)
                    } else 0
                    val remaining = (goal.targetAmountMinor - goal.currentAmountMinor).coerceAtLeast(0L)
                    val etaMonths = if (goal.monthlyContributionMinor > 0L && remaining > 0L) {
                        ((remaining + goal.monthlyContributionMinor - 1L) / goal.monthlyContributionMinor).toInt()
                    } else 0

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.Flag, contentDescription = null, tint = TealSecondary)
                                        Text(goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                    Text(
                                        "${goal.category} · Owner: ${goal.ownerName} · Target ${FinanceMath.formatDate(goal.targetDateMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "$pct%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldPositive,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = EmeraldPositive
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "Saved: ${FinanceMath.formatMoney(goal.currentAmountMinor, goal.currency)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                Text(
                                    "Target: ${FinanceMath.formatMoney(goal.targetAmountMinor, goal.currency)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                            if (etaMonths > 0) {
                                Text(
                                    "Projected completion: ~$etaMonths months at ${FinanceMath.formatMoney(goal.monthlyContributionMinor, goal.currency)}/mo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (canWrite && remaining > 0L) {
                                OutlinedButton(
                                    onClick = { contributeTarget = goal },
                                    modifier = Modifier.align(Alignment.End).minimumInteractiveComponentSize()
                                ) {
                                    Text("Add Contribution")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(FinanceCategories.SAVINGS_CATEGORIES.first()) }
        var target by remember { mutableStateOf("") }
        var current by remember { mutableStateOf("0") }
        var monthly by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(baseCur) }
        var monthsStr by remember { mutableStateOf("12") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Create Financial Goal") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownPickerField("Category", category, FinanceCategories.SAVINGS_CATEGORIES, { category = it })
                    OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = current, onValueChange = { current = it }, label = { Text("Initial Saved Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text("Planned Monthly Contribution") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    OutlinedTextField(value = monthsStr, onValueChange = { monthsStr = it }, label = { Text("Target Timeline (Months)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddGoal(name, category, target, current, monthly, currency, monthsStr.toIntOrNull() ?: 12)
                        showAdd = false
                    },
                    enabled = name.isNotBlank() && target.isNotBlank()
                ) { Text("Create Goal") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }

    contributeTarget?.let { goal ->
        var amount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            title = { Text("Contribute to ${goal.name}") },
            text = {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Contribution (${goal.currency})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onContribute(goal, amount)
                        contributeTarget = null
                    },
                    enabled = amount.isNotBlank()
                ) { Text("Add Funds") }
            },
            dismissButton = { TextButton(onClick = { contributeTarget = null }) { Text("Cancel") } }
        )
    }
}
