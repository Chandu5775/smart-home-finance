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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.data.model.CreditCardRecord
import com.example.data.model.FinanceCategories
import com.example.data.model.LoanRecord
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
fun LoansScreen(
    workspace: FamilyWorkspaceData,
    onAddLoan: (
        name: String,
        lender: String,
        loanType: String,
        principalStr: String,
        ratePercentStr: String,
        tenureMonthsStr: String,
        paidEmisStr: String,
        dueDayStr: String,
        interestType: String,
        currency: String
    ) -> Unit,
    onPayLoanEmi: (LoanRecord) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAdd by remember { mutableStateOf(false) }
    var scheduleLoan by remember { mutableStateOf<LoanRecord?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    modifier = Modifier.testTag("add_loan_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Loan")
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

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Total Loan Outstanding", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            FinanceMath.formatMoney(workspace.dashboard.totalOutstandingLoansMinor, baseCur),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CoralNegative
                        )
                        Text(
                            "${workspace.dashboard.upcomingEmisCount} active loans with upcoming EMIs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (workspace.loans.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.AccountBalance,
                        title = "No loans or EMIs tracked",
                        description = "Add home, vehicle, personal, or education loans with automatic reducing-balance or flat-rate amortization schedules.",
                        actionLabel = if (canWrite) "Add Loan" else null,
                        onAction = if (canWrite) ({ showAdd = true }) else null
                    )
                }
            } else {
                items(workspace.loans, key = { it.id }) { loan ->
                    val summary = remember(loan) {
                        FinanceMath.calculateLoanAmortization(
                            principalMinor = loan.principalMinor,
                            annualRateBps = loan.annualRateBps,
                            tenureMonths = loan.tenureMonths,
                            paidEmis = loan.paidEmis,
                            interestType = loan.interestType
                        )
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
                                    Text(loan.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${loan.loanType} · ${loan.lender} · ${loan.interestType} (${loan.annualRateBps / 100.0}% p.a.)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = TealSecondary.copy(alpha = 0.14f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        "${loan.paidEmis}/${loan.tenureMonths} EMIs",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TealSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { summary.completionFraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = EmeraldPositive
                            )

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("Monthly EMI", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        FinanceMath.formatMoney(summary.emiMinor, loan.currency),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Remaining Principal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        FinanceMath.formatMoney(loan.outstandingMinor, loan.currency),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = CoralNegative
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "Total Payable: ${FinanceMath.formatCompactMoney(summary.totalPayableMinor, loan.currency)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Rem. Interest: ${FinanceMath.formatCompactMoney(summary.remainingInterestMinor, loan.currency)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                            ) {
                                OutlinedButton(
                                    onClick = { scheduleLoan = loan },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null)
                                    Text(" Schedule")
                                }
                                if (canWrite && summary.remainingEmis > 0 && loan.outstandingMinor > 0L) {
                                    Button(
                                        onClick = { onPayLoanEmi(loan) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pay_emi_${loan.id}")
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null)
                                        Text(" Pay Next EMI")
                                    }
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
        var lender by remember { mutableStateOf("") }
        var loanType by remember { mutableStateOf(FinanceCategories.LOAN_TYPES.first()) }
        var principalStr by remember { mutableStateOf("") }
        var rateStr by remember { mutableStateOf("8.5") }
        var tenureStr by remember { mutableStateOf("60") }
        var paidStr by remember { mutableStateOf("0") }
        var dueDayStr by remember { mutableStateOf("5") }
        var interestType by remember { mutableStateOf("REDUCING") }
        var currency by remember { mutableStateOf(baseCur) }

        val preview = remember(principalStr, rateStr, tenureStr, paidStr, interestType, currency) {
            val pMinor = FinanceMath.parseMajorToMinor(principalStr, currency) ?: 0L
            val bps = ((rateStr.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceIn(0L, 10000L)
            val t = (tenureStr.toIntOrNull() ?: 12).coerceIn(1, 600)
            val paid = (paidStr.toIntOrNull() ?: 0).coerceIn(0, t)
            FinanceMath.calculateLoanAmortization(pMinor, bps, t, paid, interestType)
        }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Loan / EMI") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Loan Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lender, onValueChange = { lender = it }, label = { Text("Bank / Lender") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownPickerField("Loan Type", loanType, FinanceCategories.LOAN_TYPES, { loanType = it })
                    DropdownPickerField("Interest Method", interestType, listOf("REDUCING", "FLAT"), { interestType = it })
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    OutlinedTextField(value = principalStr, onValueChange = { principalStr = it }, label = { Text("Principal Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = rateStr, onValueChange = { rateStr = it }, label = { Text("Annual Interest Rate (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tenureStr, onValueChange = { tenureStr = it }, label = { Text("Tenure (Months)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text("Paid EMIs So Far") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dueDayStr, onValueChange = { dueDayStr = it }, label = { Text("EMI Due Day (1-28)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (preview.emiMinor > 0L) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                            Text(
                                text = "Calculated EMI: ${FinanceMath.formatMoney(preview.emiMinor, currency)}/mo · Total Interest: ${FinanceMath.formatMoney(preview.totalInterestMinor, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddLoan(name, lender, loanType, principalStr, rateStr, tenureStr, paidStr, dueDayStr, interestType, currency)
                        showAdd = false
                    },
                    enabled = name.isNotBlank() && principalStr.isNotBlank()
                ) { Text("Save Loan") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }

    scheduleLoan?.let { loan ->
        val summary = remember(loan) {
            FinanceMath.calculateLoanAmortization(
                loan.principalMinor, loan.annualRateBps, loan.tenureMonths, loan.paidEmis, loan.interestType
            )
        }
        AlertDialog(
            onDismissRequest = { scheduleLoan = null },
            title = { Text("${loan.name} Schedule") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Showing next installments (${summary.schedulePreview.size} total months):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    summary.schedulePreview.drop(loan.paidEmis).take(18).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("#${row.monthNumber}", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "P: ${FinanceMath.formatCompactMoney(row.principalMinor, loan.currency)} · I: ${FinanceMath.formatCompactMoney(row.interestMinor, loan.currency)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Bal: ${FinanceMath.formatCompactMoney(row.endingBalanceMinor, loan.currency)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { scheduleLoan = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun CreditCardsScreen(
    workspace: FamilyWorkspaceData,
    onAddCard: (
        cardName: String,
        bankName: String,
        lastFourDigits: String,
        limitStr: String,
        outstandingStr: String,
        billingDayStr: String,
        dueDayStr: String,
        minDueStr: String,
        currency: String
    ) -> Unit,
    onSettleCard: (CreditCardRecord, String) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAdd by remember { mutableStateOf(false) }
    var settleTarget by remember { mutableStateOf<CreditCardRecord?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    modifier = Modifier.testTag("add_card_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Credit Card")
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

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Total Credit Card Liability", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            FinanceMath.formatMoney(workspace.dashboard.totalCardOutstandingMinor, baseCur),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CoralNegative
                        )
                        Text(
                            "Total Limit: ${FinanceMath.formatMoney(workspace.dashboard.totalCardLimitMinor, baseCur)} · Last 4 digits stored securely",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (workspace.creditCards.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.CreditCard,
                        title = "No credit cards added",
                        description = "Track limits, utilization, billing dates, and settle card bills without double-counting expenses.",
                        actionLabel = if (canWrite) "Add Card" else null,
                        onAction = if (canWrite) ({ showAdd = true }) else null
                    )
                }
            } else {
                items(workspace.creditCards, key = { it.id }) { card ->
                    val pct = if (card.creditLimitMinor > 0L) {
                        ((card.outstandingMinor * 100L) / card.creditLimitMinor).toInt().coerceIn(0, 100)
                    } else 0
                    val avail = (card.creditLimitMinor - card.outstandingMinor).coerceAtLeast(0L)
                    val utilColor = when {
                        pct >= 75 -> CoralNegative
                        pct >= 40 -> AmberWarning
                        else -> EmeraldPositive
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("${card.cardName} •••• ${card.lastFourDigits}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${card.bankName} · Cycle day ${card.billingCycleDay} · Due day ${card.dueDay}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(color = utilColor.copy(alpha = 0.16f), shape = MaterialTheme.shapes.small) {
                                    Text(
                                        "$pct% used",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = utilColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = utilColor
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "Outstanding: ${FinanceMath.formatMoney(card.outstandingMinor, card.currency)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = CoralNegative
                                )
                                Text(
                                    "Avail: ${FinanceMath.formatMoney(avail, card.currency)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = EmeraldPositive
                                )
                            }
                            if (canWrite && card.outstandingMinor > 0L) {
                                OutlinedButton(
                                    onClick = { settleTarget = card },
                                    modifier = Modifier.align(Alignment.End).minimumInteractiveComponentSize().testTag("settle_card_${card.id}")
                                ) {
                                    Text("Pay Card Bill")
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
        var cardName by remember { mutableStateOf("") }
        var bankName by remember { mutableStateOf("") }
        var lastFour by remember { mutableStateOf("") }
        var limitStr by remember { mutableStateOf("") }
        var outStr by remember { mutableStateOf("0") }
        var billingDay by remember { mutableStateOf("1") }
        var dueDay by remember { mutableStateOf("18") }
        var minDue by remember { mutableStateOf("0") }
        var currency by remember { mutableStateOf(baseCur) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Credit Card") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Security Notice: Store only the last 4 digits. Never enter full card numbers or CVV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    OutlinedTextField(value = cardName, onValueChange = { cardName = it }, label = { Text("Card Nickname") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Issuing Bank") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = lastFour,
                        onValueChange = { input -> lastFour = input.filter { it.isDigit() }.take(4) },
                        label = { Text("Last 4 Digits") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    OutlinedTextField(value = limitStr, onValueChange = { limitStr = it }, label = { Text("Credit Limit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = outStr, onValueChange = { outStr = it }, label = { Text("Current Outstanding") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = minDue, onValueChange = { minDue = it }, label = { Text("Minimum Due") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = billingDay, onValueChange = { billingDay = it }, label = { Text("Billing Cycle Day") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dueDay, onValueChange = { dueDay = it }, label = { Text("Due Day of Month") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCard(cardName, bankName, lastFour, limitStr, outStr, billingDay, dueDay, minDue, currency)
                        showAdd = false
                    },
                    enabled = cardName.isNotBlank() && lastFour.length == 4 && limitStr.isNotBlank()
                ) { Text("Save Card") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }

    settleTarget?.let { card ->
        var amount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { settleTarget = null },
            title = { Text("Settle ${card.cardName} Bill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Current outstanding: ${FinanceMath.formatMoney(card.outstandingMinor, card.currency)}. Settling reduces card liability without double-counting expenses.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Payment Amount (${card.currency})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettleCard(card, amount)
                        settleTarget = null
                    },
                    enabled = amount.isNotBlank()
                ) { Text("Record Settlement") }
            },
            dismissButton = { TextButton(onClick = { settleTarget = null }) { Text("Cancel") } }
        )
    }
}
