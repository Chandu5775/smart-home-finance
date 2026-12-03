package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.ExportUtils
import com.example.core.FinanceMath
import com.example.data.model.FinanceCategories
import com.example.ui.components.DropdownPickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReadOnlyMemberBanner
import com.example.ui.theme.CoralNegative
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.FamilyWorkspaceData

@Composable
fun IncomeScreen(
    workspace: FamilyWorkspaceData,
    onAddIncome: (
        title: String,
        amount: String,
        currency: String,
        category: String,
        recurring: Boolean,
        frequency: String,
        notes: String?
    ) -> Unit,
    onDeleteIncome: (String) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAddDialog by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("ALL") }

    val filtered = remember(workspace.incomes, search, selectedCat) {
        workspace.incomes.filter { rec ->
            val matchCat = selectedCat == "ALL" || rec.category == selectedCat
            val q = search.trim()
            val matchQ = q.isEmpty() || rec.title.contains(q, true) || rec.memberName.contains(q, true)
            matchCat && matchQ
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_income_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Income")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!canWrite) item { ReadOnlyMemberBanner() }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Income Summary (Filtered View)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = FinanceMath.formatMoney(workspace.dashboard.totalIncomeMinor, baseCur),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = EmeraldPositive
                        )
                        Text(
                            text = "Salary: ${FinanceMath.formatMoney(workspace.dashboard.monthlySalaryMinor, baseCur)} · Other: ${FinanceMath.formatMoney(workspace.dashboard.otherIncomeMinor, baseCur)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search income title or member") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_income_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCat == "ALL",
                        onClick = { selectedCat = "ALL" },
                        label = { Text("All") }
                    )
                    FinanceCategories.INCOME_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = selectedCat == cat,
                            onClick = { selectedCat = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Payments,
                        title = "No income records",
                        description = "Add salaries, freelance earnings, rental income, dividends, or bonuses.",
                        actionLabel = if (canWrite) "Add Income" else null,
                        onAction = if (canWrite) ({ showAddDialog = true }) else null
                    )
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${item.category} · ${item.memberName} · ${FinanceMath.formatDate(item.dateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.recurring) {
                                    Text(
                                        text = "Recurring: ${item.frequency}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (!item.notes.isNullOrBlank()) {
                                    Text(item.notes, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "+${FinanceMath.formatMoney(item.amountMinor, item.currency)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = EmeraldPositive
                                )
                                if (canWrite) {
                                    IconButton(
                                        onClick = { onDeleteIncome(item.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete income", tint = CoralNegative)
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

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(baseCur) }
        var category by remember { mutableStateOf(FinanceCategories.INCOME_CATEGORIES.first()) }
        var recurring by remember { mutableStateOf(true) }
        var frequency by remember { mutableStateOf("MONTHLY") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Income Source") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Income Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("income_title_input")
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("income_amount_input")
                    )
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    DropdownPickerField("Category", category, FinanceCategories.INCOME_CATEGORIES, { category = it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = recurring, onCheckedChange = { recurring = it })
                        Text("Recurring income")
                    }
                    if (recurring) {
                        DropdownPickerField("Frequency", frequency, FinanceCategories.FREQUENCIES, { frequency = it })
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddIncome(title, amount, currency, category, recurring, frequency, notes.ifBlank { null })
                        showAddDialog = false
                    },
                    enabled = title.isNotBlank() && amount.isNotBlank(),
                    modifier = Modifier.testTag("save_income_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ExpensesScreen(
    workspace: FamilyWorkspaceData,
    onAddExpense: (
        title: String,
        amount: String,
        currency: String,
        category: String,
        recurring: Boolean,
        frequency: String,
        creditCardId: String?,
        receiptUri: String?,
        notes: String?
    ) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showAddDialog by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("ALL") }

    val filtered = remember(workspace.expenses, search, selectedCat) {
        workspace.expenses.filter { rec ->
            val matchCat = selectedCat == "ALL" || rec.category == selectedCat
            val q = search.trim()
            val matchQ = q.isEmpty() || rec.title.contains(q, true) || rec.memberName.contains(q, true)
            matchCat && matchQ
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_expense_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Expense")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!canWrite) item { ReadOnlyMemberBanner() }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Expense Summary (Filtered View)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = FinanceMath.formatMoney(workspace.dashboard.totalExpenseMinor, baseCur),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CoralNegative
                        )
                        Text(
                            text = "${workspace.expenses.size} total household expense entries",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search expenses or member") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_expense_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = selectedCat == "ALL", onClick = { selectedCat = "ALL" }, label = { Text("All") })
                    FinanceCategories.EXPENSE_CATEGORIES.forEach { cat ->
                        FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Receipt,
                        title = "No expenses logged",
                        description = "Track groceries, utilities, rent, medical bills, card purchases, and attach receipts.",
                        actionLabel = if (canWrite) "Add Expense" else null,
                        onAction = if (canWrite) ({ showAddDialog = true }) else null
                    )
                }
            } else {
                items(filtered, key = { it.id }) { exp ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(exp.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${exp.category} · ${exp.memberName} · ${FinanceMath.formatDate(exp.dateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!exp.creditCardId.isNullOrBlank()) {
                                    val cardLabel = workspace.creditCards.firstOrNull { it.id == exp.creditCardId }?.cardName ?: "Credit Card"
                                    Text(
                                        text = "Paid via $cardLabel (included in card outstanding)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (!exp.notes.isNullOrBlank()) {
                                    Text(exp.notes, style = MaterialTheme.typography.bodySmall)
                                }
                                if (!exp.receiptUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = exp.receiptUri,
                                        contentDescription = "Receipt thumbnail for ${exp.title}",
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(MaterialTheme.shapes.small),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "-${FinanceMath.formatMoney(exp.amountMinor, exp.currency)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = CoralNegative
                                )
                                if (canWrite) {
                                    IconButton(
                                        onClick = { onDeleteExpense(exp.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete expense", tint = CoralNegative)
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

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(baseCur) }
        var category by remember { mutableStateOf(FinanceCategories.EXPENSE_CATEGORIES.first()) }
        var recurring by remember { mutableStateOf(false) }
        var frequency by remember { mutableStateOf("MONTHLY") }
        var selectedCardLabel by remember { mutableStateOf("Cash / Bank") }
        var receiptUri by remember { mutableStateOf<String?>(null) }
        var notes by remember { mutableStateOf("") }

        val cardOptions = remember(workspace.creditCards) {
            listOf("Cash / Bank") + workspace.creditCards.map { "${it.cardName} (•••• ${it.lastFourDigits})" }
        }
        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) receiptUri = uri.toString()
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Household Expense") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Expense Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                    )
                    DropdownPickerField("Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    DropdownPickerField("Category", category, FinanceCategories.EXPENSE_CATEGORIES, { category = it })
                    DropdownPickerField("Payment Method", selectedCardLabel, cardOptions, { selectedCardLabel = it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = recurring, onCheckedChange = { recurring = it })
                        Text("Recurring expense")
                    }
                    if (recurring) {
                        DropdownPickerField("Frequency", frequency, FinanceCategories.FREQUENCIES, { frequency = it })
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (receiptUri == null) "Attach Receipt Photo" else "Receipt Selected (Change)")
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cardId = if (selectedCardLabel == "Cash / Bank") null else {
                            workspace.creditCards.firstOrNull {
                                "${it.cardName} (•••• ${it.lastFourDigits})" == selectedCardLabel
                            }?.id
                        }
                        onAddExpense(title, amount, currency, category, recurring, frequency, cardId, receiptUri, notes.ifBlank { null })
                        showAddDialog = false
                    },
                    enabled = title.isNotBlank() && amount.isNotBlank(),
                    modifier = Modifier.testTag("save_expense_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun TransactionHistoryScreen(
    workspace: FamilyWorkspaceData,
    buildCsv: () -> String
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }

    val filteredTx = remember(workspace.unifiedTransactions, search, typeFilter) {
        workspace.unifiedTransactions.filter { tx ->
            val matchType = typeFilter == "ALL" || tx.type.equals(typeFilter, true)
            val q = search.trim()
            val matchQ = q.isEmpty() || tx.title.contains(q, true) || tx.category.contains(q, true) || tx.memberName.contains(q, true)
            matchType && matchQ
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Ledger (${workspace.unifiedTransactions.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Audit Log (${workspace.auditLogs.size})") })
        }

        if (tabIndex == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            label = { Text("Search transactions") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val csv = buildCsv()
                                if (csv.isNotBlank()) {
                                    ExportUtils.shareCsvReport(context, "SmartHome_Finance_Ledger", csv)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("export_csv_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Export CSV")
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL", "Income", "Expense", "Card Purchase", "EMI Payment", "Card Settlement", "Stock BUY", "Stock SELL").forEach { t ->
                            FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(t) })
                        }
                    }
                }
                if (filteredTx.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.History,
                            title = "No matching transactions",
                            description = "Adjust filters or add financial transactions."
                        )
                    }
                } else {
                    items(filteredTx, key = { "${it.type}_${it.id}_${it.dateMillis}" }) { tx ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${tx.type} · ${tx.category} · ${tx.memberName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${FinanceMath.formatDate(tx.dateMillis)} · ${tx.subtitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${if (tx.isInflow) "+" else "-"}${FinanceMath.formatMoney(tx.amountMinor, tx.currency)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (tx.isInflow) EmeraldPositive else CoralNegative
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (workspace.auditLogs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.History,
                            title = "No audit events yet",
                            description = "Immutable family activity logs appear automatically on role updates, payments, and trades."
                        )
                    }
                } else {
                    items(workspace.auditLogs, key = { it.id }) { log ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(log.action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        log.createdAt?.toDate()?.time?.let(FinanceMath::formatTimestamp) ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "By ${log.actorName} · ${log.entityType}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
