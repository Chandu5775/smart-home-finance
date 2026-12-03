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
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.ExportUtils
import com.example.core.FinanceMath
import com.example.core.MarketFeedStatus
import com.example.core.StockQuote
import com.example.ui.components.CashFlowGroupedBarChart
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.DropdownPickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReadOnlyMemberBanner
import com.example.ui.components.SavingsTrendLineChart
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralNegative
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.FamilyWorkspaceData

@Composable
fun InvestmentsScreen(
    workspace: FamilyWorkspaceData,
    demoModeEnabled: Boolean,
    marketStatus: MarketFeedStatus,
    searchResults: List<StockQuote>,
    onToggleDemoMode: (Boolean) -> Unit,
    onSearchMarket: (query: String, exchange: String?) -> Unit,
    onAddWatchlist: (StockQuote) -> Unit,
    onRemoveWatchlist: (String) -> Unit,
    onRecordTrade: (
        symbol: String,
        companyName: String,
        exchange: String,
        side: String,
        quantityStr: String,
        priceStr: String,
        currency: String,
        demoData: Boolean
    ) -> Unit
) {
    val canWrite = workspace.myRole.canWrite()
    val baseCur = workspace.activeFamily?.baseCurrency ?: "INR"
    var showTradeDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var exchangeFilter by remember { mutableStateOf("ALL") }

    val displayedHoldings = remember(workspace.investments, demoModeEnabled) {
        workspace.investments.filter { it.demoData == demoModeEnabled && it.quantity > 0L }
    }
    val portfolioBreakdown = remember(displayedHoldings) {
        displayedHoldings.map { it.symbol to (it.latestPriceMinor * it.quantity) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canWrite) {
                FloatingActionButton(
                    onClick = { showTradeDialog = true },
                    modifier = Modifier.testTag("record_trade_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Record Stock Trade")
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

            // Honest Market Feed Status + Demo Mode Switch
            item {
                Surface(
                    color = if (demoModeEnabled) AmberWarning.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text(
                                text = marketStatus.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Demo Market Mode (Isolated Sample NSE/BSE)", style = MaterialTheme.typography.labelLarge)
                            Switch(
                                checked = demoModeEnabled,
                                onCheckedChange = onToggleDemoMode,
                                modifier = Modifier.testTag("demo_market_switch")
                            )
                        }
                    }
                }
            }

            // Portfolio Valuation Summary
            item {
                val valMinor = displayedHoldings.sumOf { it.latestPriceMinor * it.quantity }
                val costMinor = displayedHoldings.sumOf { it.avgBuyPriceMinor * it.quantity }
                val pnlMinor = valMinor - costMinor
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (demoModeEnabled) "Demo Portfolio Value (Not Included in Live Net Worth)"
                            else "Real Portfolio Value ($baseCur)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            FinanceMath.formatMoney(if (demoModeEnabled) valMinor else workspace.dashboard.totalInvestmentValueMinor, baseCur),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                        Text(
                            "Unrealized P&L: ${FinanceMath.formatMoney(pnlMinor, "INR")} · Realized P&L: ${FinanceMath.formatMoney(workspace.dashboard.realizedPnlMinor, baseCur)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pnlMinor >= 0) EmeraldPositive else CoralNegative
                        )
                    }
                }
            }

            if (portfolioBreakdown.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(title = "Portfolio Allocation")
                            CategoryDonutChart(
                                items = portfolioBreakdown,
                                currencyCode = "INR",
                                centerLabel = if (demoModeEnabled) "Demo" else "Stocks"
                            )
                        }
                    }
                }
            }

            // NSE / BSE Search (when Demo Market Mode enabled)
            if (demoModeEnabled) {
                item {
                    SectionHeader(title = "NSE / BSE Explorer (Demo Feed)")
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                onSearchMarket(it, exchangeFilter)
                            },
                            label = { Text("Search symbol (e.g. RELIANCE, TCS)") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        DropdownPickerField(
                            label = "Exch",
                            selected = exchangeFilter,
                            options = listOf("ALL", "NSE", "BSE"),
                            onSelected = {
                                exchangeFilter = it
                                onSearchMarket(searchQuery, it)
                            },
                            modifier = Modifier.weight(0.45f)
                        )
                    }
                }

                items(searchResults, key = { "${it.exchange}_${it.symbol}" }) { quote ->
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
                                Text("${quote.symbol} · ${quote.exchange}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(quote.companyName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(quote.providerLabel, style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FinanceMath.formatMoney(quote.latestPriceMinor, "INR"),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                if (canWrite) {
                                    TextButton(onClick = { onAddWatchlist(quote) }) {
                                        Icon(Icons.Default.Star, null)
                                        Text(" Watch")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Watchlist
            if (workspace.watchlist.isNotEmpty()) {
                item { SectionHeader(title = "Saved Watchlist") }
                items(workspace.watchlist, key = { it.id }) { item ->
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
                                Text("${item.symbol} (${item.exchange})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    item.companyName + if (item.demoData) " · DEMO" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                FinanceMath.formatMoney(item.latestPriceMinor, "INR"),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            if (canWrite) {
                                IconButton(onClick = { onRemoveWatchlist(item.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove from watchlist", tint = CoralNegative)
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = if (demoModeEnabled) "Demo Holdings" else "Family Stock Holdings") }
            if (displayedHoldings.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.ShowChart,
                        title = "No stock holdings recorded",
                        description = "Record NSE/BSE stock buy or sell trades manually to track average buy price and P&L.",
                        actionLabel = if (canWrite) "Record Trade" else null,
                        onAction = if (canWrite) ({ showTradeDialog = true }) else null
                    )
                }
            } else {
                items(displayedHoldings, key = { it.id }) { holding ->
                    val currentVal = holding.latestPriceMinor * holding.quantity
                    val costVal = holding.avgBuyPriceMinor * holding.quantity
                    val pnl = currentVal - costVal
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
                                Text("${holding.symbol} · ${holding.exchange}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${holding.quantity} shares @ avg ${FinanceMath.formatMoney(holding.avgBuyPriceMinor, holding.currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FinanceMath.formatMoney(currentVal, holding.currency),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                Text(
                                    "P&L: ${FinanceMath.formatMoney(pnl, holding.currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (pnl >= 0) EmeraldPositive else CoralNegative
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showTradeDialog) {
        var symbol by remember { mutableStateOf("") }
        var companyName by remember { mutableStateOf("") }
        var exchange by remember { mutableStateOf("NSE") }
        var side by remember { mutableStateOf("BUY") }
        var qtyStr by remember { mutableStateOf("") }
        var priceStr by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showTradeDialog = false },
            title = { Text(if (demoModeEnabled) "Record Demo Trade" else "Record Stock Trade") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = symbol, onValueChange = { symbol = it.uppercase() }, label = { Text("Stock Symbol (e.g. TCS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = companyName, onValueChange = { companyName = it }, label = { Text("Company Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownPickerField("Exchange", exchange, listOf("NSE", "BSE"), { exchange = it })
                    DropdownPickerField("Trade Side", side, listOf("BUY", "SELL"), { side = it })
                    OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it }, label = { Text("Quantity (Shares)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = priceStr, onValueChange = { priceStr = it }, label = { Text("Price per Share (INR)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecordTrade(symbol, companyName.ifBlank { symbol }, exchange, side, qtyStr, priceStr, "INR", demoModeEnabled)
                        showTradeDialog = false
                    },
                    enabled = symbol.isNotBlank() && qtyStr.isNotBlank() && priceStr.isNotBlank()
                ) { Text("Record $side") }
            },
            dismissButton = { TextButton(onClick = { showTradeDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AnalyticsScreen(
    workspace: FamilyWorkspaceData,
    buildCsv: () -> String
) {
    val context = LocalContext.current
    val d = workspace.dashboard
    val c = d.baseCurrency

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Net Worth Snapshot", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            FinanceMath.formatMoney(d.netWorthMinor, c),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (d.netWorthMinor >= 0) EmeraldPositive else CoralNegative
                        )
                        Text(
                            "Savings Rate: ${d.monthlySavingsPercent}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = TealSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val csv = buildCsv()
                            if (csv.isNotBlank()) {
                                ExportUtils.shareCsvReport(context, "SmartHome_Analytics_Report", csv)
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("analytics_export_csv")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Export CSV")
                        Text(" CSV")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "6-Month Income vs Expenses")
                    CashFlowGroupedBarChart(points = d.monthlyTrend, currencyCode = c)
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Expense Category Breakdown")
                    CategoryDonutChart(items = d.expenseByCategory, currencyCode = c, centerLabel = "Expenses")
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Savings Growth Trend")
                    SavingsTrendLineChart(points = d.monthlyTrend, currencyCode = c)
                }
            }
        }

        if (d.spendingByMember.isNotEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Member Spending Share")
                        CategoryDonutChart(items = d.spendingByMember, currencyCode = c, centerLabel = "Members")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(48.dp)) }
    }
}
