package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AuditLogRecord
import com.example.data.model.BillRecord
import com.example.data.model.BillStatus
import com.example.data.model.BudgetRecord
import com.example.data.model.ExchangeRateRecord
import com.example.data.model.ExpenseRecord
import com.example.data.model.IncomeRecord
import com.example.data.model.NotificationRecord
import com.example.data.model.SavingsGoalRecord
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

class FinanceCoreRepository(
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

    fun observeIncomes(familyId: String, uid: String): Flow<List<IncomeRecord>> =
        observeFamilySubcollection(familyId, uid, "incomes")

    fun observeExpenses(familyId: String, uid: String): Flow<List<ExpenseRecord>> =
        observeFamilySubcollection(familyId, uid, "expenses")

    fun observeBudgets(familyId: String, uid: String): Flow<List<BudgetRecord>> =
        observeFamilySubcollection(familyId, uid, "budgets")

    fun observeSavingsGoals(familyId: String, uid: String): Flow<List<SavingsGoalRecord>> =
        observeFamilySubcollection(familyId, uid, "savingsGoals")

    fun observeBills(familyId: String, uid: String): Flow<List<BillRecord>> =
        observeFamilySubcollection(familyId, uid, "bills")

    fun observeExchangeRates(familyId: String, uid: String): Flow<List<ExchangeRateRecord>> =
        observeFamilySubcollection(familyId, uid, "exchangeRates")

    fun observeNotifications(familyId: String, uid: String): Flow<List<NotificationRecord>> =
        observeFamilySubcollection(familyId, uid, "notifications")

    fun observeAuditLogs(familyId: String, uid: String): Flow<List<AuditLogRecord>> =
        observeFamilySubcollection(familyId, uid, "auditLogs")

    private fun auditPayload(
        familyId: String,
        uid: String,
        memberUids: List<String>,
        actorName: String,
        action: String,
        entityType: String,
        summary: String
    ): Map<String, Any> = mapOf(
        "familyId" to familyId,
        "userId" to uid,
        "memberUids" to memberUids,
        "actorName" to actorName.trim().ifBlank { "Family Member" }.take(80),
        "action" to action.trim().ifBlank { "EVENT" }.take(40),
        "entityType" to entityType.trim().ifBlank { "Record" }.take(50),
        "summary" to summary.trim().ifBlank { "Updated record" }.take(300),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun addIncome(
        familyId: String,
        memberUids: List<String>,
        memberName: String,
        title: String,
        amountMinor: Long,
        currency: String,
        category: String,
        dateMillis: Long,
        recurring: Boolean,
        frequency: String,
        notes: String?
    ): Result<Unit> {
        var path = "families/$familyId/incomes"
        return try {
            val uid = requireUserId()
            require(title.trim().isNotEmpty()) { "Title is required." }
            require(amountMinor > 0L) { "Amount must be greater than zero." }
            val ref = db.collection("families").document(familyId).collection("incomes").document()
            path = ref.path
            val auditRef = db.collection("families").document(familyId).collection("auditLogs").document()
            val safeMember = memberName.trim().ifBlank { "Family Member" }.take(80)
            val payload = mapOf(
                "familyId" to familyId,
                "userId" to uid,
                "memberName" to safeMember,
                "memberUids" to memberUids,
                "title" to title.trim().take(120),
                "amountMinor" to amountMinor,
                "currency" to currency.uppercase(),
                "category" to category.take(50),
                "dateMillis" to dateMillis,
                "recurring" to recurring,
                "frequency" to frequency.take(30),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            val batch = db.batch()
            batch.set(ref, payload)
            batch.set(
                auditRef,
                auditPayload(familyId, uid, memberUids, memberName, "CREATE", "Income", "Added income: $title ($currency)")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteIncome(familyId: String, incomeId: String): Result<Unit> {
        val path = "families/$familyId/incomes/$incomeId"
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

    suspend fun addExpense(
        familyId: String,
        memberUids: List<String>,
        memberName: String,
        title: String,
        amountMinor: Long,
        currency: String,
        category: String,
        dateMillis: Long,
        recurring: Boolean,
        frequency: String,
        creditCardId: String?,
        receiptUri: String?,
        notes: String?
    ): Result<Unit> {
        var path = "families/$familyId/expenses"
        return try {
            val uid = requireUserId()
            require(title.trim().isNotEmpty()) { "Expense title is required." }
            require(amountMinor > 0L) { "Amount must be greater than zero." }
            val familyRef = db.collection("families").document(familyId)
            val ref = familyRef.collection("expenses").document()
            path = ref.path
            val auditRef = familyRef.collection("auditLogs").document()

            val safeMember = memberName.trim().ifBlank { "Family Member" }.take(80)
            val payload = mapOf(
                "familyId" to familyId,
                "userId" to uid,
                "memberName" to safeMember,
                "memberUids" to memberUids,
                "title" to title.trim().take(120),
                "amountMinor" to amountMinor,
                "currency" to currency.uppercase(),
                "category" to category.take(50),
                "dateMillis" to dateMillis,
                "recurring" to recurring,
                "frequency" to frequency.take(30),
                "creditCardId" to creditCardId?.takeIf { it.isNotBlank() }?.take(128),
                "receiptUri" to receiptUri?.takeIf { it.isNotBlank() }?.take(500),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(ref, payload)
            // Credit card accounting rule: card purchase counts as expense AND increases card liability
            if (!creditCardId.isNullOrBlank()) {
                val cardRef = familyRef.collection("creditCards").document(creditCardId)
                batch.update(
                    cardRef,
                    mapOf(
                        "outstandingMinor" to FieldValue.increment(amountMinor),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                auditRef,
                auditPayload(familyId, uid, memberUids, memberName, "CREATE", "Expense", "Logged expense: $title ($category)")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        familyId: String,
        expenseId: String,
        title: String,
        amountMinor: Long,
        currency: String,
        category: String,
        notes: String?
    ): Result<Unit> {
        val path = "families/$familyId/expenses/$expenseId"
        return try {
            requireUserId()
            require(title.trim().isNotEmpty()) { "Title is required." }
            require(amountMinor > 0L) { "Amount must be positive." }
            val updates = mapOf(
                "title" to title.trim().take(120),
                "amountMinor" to amountMinor,
                "currency" to currency.uppercase(),
                "category" to category.take(50),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(familyId: String, expenseId: String): Result<Unit> {
        val path = "families/$familyId/expenses/$expenseId"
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

    suspend fun saveBudget(
        familyId: String,
        memberUids: List<String>,
        category: String,
        limitMinor: Long,
        currency: String,
        assignedMemberName: String?,
        monthKey: String
    ): Result<Unit> {
        var path = "families/$familyId/budgets"
        return try {
            val uid = requireUserId()
            require(limitMinor > 0L) { "Budget limit must be positive." }
            val ref = db.collection("families").document(familyId).collection("budgets").document()
            path = ref.path
            val payload = mapOf(
                "familyId" to familyId,
                "userId" to uid,
                "memberUids" to memberUids,
                "category" to category.take(50),
                "limitMinor" to limitMinor,
                "currency" to currency.uppercase(),
                "assignedMemberName" to assignedMemberName?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "monthKey" to monthKey.take(10),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(familyId: String, budgetId: String): Result<Unit> {
        val path = "families/$familyId/budgets/$budgetId"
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

    suspend fun addSavingsGoal(
        familyId: String,
        memberUids: List<String>,
        name: String,
        category: String,
        targetAmountMinor: Long,
        currentAmountMinor: Long,
        monthlyContributionMinor: Long,
        currency: String,
        targetDateMillis: Long,
        ownerName: String
    ): Result<Unit> {
        var path = "families/$familyId/savingsGoals"
        return try {
            val uid = requireUserId()
            require(name.trim().isNotEmpty()) { "Goal name is required." }
            require(targetAmountMinor > 0L) { "Target amount must be positive." }
            val ref = db.collection("families").document(familyId).collection("savingsGoals").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "name" to name.trim().take(100),
                    "category" to category.take(50),
                    "targetAmountMinor" to targetAmountMinor,
                    "currentAmountMinor" to currentAmountMinor.coerceAtLeast(0L),
                    "monthlyContributionMinor" to monthlyContributionMinor.coerceAtLeast(0L),
                    "currency" to currency.uppercase(),
                    "targetDateMillis" to targetDateMillis,
                    "ownerName" to ownerName.trim().ifBlank { "Family Member" }.take(80),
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

    suspend fun contributeToGoal(
        familyId: String,
        goalId: String,
        amountMinor: Long,
        memberUids: List<String>,
        actorName: String,
        goalName: String
    ): Result<Unit> {
        val path = "families/$familyId/savingsGoals/$goalId"
        return try {
            val uid = requireUserId()
            require(amountMinor > 0L) { "Contribution must be positive." }
            val familyRef = db.collection("families").document(familyId)
            val batch = db.batch()
            batch.update(
                familyRef.collection("savingsGoals").document(goalId),
                mapOf(
                    "currentAmountMinor" to FieldValue.increment(amountMinor),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                familyRef.collection("auditLogs").document(),
                auditPayload(familyId, uid, memberUids, actorName, "CONTRIBUTE", "SavingsGoal", "Added contribution to $goalName")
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

    suspend fun addBill(
        familyId: String,
        memberUids: List<String>,
        name: String,
        category: String,
        amountMinor: Long,
        currency: String,
        dueDateMillis: Long,
        frequency: String,
        status: BillStatus,
        reminderDaysBefore: Int
    ): Result<Unit> {
        var path = "families/$familyId/bills"
        return try {
            val uid = requireUserId()
            require(name.trim().isNotEmpty()) { "Bill name is required." }
            require(amountMinor > 0L) { "Bill amount must be positive." }
            val ref = db.collection("families").document(familyId).collection("bills").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "name" to name.trim().take(100),
                    "category" to category.take(50),
                    "amountMinor" to amountMinor,
                    "currency" to currency.uppercase(),
                    "dueDateMillis" to dueDateMillis,
                    "frequency" to frequency.take(30),
                    "status" to status.name,
                    "reminderDaysBefore" to reminderDaysBefore.coerceIn(0, 30),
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

    suspend fun markBillPaid(
        familyId: String,
        bill: BillRecord,
        memberUids: List<String>,
        actorName: String
    ): Result<Unit> {
        val path = "families/$familyId/bills/${bill.id}"
        return try {
            val uid = requireUserId()
            val familyRef = db.collection("families").document(familyId)
            val now = System.currentTimeMillis()
            val batch = db.batch()
            batch.update(
                familyRef.collection("bills").document(bill.id),
                mapOf(
                    "status" to BillStatus.PAID.name,
                    "lastPaidMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                familyRef.collection("auditLogs").document(),
                auditPayload(familyId, uid, memberUids, actorName, "PAID", "Bill", "Marked bill '${bill.name}' as paid")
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

    suspend fun saveExchangeRatesSnapshot(
        familyId: String,
        memberUids: List<String>,
        baseCurrency: String,
        ratesScaled: Map<String, Long>,
        provider: String,
        timestampMillis: Long
    ): Result<Unit> {
        val path = "families/$familyId/exchangeRates"
        return try {
            val uid = requireUserId()
            val col = db.collection("families").document(familyId).collection("exchangeRates")
            val existingIds = col.get().await().documents.map { it.id }.toSet()
            val batch = db.batch()
            ratesScaled.entries.take(15).forEach { (target, rateScaled) ->
                val docId = "${baseCurrency.uppercase()}_${target.uppercase()}"
                val docRef = col.document(docId)
                if (docId in existingIds) {
                    batch.update(
                        docRef,
                        mapOf(
                            "rateScaled" to rateScaled.coerceAtLeast(1L),
                            "provider" to provider.trim().ifBlank { "FX Feed" }.take(80),
                            "rateTimestampMillis" to timestampMillis,
                            "memberUids" to memberUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        docRef,
                        mapOf(
                            "familyId" to familyId,
                            "userId" to uid,
                            "memberUids" to memberUids,
                            "baseCurrency" to baseCurrency.uppercase(),
                            "targetCurrency" to target.uppercase(),
                            "rateScaled" to rateScaled.coerceAtLeast(1L),
                            "provider" to provider.trim().ifBlank { "FX Feed" }.take(80),
                            "rateTimestampMillis" to timestampMillis,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addNotification(
        familyId: String,
        memberUids: List<String>,
        title: String,
        message: String,
        type: String
    ): Result<Unit> {
        var path = "families/$familyId/notifications"
        return try {
            val uid = requireUserId()
            val ref = db.collection("families").document(familyId).collection("notifications").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to memberUids,
                    "title" to title.take(120),
                    "message" to message.take(400),
                    "type" to type.take(40),
                    "readFlag" to false,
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

    suspend fun markNotificationRead(familyId: String, notifId: String): Result<Unit> {
        val path = "families/$familyId/notifications/$notifId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
