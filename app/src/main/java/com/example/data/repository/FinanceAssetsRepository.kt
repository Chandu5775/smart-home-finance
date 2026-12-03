package com.example.data.repository

import com.example.core.FinanceMath
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.CreditCardPaymentRecord
import com.example.data.model.CreditCardRecord
import com.example.data.model.EmiPaymentRecord
import com.example.data.model.InvestmentHoldingRecord
import com.example.data.model.LoanRecord
import com.example.data.model.StockTransactionRecord
import com.example.data.model.WatchlistRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FinanceAssetsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private inline fun <reified T> observeFamilySubcollection(
        familyId: String,
        uid: String,
        subcollection: String
    ): Flow<List<T>> = flow {
        val path = "families/$familyId/$subcollection"
        emitAll(
            db.collection("families").document(familyId).collection(subcollection)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLoans(familyId: String, uid: String): Flow<List<LoanRecord>> =
        observeFamilySubcollection(familyId, uid, "loans")

    fun observeEmiPayments(familyId: String, uid: String): Flow<List<EmiPaymentRecord>> =
        observeFamilySubcollection(familyId, uid, "emiPayments")

    fun observeCreditCards(familyId: String, uid: String): Flow<List<CreditCardRecord>> =
        observeFamilySubcollection(familyId, uid, "creditCards")

    fun observeCreditCardPayments(familyId: String, uid: String): Flow<List<CreditCardPaymentRecord>> =
        observeFamilySubcollection(familyId, uid, "creditCardPayments")

    fun observeInvestments(familyId: String, uid: String): Flow<List<InvestmentHoldingRecord>> =
        observeFamilySubcollection(familyId, uid, "investments")

    fun observeStockTransactions(familyId: String, uid: String): Flow<List<StockTransactionRecord>> =
        observeFamilySubcollection(familyId, uid, "stockTransactions")

    fun observeWatchlist(familyId: String, uid: String): Flow<List<WatchlistRecord>> =
        observeFamilySubcollection(familyId, uid, "watchlists")

    suspend fun addLoan(
        familyId: String,
        memberUids: List<String>,
        name: String,
        lender: String,
        loanType: String,
        principalMinor: Long,
        annualRateBps: Long,
        tenureMonths: Int,
        paidEmis: Int,
        dueDayOfMonth: Int,
        interestType: String,
        currency: String,
        startDateMillis: Long
    ): Result<Unit> {
        var path = "families/$familyId/loans"
        return try {
            val uid = requireUserId()
            require(name.trim().isNotEmpty()) { "Loan name is required." }
            require(principalMinor > 0L) { "Principal must be positive." }
            val amort = FinanceMath.calculateLoanAmortization(
                principalMinor = principalMinor,
                annualRateBps = annualRateBps,
                tenureMonths = tenureMonths,
                paidEmis = paidEmis,
                interestType = interestType
            )
            val ref = db.collection("families").document(familyId).collection("loans").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "name" to name.trim().take(100),
                    "lender" to lender.trim().ifBlank { "Bank" }.take(100),
                    "loanType" to loanType.take(40),
                    "principalMinor" to principalMinor,
                    "outstandingMinor" to amort.remainingPrincipalMinor,
                    "annualRateBps" to annualRateBps.coerceIn(0L, 10000L),
                    "tenureMonths" to tenureMonths.coerceIn(1, 600),
                    "paidEmis" to paidEmis.coerceIn(0, tenureMonths),
                    "emiAmountMinor" to amort.emiMinor.coerceAtLeast(1L),
                    "dueDayOfMonth" to dueDayOfMonth.coerceIn(1, 31),
                    "interestType" to interestType.take(30),
                    "currency" to currency.uppercase(),
                    "startDateMillis" to startDateMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun payLoanEmi(
        familyId: String,
        loan: LoanRecord,
        memberUids: List<String>,
        actorName: String,
        notes: String?
    ): Result<Unit> {
        val path = "families/$familyId/loans/${loan.id}"
        return try {
            val uid = requireUserId()
            if (loan.paidEmis >= loan.tenureMonths || loan.outstandingMinor <= 0L) {
                return Result.failure(IllegalStateException("This loan is already fully paid."))
            }
            val amort = FinanceMath.calculateLoanAmortization(
                principalMinor = loan.principalMinor,
                annualRateBps = loan.annualRateBps,
                tenureMonths = loan.tenureMonths,
                paidEmis = loan.paidEmis,
                interestType = loan.interestType
            )
            val nextRow = amort.schedulePreview.getOrNull(loan.paidEmis)
                ?: return Result.failure(IllegalStateException("No remaining EMI rows."))

            val familyRef = db.collection("families").document(familyId)
            val batch = db.batch()
            batch.update(
                familyRef.collection("loans").document(loan.id),
                mapOf(
                    "paidEmis" to (loan.paidEmis + 1),
                    "outstandingMinor" to nextRow.endingBalanceMinor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val payRef = familyRef.collection("emiPayments").document()
            batch.set(
                payRef,
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "loanId" to loan.id,
                    "loanName" to loan.name.trim().ifBlank { "Loan" }.take(100),
                    "amountMinor" to nextRow.emiMinor.coerceAtLeast(1L),
                    "principalComponentMinor" to nextRow.principalMinor.coerceAtLeast(0L),
                    "interestComponentMinor" to nextRow.interestMinor.coerceAtLeast(0L),
                    "currency" to loan.currency,
                    "paidDateMillis" to System.currentTimeMillis(),
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )
            batch.set(
                familyRef.collection("auditLogs").document(),
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "actorName" to actorName.trim().ifBlank { "Family Member" }.take(80),
                    "action" to "EMI_PAID",
                    "entityType" to "Loan",
                    "summary" to "Paid EMI #${loan.paidEmis + 1} for ${loan.name}",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addCreditCard(
        familyId: String,
        memberUids: List<String>,
        cardName: String,
        bankName: String,
        lastFourDigits: String,
        creditLimitMinor: Long,
        outstandingMinor: Long,
        billingCycleDay: Int,
        dueDay: Int,
        minimumDueMinor: Long,
        currency: String
    ): Result<Unit> {
        var path = "families/$familyId/creditCards"
        return try {
            val uid = requireUserId()
            val digits = lastFourDigits.trim()
            require(digits.matches(Regex("^[0-9]{4}$"))) {
                "Enter strictly the last 4 digits only (never full card numbers)."
            }
            require(creditLimitMinor > 0L) { "Credit limit must be positive." }
            val ref = db.collection("families").document(familyId).collection("creditCards").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "cardName" to cardName.trim().ifBlank { "Credit Card" }.take(80),
                    "bankName" to bankName.trim().ifBlank { "Bank" }.take(80),
                    "lastFourDigits" to digits,
                    "creditLimitMinor" to creditLimitMinor,
                    "outstandingMinor" to outstandingMinor.coerceAtLeast(0L),
                    "billingCycleDay" to billingCycleDay.coerceIn(1, 31),
                    "dueDay" to dueDay.coerceIn(1, 31),
                    "minimumDueMinor" to minimumDueMinor.coerceAtLeast(0L),
                    "currency" to currency.uppercase(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Credit card settlement rule: reduces credit card liability without creating a duplicate expense.
     */
    suspend fun settleCreditCardBill(
        familyId: String,
        card: CreditCardRecord,
        paymentAmountMinor: Long,
        memberUids: List<String>,
        actorName: String,
        notes: String?
    ): Result<Unit> {
        val path = "families/$familyId/creditCards/${card.id}"
        return try {
            val uid = requireUserId()
            require(paymentAmountMinor > 0L) { "Payment amount must be positive." }
            val newOutstanding = (card.outstandingMinor - paymentAmountMinor).coerceAtLeast(0L)
            val newMinDue = if (newOutstanding == 0L) 0L else minOf(card.minimumDueMinor, newOutstanding)

            val familyRef = db.collection("families").document(familyId)
            val batch = db.batch()
            batch.update(
                familyRef.collection("creditCards").document(card.id),
                mapOf(
                    "outstandingMinor" to newOutstanding,
                    "minimumDueMinor" to newMinDue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                familyRef.collection("creditCardPayments").document(),
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "cardId" to card.id,
                    "cardName" to card.cardName.take(80),
                    "amountMinor" to paymentAmountMinor,
                    "currency" to card.currency,
                    "paidDateMillis" to System.currentTimeMillis(),
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )
            batch.set(
                familyRef.collection("auditLogs").document(),
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "actorName" to actorName.trim().ifBlank { "Family Member" }.take(80),
                    "action" to "CARD_SETTLEMENT",
                    "entityType" to "CreditCard",
                    "summary" to "Settled ${card.cardName} (•••• ${card.lastFourDigits})",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordStockTrade(
        familyId: String,
        memberUids: List<String>,
        symbol: String,
        companyName: String,
        exchange: String,
        side: String,
        quantity: Long,
        priceMinor: Long,
        currency: String,
        demoData: Boolean,
        existingHolding: InvestmentHoldingRecord?
    ): Result<Unit> {
        var path = "families/$familyId/stockTransactions"
        return try {
            val uid = requireUserId()
            val cleanSymbol = symbol.trim().uppercase().take(24)
            require(cleanSymbol.isNotEmpty()) { "Stock symbol is required." }
            require(quantity > 0L) { "Quantity must be positive." }
            require(priceMinor > 0L) { "Price must be positive." }

            // Strictly forbid mixing demo and real holdings
            if (existingHolding != null && existingHolding.demoData != demoData) {
                return Result.failure(
                    IllegalStateException("Cannot mix demo trades with real portfolio holdings for $cleanSymbol.")
                )
            }

            val familyRef = db.collection("families").document(familyId)
            val batch = db.batch()
            val now = System.currentTimeMillis()
            var realizedPnlMinor = 0L

            if (side == "BUY") {
                if (existingHolding == null) {
                    val holdRef = familyRef.collection("investments").document()
                    batch.set(
                        holdRef,
                        mapOf(
                            "familyId" to familyId,
                            "userId" to uid,
                            "memberUids" to memberUids,
                            "symbol" to cleanSymbol,
                            "companyName" to companyName.trim().ifBlank { cleanSymbol }.take(120),
                            "exchange" to exchange,
                            "quantity" to quantity,
                            "avgBuyPriceMinor" to priceMinor,
                            "latestPriceMinor" to priceMinor,
                            "currency" to currency.uppercase(),
                            "priceTimestampMillis" to now,
                            "demoData" to demoData,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val totalCost = (existingHolding.quantity * existingHolding.avgBuyPriceMinor) + (quantity * priceMinor)
                    val newQty = existingHolding.quantity + quantity
                    val newAvg = if (newQty > 0) totalCost / newQty else priceMinor
                    batch.update(
                        familyRef.collection("investments").document(existingHolding.id),
                        mapOf(
                            "quantity" to newQty,
                            "avgBuyPriceMinor" to newAvg,
                            "latestPriceMinor" to priceMinor,
                            "priceTimestampMillis" to now,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                if (existingHolding == null || existingHolding.quantity < quantity) {
                    return Result.failure(IllegalArgumentException("Insufficient shares to sell $quantity of $cleanSymbol."))
                }
                realizedPnlMinor = (priceMinor - existingHolding.avgBuyPriceMinor) * quantity
                val remainingQty = existingHolding.quantity - quantity
                batch.update(
                    familyRef.collection("investments").document(existingHolding.id),
                    mapOf(
                        "quantity" to remainingQty,
                        "latestPriceMinor" to priceMinor,
                        "priceTimestampMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val txRef = familyRef.collection("stockTransactions").document()
            path = txRef.path
            batch.set(
                txRef,
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "symbol" to cleanSymbol,
                    "exchange" to exchange,
                    "side" to side,
                    "quantity" to quantity,
                    "priceMinor" to priceMinor,
                    "currency" to currency.uppercase(),
                    "realizedPnlMinor" to realizedPnlMinor,
                    "txDateMillis" to now,
                    "demoData" to demoData,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addToWatchlist(
        familyId: String,
        memberUids: List<String>,
        symbol: String,
        companyName: String,
        exchange: String,
        latestPriceMinor: Long,
        changeBps: Long,
        demoData: Boolean
    ): Result<Unit> {
        var path = "families/$familyId/watchlists"
        return try {
            val uid = requireUserId()
            val ref = db.collection("families").document(familyId).collection("watchlists").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "symbol" to symbol.trim().uppercase().take(24),
                    "companyName" to companyName.trim().ifBlank { symbol }.take(120),
                    "exchange" to exchange,
                    "latestPriceMinor" to latestPriceMinor.coerceAtLeast(0L),
                    "changeBps" to changeBps,
                    "priceTimestampMillis" to System.currentTimeMillis(),
                    "demoData" to demoData,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeWatchlistItem(familyId: String, itemId: String): Result<Unit> {
        val path = "families/$familyId/watchlists/$itemId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
