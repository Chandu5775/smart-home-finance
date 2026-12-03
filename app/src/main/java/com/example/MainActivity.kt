package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.auth.signOut
import com.example.data.repository.FamilyRepository
import com.example.data.repository.FinanceAssetsRepository
import com.example.data.repository.FinanceCoreRepository
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AppDestination
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BillsScreen
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.CreditCardsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.FamilyOnboardingScreen
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.IncomeScreen
import com.example.ui.screens.InvestmentsScreen
import com.example.ui.screens.LoansScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.SavingsGoalsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionHistoryScreen
import com.example.ui.theme.SmartHomeFinanceTheme
import com.example.ui.viewmodel.AiAssistantViewModel
import com.example.ui.viewmodel.FamilyWorkspaceData
import com.example.ui.viewmodel.SmartHomeViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // App Check MUST initialize before Firebase AI / Firestore calls
        configureAppCheck(this, intent)

        setContent {
            val auth = remember { Firebase.auth }
            var currentUid by remember { mutableStateOf(auth.currentUser?.uid) }

            DisposableEffect(auth) {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUid = firebaseAuth.currentUser?.uid
                }
                auth.addAuthStateListener(listener)
                onDispose { auth.removeAuthStateListener(listener) }
            }

            if (currentUid == null) {
                SmartHomeFinanceTheme {
                    AuthScreen(
                        onAuthSuccess = { currentUid = auth.currentUser?.uid }
                    )
                }
            } else {
                val uid = currentUid!!
                key(uid) {
                    AuthenticatedSmartHomeApp(uid = uid)
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedSmartHomeApp(uid: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val dbId = remember { context.getString(R.string.firestore_database_id) }
    val db = remember(dbId) { Firebase.firestore(database = dbId) }

    val smartHomeVm: SmartHomeViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                SmartHomeViewModel(
                    familyRepo = FamilyRepository(db = db, auth = Firebase.auth),
                    coreRepo = FinanceCoreRepository(db = db, auth = Firebase.auth),
                    assetsRepo = FinanceAssetsRepository(db = db, auth = Firebase.auth),
                    currentUserId = uid
                )
            }
        }
    )

    val aiVm: AiAssistantViewModel = viewModel(
        key = "ai_$uid",
        factory = viewModelFactory {
            initializer { AiAssistantViewModel() }
        }
    )

    val uiState by smartHomeVm.uiState.collectAsStateWithLifecycle()
    val periodFilter by smartHomeVm.periodFilter.collectAsStateWithLifecycle()
    val demoMarketMode by smartHomeVm.demoMarketMode.collectAsStateWithLifecycle()
    val marketResults by smartHomeVm.marketSearchResults.collectAsStateWithLifecycle()
    val actionStatus by smartHomeVm.actionStatus.collectAsStateWithLifecycle()
    val rateSyncStatus by smartHomeVm.rateSyncStatus.collectAsStateWithLifecycle()

    val themeMode = (uiState as? UiState.Success)?.data?.profile?.themeMode ?: "SYSTEM"

    val handleSignOut: () -> Unit = {
        aiVm.stopLiveVoice()
        signOut(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = {}
        )
    }

    SmartHomeFinanceTheme(themeMode = themeMode) {
        when (val state = uiState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Loading family finances...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Unable to sync workspace", style = MaterialTheme.typography.titleLarge)
                        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = smartHomeVm::retrySync) { Text("Retry Sync") }
                            OutlinedButton(onClick = handleSignOut) { Text("Sign Out") }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val ws = state.data
                if (ws.activeFamily == null) {
                    FamilyOnboardingScreen(
                        displayName = ws.profile.displayName.ifBlank { "Member" },
                        statusMessage = actionStatus,
                        onCreateFamily = smartHomeVm::createFamily,
                        onJoinFamily = smartHomeVm::joinFamily,
                        onSignOut = handleSignOut
                    )
                } else {
                    SmartHomeShell(
                        workspace = ws,
                        currentUserId = uid,
                        smartHomeVm = smartHomeVm,
                        aiVm = aiVm,
                        periodFilter = periodFilter,
                        demoMarketMode = demoMarketMode,
                        marketResults = marketResults,
                        actionStatus = actionStatus,
                        rateSyncStatus = rateSyncStatus,
                        onSignOut = handleSignOut
                    )
                }
            }
        }
    }
}

private fun destinationIcon(dest: AppDestination): ImageVector = when (dest) {
    AppDestination.DASHBOARD -> Icons.Default.Dashboard
    AppDestination.INCOME -> Icons.Default.Payments
    AppDestination.EXPENSES -> Icons.Default.Receipt
    AppDestination.BUDGETS -> Icons.Default.PieChart
    AppDestination.LOANS -> Icons.Default.AccountBalance
    AppDestination.CARDS -> Icons.Default.CreditCard
    AppDestination.GOALS -> Icons.Default.Savings
    AppDestination.BILLS -> Icons.AutoMirrored.Filled.ReceiptLong
    AppDestination.INVESTMENTS -> Icons.AutoMirrored.Filled.ShowChart
    AppDestination.ANALYTICS -> Icons.Default.Analytics
    AppDestination.FAMILY -> Icons.Default.Group
    AppDestination.AI -> Icons.Default.AutoAwesome
    AppDestination.NOTIFICATIONS -> Icons.Default.Notifications
    AppDestination.SETTINGS -> Icons.Default.Settings
    AppDestination.HISTORY -> Icons.Default.History
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartHomeShell(
    workspace: FamilyWorkspaceData,
    currentUserId: String,
    smartHomeVm: SmartHomeViewModel,
    aiVm: AiAssistantViewModel,
    periodFilter: com.example.ui.viewmodel.TimePeriodFilter,
    demoMarketMode: Boolean,
    marketResults: List<com.example.core.StockQuote>,
    actionStatus: String?,
    rateSyncStatus: String?,
    onSignOut: () -> Unit
) {
    var currentDest by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val unreadAlerts = remember(workspace.notifications) {
        workspace.notifications.count { !it.readFlag }
    }

    val chatTurns by aiVm.chatTurns.collectAsStateWithLifecycle()
    val streamingReply by aiVm.streamingReply.collectAsStateWithLifecycle()
    val aiLoading by aiVm.isLoading.collectAsStateWithLifecycle()
    val aiSpeaking by aiVm.isSpeaking.collectAsStateWithLifecycle()
    val isLiveVoiceActive by aiVm.isLiveVoiceActive.collectAsStateWithLifecycle()
    val liveTranscripts by aiVm.liveTranscripts.collectAsStateWithLifecycle()
    val aiError by aiVm.errorMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionStatus) {
        if (!actionStatus.isNullOrBlank()) {
            snackbarHostState.showSnackbar(actionStatus)
            smartHomeVm.clearStatus()
        }
    }

    BackHandler(enabled = currentDest != AppDestination.DASHBOARD) {
        currentDest = AppDestination.DASHBOARD
    }

    val primaryTabs = remember {
        listOf(
            AppDestination.DASHBOARD,
            AppDestination.EXPENSES,
            AppDestination.LOANS,
            AppDestination.INVESTMENTS,
            AppDestination.AI
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = workspace.activeFamily?.name ?: "SmartHome Finance",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    Text(
                        text = "${workspace.profile.displayName} · ${workspace.myRole.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))

                    AppDestination.entries.forEach { dest ->
                        NavigationDrawerItem(
                            selected = currentDest == dest,
                            onClick = {
                                currentDest = dest
                                scope.launch { drawerState.close() }
                            },
                            icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                            label = {
                                if (dest == AppDestination.NOTIFICATIONS && unreadAlerts > 0) {
                                    Text("${dest.label} ($unreadAlerts)")
                                } else {
                                    Text(dest.label)
                                }
                            },
                            modifier = Modifier.testTag("drawer_item_${dest.route}")
                        )
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = currentDest.label,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = workspace.activeFamily?.name ?: "Household",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("open_drawer_button")
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "Open navigation menu")
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { currentDest = AppDestination.NOTIFICATIONS },
                                modifier = Modifier.testTag("toolbar_alerts_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadAlerts > 0) {
                                            Badge { Text("$unreadAlerts") }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                }
                            }
                            IconButton(
                                onClick = { currentDest = AppDestination.SETTINGS },
                                modifier = Modifier.testTag("toolbar_settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings")
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar {
                            primaryTabs.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentDest == dest,
                                    onClick = { currentDest = dest },
                                    icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1) },
                                    modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail {
                            (primaryTabs + listOf(AppDestination.ANALYTICS, AppDestination.FAMILY, AppDestination.SETTINGS)).forEach { dest ->
                                NavigationRailItem(
                                    selected = currentDest == dest,
                                    onClick = { currentDest = dest },
                                    icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(modifier = Modifier.widthIn(max = 1040.dp).fillMaxSize()) {
                            when (currentDest) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    workspace = workspace,
                                    selectedPeriod = periodFilter,
                                    rateSyncStatus = rateSyncStatus,
                                    onPeriodSelected = smartHomeVm::setPeriodFilter,
                                    onRefreshRates = smartHomeVm::refreshExchangeRates,
                                    onNavigate = { currentDest = it }
                                )

                                AppDestination.INCOME -> IncomeScreen(
                                    workspace = workspace,
                                    onAddIncome = smartHomeVm::addIncome,
                                    onDeleteIncome = smartHomeVm::deleteIncome
                                )

                                AppDestination.EXPENSES -> ExpensesScreen(
                                    workspace = workspace,
                                    onAddExpense = smartHomeVm::addExpense,
                                    onDeleteExpense = smartHomeVm::deleteExpense
                                )

                                AppDestination.BUDGETS -> BudgetsScreen(
                                    workspace = workspace,
                                    onSaveBudget = smartHomeVm::saveBudget,
                                    onDeleteBudget = smartHomeVm::deleteBudget
                                )

                                AppDestination.LOANS -> LoansScreen(
                                    workspace = workspace,
                                    onAddLoan = smartHomeVm::addLoan,
                                    onPayLoanEmi = smartHomeVm::payLoanEmi
                                )

                                AppDestination.CARDS -> CreditCardsScreen(
                                    workspace = workspace,
                                    onAddCard = smartHomeVm::addCreditCard,
                                    onSettleCard = smartHomeVm::settleCreditCard
                                )

                                AppDestination.GOALS -> SavingsGoalsScreen(
                                    workspace = workspace,
                                    onAddGoal = smartHomeVm::addSavingsGoal,
                                    onContribute = smartHomeVm::contributeToGoal
                                )

                                AppDestination.BILLS -> BillsScreen(
                                    workspace = workspace,
                                    onAddBill = smartHomeVm::addBill,
                                    onMarkBillPaid = smartHomeVm::markBillPaid
                                )

                                AppDestination.INVESTMENTS -> InvestmentsScreen(
                                    workspace = workspace,
                                    demoModeEnabled = demoMarketMode,
                                    marketStatus = smartHomeVm.getMarketFeedStatus(),
                                    searchResults = marketResults,
                                    onToggleDemoMode = smartHomeVm::toggleDemoMarketMode,
                                    onSearchMarket = smartHomeVm::searchMarketStocks,
                                    onAddWatchlist = smartHomeVm::addStockToWatchlist,
                                    onRemoveWatchlist = smartHomeVm::removeWatchlistItem,
                                    onRecordTrade = smartHomeVm::recordStockTrade
                                )

                                AppDestination.ANALYTICS -> AnalyticsScreen(
                                    workspace = workspace,
                                    buildCsv = smartHomeVm::buildTransactionsCsv
                                )

                                AppDestination.HISTORY -> TransactionHistoryScreen(
                                    workspace = workspace,
                                    buildCsv = smartHomeVm::buildTransactionsCsv
                                )

                                AppDestination.FAMILY -> FamilyScreen(
                                    workspace = workspace,
                                    currentUserId = currentUserId,
                                    onSwitchFamily = smartHomeVm::switchFamily,
                                    onCreateFamily = smartHomeVm::createFamily,
                                    onJoinFamily = smartHomeVm::joinFamily,
                                    onCreateInvite = smartHomeVm::createInvite,
                                    onUpdateRole = smartHomeVm::updateMemberRole,
                                    onRemoveMember = smartHomeVm::removeMember
                                )

                                AppDestination.AI -> {
                                    val aiSummary = remember(workspace) {
                                        smartHomeVm.buildFinancialContextSummaryForAi()
                                    }
                                    AiAssistantScreen(
                                        financialContextSummary = aiSummary,
                                        chatTurns = chatTurns,
                                        streamingReply = streamingReply,
                                        isLoading = aiLoading,
                                        isSpeaking = aiSpeaking,
                                        isLiveVoiceActive = isLiveVoiceActive,
                                        liveTranscripts = liveTranscripts,
                                        errorMessage = aiError,
                                        onSendQuestion = aiVm::sendQuestion,
                                        onSpeakMessage = aiVm::speakMessage,
                                        onStartLiveVoice = aiVm::startLiveVoice,
                                        onStopLiveVoice = aiVm::stopLiveVoice,
                                        onDismissError = aiVm::clearError
                                    )
                                }

                                AppDestination.NOTIFICATIONS -> NotificationsScreen(
                                    workspace = workspace,
                                    onMarkRead = smartHomeVm::markNotificationRead
                                )

                                AppDestination.SETTINGS -> SettingsScreen(
                                    workspace = workspace,
                                    buildCsv = smartHomeVm::buildTransactionsCsv,
                                    onSaveSettings = smartHomeVm::updateSettings,
                                    onSignOut = onSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
