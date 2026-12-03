package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DefaultStockMarketDataService
import com.example.core.ExchangeRateClient
import com.example.core.ExportUtils
import com.example.core.FinanceMath
import com.example.core.MarketFeedStatus
import com.example.core.StockMarketDataService
import com.example.core.StockQuote
import com.example.data.model.AuditLogRecord
import com.example.data.model.BillRecord
import com.example.data.model.BillStatus
import com.example.data.model.BudgetRecord
import com.example.data.model.CreditCardPaymentRecord
import com.example.data.model.CreditCardRecord
import com.example.data.model.EmiPaymentRecord
import com.example.data.model.ExchangeRateRecord
import com.example.data.model.ExpenseRecord
import com.example.data.model.Family
import com.example.data.model.FamilyInvitation
import com.example.data.model.FamilyMembership
import com.example.data.model.FamilyRole
import com.example.data.model.IncomeRecord
import com.example.data.model.InvestmentHoldingRecord
import com.example.data.model.LoanRecord
import com.example.data.model.NotificationRecord
import com.example.data.model.SavingsGoalRecord
import com.example.data.model.StockTransactionRecord
import com.example.data.model.UserProfile
import com.example.data.model.WatchlistRecord
import com.example.data.repository.FamilyRepository
import com.example.data.repository.FinanceAssetsRepository
import com.example.data.repository.FinanceCoreRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TimePeriodFilter(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    ALL("All Time")
}

data class UnifiedTransactionItem(
    val id: String,
    val type: String,
    val title: String,
    val category: String,
    val memberName: String,
    val amountMinor: Long,
    val currency: String,
    val convertedMinor: Long,
    val isInflow: Boolean,
    val dateMillis: Long,
    val subtitle: String
)

data class BudgetUtilizationItem(
    val budget: BudgetRecord,
    val spentMinor: Long,
    val remainingMinor: Long,
    val percentUsed: Int
)

data class MonthlyCashFlowPoint(
    val monthLabel: String,
    val incomeMinor: Long,
    val expenseMinor: Long
)

data class DashboardMetrics(
    val baseCurrency: String = "INR",
    val totalIncomeMinor: Long = 0L,
    val monthlySalaryMinor: Long = 0L,
    val otherIncomeMinor: Long = 0L,
    val totalExpenseMinor: Long = 0L,
    val availableBalanceMinor: Long = 0L,
    val totalSavingsMinor: Long = 0L,
    val totalInvestmentValueMinor: Long = 0L,
    val totalInvestmentCostMinor: Long = 0L,
    val unrealizedPnlMinor: Long = 0L,
    val realizedPnlMinor: Long = 0L,
    val totalOutstandingLoansMinor: Long = 0L,
    val totalCardOutstandingMinor: Long = 0L,
    val totalCardLimitMinor: Long = 0L,
    val monthlySavingsPercent: Int = 0,
    val netWorthMinor: Long = 0L,
    val upcomingEmisCount: Int = 0,
    val upcomingBillsCount: Int = 0,
    val overdueBillsCount: Int = 0,
    val expenseByCategory: List<Pair<String, Long>> = emptyList(),
    val spendingByMember: List<Pair<String, Long>> = emptyList(),
    val monthlyTrend: List<MonthlyCashFlowPoint> = emptyList(),
    val budgetUtilization: List<BudgetUtilizationItem> = emptyList(),
    val missingRateCurrencies: Set<String> = emptySet()
)

data class FamilyWorkspaceData(
    val profile: UserProfile,
    val families: List<Family>,
    val activeFamily: Family?,
    val myRole: FamilyRole,
    val members: List<FamilyMembership> = emptyList(),
    val invitations: List<FamilyInvitation> = emptyList(),
    val incomes: List<IncomeRecord> = emptyList(),
    val expenses: List<ExpenseRecord> = emptyList(),
    val budgets: List<BudgetRecord> = emptyList(),
    val loans: List<LoanRecord> = emptyList(),
    val emiPayments: List<EmiPaymentRecord> = emptyList(),
    val creditCards: List<CreditCardRecord> = emptyList(),
    val creditCardPayments: List<CreditCardPaymentRecord> = emptyList(),
    val savingsGoals: List<SavingsGoalRecord> = emptyList(),
    val bills: List<BillRecord> = emptyList(),
    val investments: List<InvestmentHoldingRecord> = emptyList(),
    val stockTransactions: List<StockTransactionRecord> = emptyList(),
    val watchlist: List<WatchlistRecord> = emptyList(),
    val exchangeRates: List<ExchangeRateRecord> = emptyList(),
    val notifications: List<NotificationRecord> = emptyList(),
    val auditLogs: List<AuditLogRecord> = emptyList(),
    val dashboard: DashboardMetrics = DashboardMetrics(),
    val unifiedTransactions: List<UnifiedTransactionItem> = emptyList()
)

private data class FamilyStreamsPart1(
    val members: List<FamilyMembership>,
    val invitations: List<FamilyInvitation>,
    val incomes: List<IncomeRecord>,
    val expenses: List<ExpenseRecord>,
    val budgets: List<BudgetRecord>
)

private data class FamilyStreamsPart2(
    val loans: List<LoanRecord>,
    val emiPayments: List<EmiPaymentRecord>,
    val creditCards: List<CreditCardRecord>,
    val creditCardPayments: List<CreditCardPaymentRecord>,
    val savingsGoals: List<SavingsGoalRecord>
)

private data class FamilyStreamsPart3(
    val bills: List<BillRecord>,
    val investments: List<InvestmentHoldingRecord>,
    val stockTransactions: List<StockTransactionRecord>,
    val watchlist: List<WatchlistRecord>,
    val exchangeRates: List<ExchangeRateRecord>,
    val notifications: List<NotificationRecord>,
    val auditLogs: List<AuditLogRecord>
)

@OptIn(ExperimentalCoroutinesApi::class)
class SmartHomeViewModel(
    private val familyRepo: FamilyRepository,
    private val coreRepo: FinanceCoreRepository,
    private val assetsRepo: FinanceAssetsRepository,
    private val exchangeClient: ExchangeRateClient = ExchangeRateClient(),
    private val stockService: StockMarketDataService = DefaultStockMarketDataService(),
    val currentUserId: String
) : ViewModel() {

    private val _periodFilter = MutableStateFlow(TimePeriodFilter.MONTHLY)
    val periodFilter: StateFlow<TimePeriodFilter> = _periodFilter.asStateFlow()

    private val _demoMarketMode = MutableStateFlow(false)
    val demoMarketMode: StateFlow<Boolean> = _demoMarketMode.asStateFlow()

    private val _marketSearchResults = MutableStateFlow<List<StockQuote>>(emptyList())
    val marketSearchResults: StateFlow<List<StockQuote>> = _marketSearchResults.asStateFlow()

    private val _actionStatus = MutableStateFlow<String?>(null)
    val actionStatus: StateFlow<String?> = _actionStatus.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _rateSyncStatus = MutableStateFlow<String?>(null)
    val rateSyncStatus: StateFlow<String?> = _rateSyncStatus.asStateFlow()

    init {
        viewModelScope.launch {
            familyRepo.ensureUserProfile()
                .onFailure { Log.w(TAG, "Profile ensure failed: ${it.message}") }
        }
    }

    fun retrySync() {
        _retryTrigger.value += 1
        viewModelScope.launch {
            familyRepo.ensureUserProfile()
        }
    }

    private val profileFlow: Flow<UserProfile> = familyRepo.observeUserProfile(currentUserId)
        .map { it ?: UserProfile(userId = currentUserId) }
        .catch { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Profile stream error", err)
            emit(UserProfile(userId = currentUserId))
        }

    private val familiesFlow: Flow<List<Family>> = familyRepo.observeUserFamilies(currentUserId)

    val uiState: StateFlow<UiState<FamilyWorkspaceData>> =
        combine(
            profileFlow,
            familiesFlow,
            _retryTrigger
        ) { profile, families, _ ->
            val active = families.firstOrNull { it.id == profile.activeFamilyId } ?: families.firstOrNull()
            active?.id
        }
            .distinctUntilChanged()
            .flatMapLatest { activeFamilyId ->
                if (activeFamilyId == null) {
                    combine(profileFlow, familiesFlow) { profile, families ->
                        UiState.Success(
                            FamilyWorkspaceData(
                                profile = profile,
                                families = families,
                                activeFamily = null,
                                myRole = FamilyRole.OWNER
                            )
                        )
                    }
                } else {
                    observeFamilyBundle(activeFamilyId)
                }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Workspace stream error", root)
                emit(UiState.Error(root.message ?: "Unable to sync family workspace."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun <T> Flow<List<T>>.orEmptyOnTransientError(): Flow<List<T>> = catch { error ->
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        Log.w(TAG, "Secondary stream fallback", fsErr ?: error)
        emit(emptyList())
    }

    private fun observeFamilyBundle(fid: String): Flow<UiState<FamilyWorkspaceData>> {
        val part1Flow = combine(
            familyRepo.observeFamilyMembers(fid, currentUserId).orEmptyOnTransientError(),
            familyRepo.observeMyInvitations(currentUserId).orEmptyOnTransientError(),
            coreRepo.observeIncomes(fid, currentUserId).orEmptyOnTransientError(),
            coreRepo.observeExpenses(fid, currentUserId).orEmptyOnTransientError(),
            coreRepo.observeBudgets(fid, currentUserId).orEmptyOnTransientError()
        ) { members, invites, incomes, expenses, budgets ->
            FamilyStreamsPart1(members, invites, incomes, expenses, budgets)
        }

        val part2Flow = combine(
            assetsRepo.observeLoans(fid, currentUserId).orEmptyOnTransientError(),
            assetsRepo.observeEmiPayments(fid, currentUserId).orEmptyOnTransientError(),
            assetsRepo.observeCreditCards(fid, currentUserId).orEmptyOnTransientError(),
            assetsRepo.observeCreditCardPayments(fid, currentUserId).orEmptyOnTransientError(),
            coreRepo.observeSavingsGoals(fid, currentUserId).orEmptyOnTransientError()
        ) { loans, emis, cards, cardPays, goals ->
            FamilyStreamsPart2(loans, emis, cards, cardPays, goals)
        }

        val part3Flow = combine(
            coreRepo.observeBills(fid, currentUserId).orEmptyOnTransientError(),
            assetsRepo.observeInvestments(fid, currentUserId).orEmptyOnTransientError(),
            assetsRepo.observeStockTransactions(fid, currentUserId).orEmptyOnTransientError(),
            assetsRepo.observeWatchlist(fid, currentUserId).orEmptyOnTransientError(),
            coreRepo.observeExchangeRates(fid, currentUserId).orEmptyOnTransientError(),
            coreRepo.observeNotifications(fid, currentUserId).orEmptyOnTransientError(),
            coreRepo.observeAuditLogs(fid, currentUserId).orEmptyOnTransientError()
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            FamilyStreamsPart3(
                bills = arr[0] as List<BillRecord>,
                investments = arr[1] as List<InvestmentHoldingRecord>,
                stockTransactions = arr[2] as List<StockTransactionRecord>,
                watchlist = arr[3] as List<WatchlistRecord>,
                exchangeRates = arr[4] as List<ExchangeRateRecord>,
                notifications = arr[5] as List<NotificationRecord>,
                auditLogs = arr[6] as List<AuditLogRecord>
            )
        }

        val headerFlow = combine(profileFlow, familiesFlow, _periodFilter) { p, f, per ->
            Triple(p, f, per)
        }

        return combine(headerFlow, part1Flow, part2Flow, part3Flow) { header, p1, p2, p3 ->
            val (profile, families, period) = header
            val family = families.firstOrNull { it.id == fid }
                ?: families.firstOrNull()
                ?: return@combine UiState.Success(
                    FamilyWorkspaceData(
                        profile = profile,
                        families = families,
                        activeFamily = null,
                        myRole = FamilyRole.OWNER
                    )
                )
            val myRole = p1.members.firstOrNull { it.userId == currentUserId }?.roleEnum()
                ?: if (family.ownerId == currentUserId) FamilyRole.OWNER else FamilyRole.READ_ONLY
            val baseCurrency = family.baseCurrency
            val missingRates = mutableSetOf<String>()

            fun toBase(amountMinor: Long, fromCurrency: String): Long {
                val from = fromCurrency.uppercase()
                if (from == baseCurrency.uppercase()) return amountMinor
                val direct = p3.exchangeRates.firstOrNull {
                    it.baseCurrency.equals(from, true) && it.targetCurrency.equals(baseCurrency, true)
                }?.rateScaled
                if (direct != null) {
                    return FinanceMath.convertMinor(amountMinor, from, baseCurrency, direct)
                }
                val inverse = p3.exchangeRates.firstOrNull {
                    it.baseCurrency.equals(baseCurrency, true) && it.targetCurrency.equals(from, true)
                }?.rateScaled
                if (inverse != null && inverse > 0L) {
                    val invScaled = (1_000_000_000_000L / inverse).coerceAtLeast(1L)
                    return FinanceMath.convertMinor(amountMinor, from, baseCurrency, invScaled)
                }
                missingRates.add(from)
                return amountMinor
            }

            val periodStartMillis = computePeriodStart(period)
            val filteredIncomes = p1.incomes.filter { it.dateMillis >= periodStartMillis }
                .sortedByDescending { it.dateMillis }
            val filteredExpenses = p1.expenses.filter { it.dateMillis >= periodStartMillis }
                .sortedByDescending { it.dateMillis }

            var totalIncome = 0L
            var monthlySalary = 0L
            var otherIncome = 0L
            for (inc in filteredIncomes) {
                val conv = toBase(inc.amountMinor, inc.currency)
                totalIncome += conv
                if (inc.category.equals("Monthly salary", ignoreCase = true)) {
                    monthlySalary += conv
                } else {
                    otherIncome += conv
                }
            }

            var totalExpense = 0L
            val categoryMap = mutableMapOf<String, Long>()
            val memberMap = mutableMapOf<String, Long>()
            for (exp in filteredExpenses) {
                val conv = toBase(exp.amountMinor, exp.currency)
                totalExpense += conv
                categoryMap[exp.category] = (categoryMap[exp.category] ?: 0L) + conv
                memberMap[exp.memberName] = (memberMap[exp.memberName] ?: 0L) + conv
            }

            val totalSavings = p2.savingsGoals.sumOf { toBase(it.currentAmountMinor, it.currency) }
            val activeRealHoldings = p3.investments.filter { !it.demoData && it.quantity > 0L }
            val totalInvValue = activeRealHoldings.sumOf {
                toBase(it.latestPriceMinor * it.quantity, it.currency)
            }
            val totalInvCost = activeRealHoldings.sumOf {
                toBase(it.avgBuyPriceMinor * it.quantity, it.currency)
            }
            val unrealizedPnl = totalInvValue - totalInvCost
            val realizedPnl = p3.stockTransactions.filter { !it.demoData }.sumOf {
                toBase(it.realizedPnlMinor, it.currency)
            }
            val totalLoans = p2.loans.sumOf { toBase(it.outstandingMinor, it.currency) }
            val totalCards = p2.creditCards.sumOf { toBase(it.outstandingMinor, it.currency) }
            val totalCardLimit = p2.creditCards.sumOf { toBase(it.creditLimitMinor, it.currency) }

            val availableBalance = totalIncome - totalExpense
            val savingsPct = if (totalIncome > 0L) {
                (((totalIncome - totalExpense).toDouble() / totalIncome.toDouble()) * 100.0).toInt().coerceIn(-100, 100)
            } else {
                0
            }
            val netWorth = (availableBalance.coerceAtLeast(0L) + totalSavings + totalInvValue) - (totalLoans + totalCards)

            val upcomingEmis = p2.loans.count { it.paidEmis < it.tenureMonths && it.outstandingMinor > 0L }
            val nowMs = System.currentTimeMillis()
            val upcomingBills = p3.bills.count { it.statusEnum() == BillStatus.UPCOMING || it.statusEnum() == BillStatus.DUE_TODAY }
            val overdueBills = p3.bills.count {
                it.statusEnum() == BillStatus.OVERDUE ||
                    (it.statusEnum() != BillStatus.PAID && it.dueDateMillis < nowMs - 86_400_000L)
            }

            // Monthly trend (last 6 months)
            val trend = buildMonthlyTrend(p1.incomes, p1.expenses, ::toBase)

            // Current month budget utilization
            val curMonthKey = FinanceMath.currentMonthKey()
            val monthStart = computePeriodStart(TimePeriodFilter.MONTHLY)
            val monthExpenses = p1.expenses.filter { it.dateMillis >= monthStart }
            val budgetItems = p1.budgets.filter { it.monthKey == curMonthKey || it.monthKey.isBlank() }
                .map { b ->
                    val spent = if (b.category.equals("TOTAL", ignoreCase = true)) {
                        monthExpenses.sumOf { toBase(it.amountMinor, it.currency) }
                    } else {
                        monthExpenses.filter { it.category.equals(b.category, ignoreCase = true) }
                            .sumOf { toBase(it.amountMinor, it.currency) }
                    }
                    val limitInBase = toBase(b.limitMinor, b.currency)
                    val pct = if (limitInBase > 0L) ((spent * 100L) / limitInBase).toInt() else 0
                    BudgetUtilizationItem(
                        budget = b,
                        spentMinor = spent,
                        remainingMinor = limitInBase - spent,
                        percentUsed = pct
                    )
                }

            val unified = buildUnifiedTransactions(
                incomes = p1.incomes,
                expenses = p1.expenses,
                emiPayments = p2.emiPayments,
                cardPayments = p2.creditCardPayments,
                stockTxs = p3.stockTransactions,
                toBase = ::toBase
            )

            val metrics = DashboardMetrics(
                baseCurrency = baseCurrency,
                totalIncomeMinor = totalIncome,
                monthlySalaryMinor = monthlySalary,
                otherIncomeMinor = otherIncome,
                totalExpenseMinor = totalExpense,
                availableBalanceMinor = availableBalance,
                totalSavingsMinor = totalSavings,
                totalInvestmentValueMinor = totalInvValue,
                totalInvestmentCostMinor = totalInvCost,
                unrealizedPnlMinor = unrealizedPnl,
                realizedPnlMinor = realizedPnl,
                totalOutstandingLoansMinor = totalLoans,
                totalCardOutstandingMinor = totalCards,
                totalCardLimitMinor = totalCardLimit,
                monthlySavingsPercent = savingsPct,
                netWorthMinor = netWorth,
                upcomingEmisCount = upcomingEmis,
                upcomingBillsCount = upcomingBills,
                overdueBillsCount = overdueBills,
                expenseByCategory = categoryMap.entries.sortedByDescending { it.value }.map { it.key to it.value },
                spendingByMember = memberMap.entries.sortedByDescending { it.value }.map { it.key to it.value },
                monthlyTrend = trend,
                budgetUtilization = budgetItems,
                missingRateCurrencies = missingRates
            )

            UiState.Success(
                FamilyWorkspaceData(
                    profile = profile,
                    families = families,
                    activeFamily = family,
                    myRole = myRole,
                    members = p1.members,
                    invitations = p1.invitations.sortedByDescending { it.createdAt?.seconds ?: 0L },
                    incomes = p1.incomes.sortedByDescending { it.dateMillis },
                    expenses = p1.expenses.sortedByDescending { it.dateMillis },
                    budgets = p1.budgets,
                    loans = p2.loans,
                    emiPayments = p2.emiPayments.sortedByDescending { it.paidDateMillis },
                    creditCards = p2.creditCards,
                    creditCardPayments = p2.creditCardPayments.sortedByDescending { it.paidDateMillis },
                    savingsGoals = p2.savingsGoals,
                    bills = p3.bills.sortedBy { it.dueDateMillis },
                    investments = p3.investments,
                    stockTransactions = p3.stockTransactions.sortedByDescending { it.txDateMillis },
                    watchlist = p3.watchlist,
                    exchangeRates = p3.exchangeRates,
                    notifications = p3.notifications.sortedByDescending { it.createdAt?.seconds ?: 0L },
                    auditLogs = p3.auditLogs.sortedByDescending { it.createdAt?.seconds ?: 0L },
                    dashboard = metrics,
                    unifiedTransactions = unified
                )
            )
        }
            .conflate()
            .flowOn(Dispatchers.Default)
    }

    private fun computePeriodStart(period: TimePeriodFilter): Long {
        if (period == TimePeriodFilter.ALL) return 0L
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        when (period) {
            TimePeriodFilter.DAILY -> Unit
            TimePeriodFilter.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, -7)
            TimePeriodFilter.MONTHLY -> cal.set(Calendar.DAY_OF_MONTH, 1)
            TimePeriodFilter.YEARLY -> cal.set(Calendar.DAY_OF_YEAR, 1)
            TimePeriodFilter.ALL -> return 0L
        }
        return cal.timeInMillis
    }

    private fun buildMonthlyTrend(
        incomes: List<IncomeRecord>,
        expenses: List<ExpenseRecord>,
        toBase: (Long, String) -> Long
    ): List<MonthlyCashFlowPoint> {
        val fmt = SimpleDateFormat("MMM", Locale.US)
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val buckets = (5 downTo 0).map { offset ->
            val startCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -offset) }
            val startMs = startCal.timeInMillis
            val endCal = (startCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val endMs = endCal.timeInMillis
            Triple(fmt.format(startCal.time), startMs, endMs)
        }
        val incTotals = LongArray(6)
        val expTotals = LongArray(6)
        for (inc in incomes) {
            for (idx in buckets.indices) {
                if (inc.dateMillis in buckets[idx].second until buckets[idx].third) {
                    incTotals[idx] += toBase(inc.amountMinor, inc.currency)
                    break
                }
            }
        }
        for (exp in expenses) {
            for (idx in buckets.indices) {
                if (exp.dateMillis in buckets[idx].second until buckets[idx].third) {
                    expTotals[idx] += toBase(exp.amountMinor, exp.currency)
                    break
                }
            }
        }
        return buckets.mapIndexed { idx, (label, _, _) ->
            MonthlyCashFlowPoint(label, incTotals[idx], expTotals[idx])
        }
    }

    private fun buildUnifiedTransactions(
        incomes: List<IncomeRecord>,
        expenses: List<ExpenseRecord>,
        emiPayments: List<EmiPaymentRecord>,
        cardPayments: List<CreditCardPaymentRecord>,
        stockTxs: List<StockTransactionRecord>,
        toBase: (Long, String) -> Long
    ): List<UnifiedTransactionItem> {
        val list = mutableListOf<UnifiedTransactionItem>()
        incomes.forEach {
            list.add(
                UnifiedTransactionItem(
                    id = it.id, type = "Income", title = it.title, category = it.category,
                    memberName = it.memberName, amountMinor = it.amountMinor, currency = it.currency,
                    convertedMinor = toBase(it.amountMinor, it.currency), isInflow = true,
                    dateMillis = it.dateMillis, subtitle = it.frequency
                )
            )
        }
        expenses.forEach {
            list.add(
                UnifiedTransactionItem(
                    id = it.id,
                    type = if (!it.creditCardId.isNullOrBlank()) "Card Purchase" else "Expense",
                    title = it.title, category = it.category, memberName = it.memberName,
                    amountMinor = it.amountMinor, currency = it.currency,
                    convertedMinor = toBase(it.amountMinor, it.currency), isInflow = false,
                    dateMillis = it.dateMillis, subtitle = it.notes ?: it.frequency
                )
            )
        }
        emiPayments.forEach {
            list.add(
                UnifiedTransactionItem(
                    id = it.id, type = "EMI Payment", title = it.loanName, category = "Loan EMI",
                    memberName = "Family", amountMinor = it.amountMinor, currency = it.currency,
                    convertedMinor = toBase(it.amountMinor, it.currency), isInflow = false,
                    dateMillis = it.paidDateMillis, subtitle = "Principal + Interest"
                )
            )
        }
        cardPayments.forEach {
            list.add(
                UnifiedTransactionItem(
                    id = it.id, type = "Card Settlement", title = "Paid ${it.cardName}",
                    category = "Settlement", memberName = "Family", amountMinor = it.amountMinor,
                    currency = it.currency, convertedMinor = toBase(it.amountMinor, it.currency),
                    isInflow = false, dateMillis = it.paidDateMillis, subtitle = "Settles card liability"
                )
            )
        }
        stockTxs.filter { !it.demoData }.forEach {
            list.add(
                UnifiedTransactionItem(
                    id = it.id, type = "Stock ${it.side}", title = "${it.symbol} (${it.exchange})",
                    category = "Investments", memberName = "Family",
                    amountMinor = it.priceMinor * it.quantity, currency = it.currency,
                    convertedMinor = toBase(it.priceMinor * it.quantity, it.currency),
                    isInflow = it.side == "SELL", dateMillis = it.txDateMillis,
                    subtitle = "${it.quantity} shares"
                )
            )
        }
        return list.sortedByDescending { it.dateMillis }
    }

    fun setPeriodFilter(period: TimePeriodFilter) {
        _periodFilter.value = period
    }

    fun clearStatus() {
        _actionStatus.value = null
    }

    fun toggleDemoMarketMode(enabled: Boolean) {
        _demoMarketMode.value = enabled
        viewModelScope.launch {
            _marketSearchResults.value = stockService.searchStocks("", null, enabled)
        }
    }

    fun searchMarketStocks(query: String, exchange: String?) {
        viewModelScope.launch {
            _marketSearchResults.value = stockService.searchStocks(query, exchange, _demoMarketMode.value)
        }
    }

    fun getMarketFeedStatus(): MarketFeedStatus = stockService.getStatus(_demoMarketMode.value)

    private fun activeWorkspace(): FamilyWorkspaceData? = (uiState.value as? UiState.Success)?.data
    private fun safeActorName(ws: FamilyWorkspaceData): String =
        ws.profile.displayName.trim().ifBlank { "Family Member" }

    fun createFamily(name: String, currency: String, monthlyLimitMajor: String) {
        viewModelScope.launch {
            val limitMinor = FinanceMath.parseMajorToMinor(monthlyLimitMajor, currency) ?: 0L
            familyRepo.createFamily(name, currency, limitMinor)
                .onSuccess { _actionStatus.value = "Family workspace '$name' created." }
                .onFailure { _actionStatus.value = it.localizedMessage ?: "Failed to create family." }
        }
    }

    fun joinFamily(code: String) {
        viewModelScope.launch {
            familyRepo.joinFamilyWithCode(code)
                .onSuccess { _actionStatus.value = "Joined family workspace successfully." }
                .onFailure { _actionStatus.value = it.localizedMessage ?: "Failed to join family." }
        }
    }

    fun switchFamily(familyId: String) {
        viewModelScope.launch {
            familyRepo.setActiveFamily(familyId)
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun createInvite(role: FamilyRole) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        viewModelScope.launch {
            familyRepo.createInvitation(fam.id, fam.name, role)
                .onSuccess { code -> _actionStatus.value = "Invite code generated: $code" }
                .onFailure { _actionStatus.value = it.localizedMessage ?: "Failed to generate invite." }
        }
    }

    fun updateMemberRole(targetUid: String, role: FamilyRole) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch {
            familyRepo.updateMemberRole(fam.id, targetUid, role)
                .onSuccess { _actionStatus.value = "Member role updated to ${role.label}." }
                .onFailure { _actionStatus.value = it.localizedMessage ?: "Unable to update role." }
        }
    }

    fun removeMember(targetUid: String) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch {
            familyRepo.removeMember(fam.id, targetUid)
                .onSuccess { _actionStatus.value = "Member removed from family." }
                .onFailure { _actionStatus.value = it.localizedMessage ?: "Unable to remove member." }
        }
    }

    fun addIncome(
        title: String,
        amountStr: String,
        currency: String,
        category: String,
        recurring: Boolean,
        frequency: String,
        notes: String?
    ) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        val amountMinor = FinanceMath.parseMajorToMinor(amountStr, currency)
        if (amountMinor == null || amountMinor <= 0L) {
            _actionStatus.value = "Enter a valid positive amount."
            return
        }
        viewModelScope.launch {
            coreRepo.addIncome(
                fam.id, fam.memberUids, safeActorName(ws), title, amountMinor,
                currency, category, System.currentTimeMillis(), recurring, frequency, notes
            ).onSuccess { _actionStatus.value = "Income recorded." }
                .onFailure { _actionStatus.value = it.localizedMessage ?: "Failed to add income." }
        }
    }

    fun deleteIncome(incomeId: String) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.deleteIncome(fam.id, incomeId)
                .onSuccess { _actionStatus.value = "Income deleted." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun addExpense(
        title: String,
        amountStr: String,
        currency: String,
        category: String,
        recurring: Boolean,
        frequency: String,
        creditCardId: String?,
        receiptUri: String?,
        notes: String?
    ) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        val amountMinor = FinanceMath.parseMajorToMinor(amountStr, currency)
        if (amountMinor == null || amountMinor <= 0L) {
            _actionStatus.value = "Enter a valid positive amount."
            return
        }
        viewModelScope.launch {
            coreRepo.addExpense(
                fam.id, fam.memberUids, safeActorName(ws), title, amountMinor,
                currency, category, System.currentTimeMillis(), recurring, frequency,
                creditCardId, receiptUri, notes
            ).onSuccess {
                _actionStatus.value = "Expense saved."
                // Check budget alert threshold
                checkBudgetAlert(ws, fam, category, amountMinor)
            }.onFailure { _actionStatus.value = it.localizedMessage ?: "Failed to save expense." }
        }
    }

    private fun checkBudgetAlert(ws: FamilyWorkspaceData, fam: Family, category: String, newMinor: Long) {
        if (!ws.profile.budgetAlertsEnabled) return
        val match = ws.dashboard.budgetUtilization.firstOrNull {
            it.budget.category.equals(category, ignoreCase = true)
        } ?: return
        val limit = match.budget.limitMinor
        if (limit <= 0L) return
        val projectedPct = (((match.spentMinor + newMinor) * 100L) / limit).toInt()
        if (projectedPct >= 80) {
            viewModelScope.launch {
                coreRepo.addNotification(
                    fam.id,
                    fam.memberUids,
                    title = if (projectedPct >= 100) "Budget Exceeded: $category" else "Budget Alert: $category",
                    message = "$category spending has reached $projectedPct% of the monthly limit.",
                    type = "BUDGET_ALERT"
                )
            }
        }
    }

    fun deleteExpense(expenseId: String) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.deleteExpense(fam.id, expenseId)
                .onSuccess { _actionStatus.value = "Expense removed." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun saveBudget(category: String, limitStr: String, currency: String, assignedMember: String?) {
        val fam = activeWorkspace()?.activeFamily ?: return
        val limitMinor = FinanceMath.parseMajorToMinor(limitStr, currency)
        if (limitMinor == null || limitMinor <= 0L) {
            _actionStatus.value = "Enter a valid budget limit."
            return
        }
        viewModelScope.launch {
            coreRepo.saveBudget(
                fam.id, fam.memberUids, category, limitMinor, currency,
                assignedMember, FinanceMath.currentMonthKey()
            ).onSuccess { _actionStatus.value = "Budget saved for $category." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun deleteBudget(budgetId: String) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.deleteBudget(fam.id, budgetId)
        }
    }

    fun addLoan(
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
    ) {
        val fam = activeWorkspace()?.activeFamily ?: return
        val principalMinor = FinanceMath.parseMajorToMinor(principalStr, currency)
        val ratePct = ratePercentStr.toDoubleOrNull()
        val tenure = tenureMonthsStr.toIntOrNull()
        val paid = paidEmisStr.toIntOrNull() ?: 0
        val dueDay = dueDayStr.toIntOrNull() ?: 5
        if (principalMinor == null || principalMinor <= 0L || ratePct == null || tenure == null || tenure <= 0) {
            _actionStatus.value = "Enter valid loan principal, interest rate, and tenure."
            return
        }
        val bps = (ratePct * 100).toLong().coerceIn(0L, 10000L)
        viewModelScope.launch {
            assetsRepo.addLoan(
                fam.id, fam.memberUids, name, lender, loanType, principalMinor,
                bps, tenure, paid, dueDay, interestType, currency, System.currentTimeMillis()
            ).onSuccess { _actionStatus.value = "Loan added with amortization schedule." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun payLoanEmi(loan: LoanRecord) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        viewModelScope.launch {
            assetsRepo.payLoanEmi(fam.id, loan, fam.memberUids, safeActorName(ws), null)
                .onSuccess { _actionStatus.value = "EMI #${loan.paidEmis + 1} recorded for ${loan.name}." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun addCreditCard(
        cardName: String,
        bankName: String,
        lastFourDigits: String,
        limitStr: String,
        outstandingStr: String,
        billingDayStr: String,
        dueDayStr: String,
        minDueStr: String,
        currency: String
    ) {
        val fam = activeWorkspace()?.activeFamily ?: return
        val limitMinor = FinanceMath.parseMajorToMinor(limitStr, currency)
        val outMinor = FinanceMath.parseMajorToMinor(outstandingStr.ifBlank { "0" }, currency) ?: 0L
        val minMinor = FinanceMath.parseMajorToMinor(minDueStr.ifBlank { "0" }, currency) ?: 0L
        if (limitMinor == null || limitMinor <= 0L) {
            _actionStatus.value = "Enter a valid credit limit."
            return
        }
        viewModelScope.launch {
            assetsRepo.addCreditCard(
                fam.id, fam.memberUids, cardName, bankName, lastFourDigits,
                limitMinor, outMinor, billingDayStr.toIntOrNull() ?: 1,
                dueDayStr.toIntOrNull() ?: 15, minMinor, currency
            ).onSuccess { _actionStatus.value = "Credit card added (last 4 digits stored securely)." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun settleCreditCard(card: CreditCardRecord, amountStr: String) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        val payMinor = FinanceMath.parseMajorToMinor(amountStr, card.currency)
        if (payMinor == null || payMinor <= 0L) {
            _actionStatus.value = "Enter a valid settlement amount."
            return
        }
        viewModelScope.launch {
            assetsRepo.settleCreditCardBill(
                fam.id, card, payMinor, fam.memberUids, safeActorName(ws), "Card bill settlement"
            ).onSuccess {
                _actionStatus.value = "Settled ${FinanceMath.formatMoney(payMinor, card.currency)} on ${card.cardName}."
            }.onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun addSavingsGoal(
        name: String,
        category: String,
        targetStr: String,
        currentStr: String,
        monthlyStr: String,
        currency: String,
        monthsToTarget: Int
    ) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        val targetMinor = FinanceMath.parseMajorToMinor(targetStr, currency)
        val currentMinor = FinanceMath.parseMajorToMinor(currentStr.ifBlank { "0" }, currency) ?: 0L
        val monthlyMinor = FinanceMath.parseMajorToMinor(monthlyStr.ifBlank { "0" }, currency) ?: 0L
        if (targetMinor == null || targetMinor <= 0L) {
            _actionStatus.value = "Enter a valid target amount."
            return
        }
        val cal = Calendar.getInstance().apply { add(Calendar.MONTH, monthsToTarget.coerceAtLeast(1)) }
        viewModelScope.launch {
            coreRepo.addSavingsGoal(
                fam.id, fam.memberUids, name, category, targetMinor, currentMinor,
                monthlyMinor, currency, cal.timeInMillis, safeActorName(ws)
            ).onSuccess { _actionStatus.value = "Savings goal '$name' created." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun contributeToGoal(goal: SavingsGoalRecord, amountStr: String) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        val minor = FinanceMath.parseMajorToMinor(amountStr, goal.currency)
        if (minor == null || minor <= 0L) {
            _actionStatus.value = "Enter a valid contribution."
            return
        }
        viewModelScope.launch {
            coreRepo.contributeToGoal(fam.id, goal.id, minor, fam.memberUids, safeActorName(ws), goal.name)
                .onSuccess {
                    _actionStatus.value = "Added contribution to ${goal.name}."
                    val newAmt = goal.currentAmountMinor + minor
                    if (newAmt >= goal.targetAmountMinor) {
                        coreRepo.addNotification(
                            fam.id, fam.memberUids,
                            "Goal Reached: ${goal.name}",
                            "Congratulations! Your family reached 100% of ${goal.name}.",
                            "SAVINGS_MILESTONE"
                        )
                    }
                }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun addBill(
        name: String,
        category: String,
        amountStr: String,
        currency: String,
        daysUntilDue: Int,
        frequency: String,
        reminderDays: Int
    ) {
        val fam = activeWorkspace()?.activeFamily ?: return
        val minor = FinanceMath.parseMajorToMinor(amountStr, currency)
        if (minor == null || minor <= 0L) {
            _actionStatus.value = "Enter a valid bill amount."
            return
        }
        val dueMillis = System.currentTimeMillis() + (daysUntilDue.toLong() * 86_400_000L)
        val status = when {
            daysUntilDue < 0 -> BillStatus.OVERDUE
            daysUntilDue == 0 -> BillStatus.DUE_TODAY
            else -> BillStatus.UPCOMING
        }
        viewModelScope.launch {
            coreRepo.addBill(fam.id, fam.memberUids, name, category, minor, currency, dueMillis, frequency, status, reminderDays)
                .onSuccess { _actionStatus.value = "Bill reminder added." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun markBillPaid(bill: BillRecord) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        viewModelScope.launch {
            coreRepo.markBillPaid(fam.id, bill, fam.memberUids, safeActorName(ws))
                .onSuccess { _actionStatus.value = "Marked ${bill.name} as paid." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun recordStockTrade(
        symbol: String,
        companyName: String,
        exchange: String,
        side: String,
        quantityStr: String,
        priceStr: String,
        currency: String,
        demoData: Boolean
    ) {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        val qty = quantityStr.toLongOrNull()
        val priceMinor = FinanceMath.parseMajorToMinor(priceStr, currency)
        if (qty == null || qty <= 0L || priceMinor == null || priceMinor <= 0L) {
            _actionStatus.value = "Enter valid share quantity and price."
            return
        }
        val existing = ws.investments.firstOrNull {
            it.symbol.equals(symbol.trim(), true) && it.exchange == exchange && it.demoData == demoData
        }
        viewModelScope.launch {
            assetsRepo.recordStockTrade(
                fam.id, fam.memberUids, symbol, companyName, exchange, side, qty, priceMinor, currency, demoData, existing
            ).onSuccess { _actionStatus.value = "Recorded $side $qty $symbol ($exchange)." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun addStockToWatchlist(quote: StockQuote) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch {
            assetsRepo.addToWatchlist(
                fam.id, fam.memberUids, quote.symbol, quote.companyName, quote.exchange,
                quote.latestPriceMinor, quote.changeBps, quote.isDemoData
            ).onSuccess { _actionStatus.value = "Added ${quote.symbol} to watchlist." }
                .onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun removeWatchlistItem(itemId: String) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch { assetsRepo.removeWatchlistItem(fam.id, itemId) }
    }

    fun refreshExchangeRates() {
        val ws = activeWorkspace() ?: return
        val fam = ws.activeFamily ?: return
        viewModelScope.launch {
            _rateSyncStatus.value = "Fetching live rates..."
            val result = exchangeClient.fetchRates(fam.baseCurrency)
            if (result.isLive) {
                val filtered = result.ratesScaled.filterKeys { it in FinanceMath.SUPPORTED_CURRENCIES }
                coreRepo.saveExchangeRatesSnapshot(
                    fam.id, fam.memberUids, result.baseCurrency, filtered, result.provider, result.timestampMillis
                )
                _rateSyncStatus.value = "Updated ${result.timestampMillis.let(FinanceMath::formatTimestamp)} (${result.provider})"
            } else {
                _rateSyncStatus.value = result.errorMessage ?: "Exchange rates unavailable"
            }
        }
    }

    fun markNotificationRead(notifId: String) {
        val fam = activeWorkspace()?.activeFamily ?: return
        viewModelScope.launch { coreRepo.markNotificationRead(fam.id, notifId) }
    }

    fun updateSettings(
        displayName: String,
        preferredCurrency: String,
        themeMode: String,
        notificationsEnabled: Boolean,
        billRemindersEnabled: Boolean,
        budgetAlertsEnabled: Boolean,
        familyName: String?,
        familyLimitStr: String?
    ) {
        val ws = activeWorkspace()
        val fam = ws?.activeFamily
        viewModelScope.launch {
            familyRepo.updateUserPreferences(
                displayName, preferredCurrency, themeMode,
                notificationsEnabled, billRemindersEnabled, budgetAlertsEnabled
            ).onSuccess {
                if (fam != null && ws.myRole.isAdminOrOwner() && !familyName.isNullOrBlank()) {
                    val limitMinor = FinanceMath.parseMajorToMinor(familyLimitStr ?: "0", preferredCurrency) ?: fam.monthlyBudgetLimitMinor
                    familyRepo.updateFamilySettings(fam.id, familyName, preferredCurrency, limitMinor)
                }
                _actionStatus.value = "Settings saved."
            }.onFailure { _actionStatus.value = it.localizedMessage }
        }
    }

    fun buildTransactionsCsv(): String {
        val ws = activeWorkspace() ?: return ""
        val sb = StringBuilder("Date,Type,Title,Category,Member,Amount,Currency,BaseAmount\n")
        ws.unifiedTransactions.forEach { tx ->
            sb.append(
                listOf(
                    FinanceMath.formatDate(tx.dateMillis),
                    tx.type,
                    tx.title,
                    tx.category,
                    tx.memberName,
                    FinanceMath.formatMoney(tx.amountMinor, tx.currency),
                    tx.currency,
                    FinanceMath.formatMoney(tx.convertedMinor, ws.dashboard.baseCurrency)
                ).joinToString(",") { ExportUtils.escapeCsv(it) }
            ).append("\n")
        }
        return sb.toString()
    }

    fun buildFinancialContextSummaryForAi(): String {
        val ws = activeWorkspace() ?: return "No family workspace active yet."
        val fam = ws.activeFamily ?: return "User has not created or joined a family workspace yet."
        val d = ws.dashboard
        val c = d.baseCurrency
        val topCategories = d.expenseByCategory.take(5).joinToString("; ") {
            "${it.first}: ${FinanceMath.formatMoney(it.second, c)}"
        }.ifBlank { "None" }
        val dueBills = ws.bills.filter { it.statusEnum() != BillStatus.PAID }.take(5).joinToString("; ") {
            "${it.name} (${FinanceMath.formatMoney(it.amountMinor, it.currency)}, ${it.statusEnum().label}, due ${FinanceMath.formatDate(it.dueDateMillis)})"
        }.ifBlank { "None" }
        val loansDesc = ws.loans.joinToString("; ") {
            val remEmis = (it.tenureMonths - it.paidEmis).coerceAtLeast(0)
            "${it.name}: outstanding ${FinanceMath.formatMoney(it.outstandingMinor, it.currency)}, $remEmis EMIs left"
        }.ifBlank { "None" }

        return """
            Family: ${fam.name} (Base Currency: $c, Members: ${ws.members.size}, Current User Role: ${ws.myRole.label})
            Total Income (current filter): ${FinanceMath.formatMoney(d.totalIncomeMinor, c)} (Salary: ${FinanceMath.formatMoney(d.monthlySalaryMinor, c)}, Other: ${FinanceMath.formatMoney(d.otherIncomeMinor, c)})
            Total Expenses (current filter): ${FinanceMath.formatMoney(d.totalExpenseMinor, c)}
            Available Balance: ${FinanceMath.formatMoney(d.availableBalanceMinor, c)}
            Savings Percentage: ${d.monthlySavingsPercent}%
            Total Savings Goals Saved: ${FinanceMath.formatMoney(d.totalSavingsMinor, c)} across ${ws.savingsGoals.size} goals
            Active Real Stock Portfolio Value: ${FinanceMath.formatMoney(d.totalInvestmentValueMinor, c)} (Unrealized P&L: ${FinanceMath.formatMoney(d.unrealizedPnlMinor, c)})
            Outstanding Loans: ${FinanceMath.formatMoney(d.totalOutstandingLoansMinor, c)} ($loansDesc)
            Credit Card Outstanding: ${FinanceMath.formatMoney(d.totalCardOutstandingMinor, c)} of ${FinanceMath.formatMoney(d.totalCardLimitMinor, c)} limit
            Net Worth Estimate: ${FinanceMath.formatMoney(d.netWorthMinor, c)}
            Top Expense Categories: $topCategories
            Unpaid Bills: $dueBills
        """.trimIndent()
    }

    private companion object {
        const val TAG = "SmartHomeVM"
    }
}
