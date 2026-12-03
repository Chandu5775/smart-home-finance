package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class FamilyRole(val label: String) {
    OWNER("Family Owner"),
    ADMIN("Administrator"),
    MEMBER("Member"),
    READ_ONLY("Read-only Member");

    fun canWrite(): Boolean = this == OWNER || this == ADMIN || this == MEMBER
    fun isAdminOrOwner(): Boolean = this == OWNER || this == ADMIN

    companion object {
        fun fromRaw(raw: String?): FamilyRole =
            entries.firstOrNull { it.name == raw } ?: READ_ONLY
    }
}

enum class BillStatus(val label: String) {
    UPCOMING("Upcoming"),
    DUE_TODAY("Due Today"),
    PAID("Paid"),
    OVERDUE("Overdue");

    companion object {
        fun fromRaw(raw: String?): BillStatus =
            entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

object FinanceCategories {
    val INCOME_CATEGORIES = listOf(
        "Monthly salary",
        "Additional income",
        "Freelance income",
        "Business income",
        "Rental income",
        "Interest income",
        "Other income"
    )

    val EXPENSE_CATEGORIES = listOf(
        "Groceries",
        "Vegetables and food",
        "Shopping",
        "Electricity",
        "Water",
        "Internet",
        "Mobile recharge",
        "Transport",
        "Fuel",
        "Medical",
        "Education",
        "Rent",
        "Entertainment",
        "Insurance",
        "Travel",
        "Other expenses"
    )

    val LOAN_TYPES = listOf(
        "Home loan",
        "Personal loan",
        "Vehicle loan",
        "Education loan",
        "Business loan",
        "Other loan"
    )

    val SAVINGS_CATEGORIES = listOf(
        "Emergency fund",
        "Children's education",
        "Family savings",
        "Home purchase",
        "Vehicle purchase",
        "Vacation",
        "Medical emergency fund",
        "Retirement savings",
        "Custom goal"
    )

    val BILL_CATEGORIES = listOf(
        "Electricity",
        "Water",
        "Internet",
        "Mobile",
        "School fees",
        "Rent",
        "Insurance",
        "Loan EMI",
        "Credit card",
        "Subscription",
        "Other recurring bill"
    )

    val FREQUENCIES = listOf("ONE_TIME", "WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val preferredCurrency: String = "INR",
    val themeMode: String = "SYSTEM",
    val activeFamilyId: String? = null,
    val notificationsEnabled: Boolean = true,
    val billRemindersEnabled: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Family(
    @DocumentId val id: String = "",
    val name: String = "",
    val ownerId: String = "",
    val baseCurrency: String = "INR",
    val memberUids: List<String> = emptyList(),
    val monthlyBudgetLimitMinor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val familyId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = FamilyRole.MEMBER.name,
    val inviteCode: String? = null,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): FamilyRole = FamilyRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class FamilyInvitation(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val createdByUid: String = "",
    val assignedRole: String = FamilyRole.MEMBER.name,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IncomeRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberName: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val amountMinor: Long = 0L,
    val currency: String = "INR",
    val category: String = "Monthly salary",
    val dateMillis: Long = 0L,
    val recurring: Boolean = false,
    val frequency: String = "MONTHLY",
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberName: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val amountMinor: Long = 0L,
    val currency: String = "INR",
    val category: String = "Groceries",
    val dateMillis: Long = 0L,
    val recurring: Boolean = false,
    val frequency: String = "ONE_TIME",
    val creditCardId: String? = null,
    val receiptUri: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BudgetRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val category: String = "TOTAL",
    val limitMinor: Long = 0L,
    val currency: String = "INR",
    val assignedMemberName: String? = null,
    val monthKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoanRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val lender: String = "",
    val loanType: String = "Home loan",
    val principalMinor: Long = 0L,
    val outstandingMinor: Long = 0L,
    val annualRateBps: Long = 0L,
    val tenureMonths: Int = 12,
    val paidEmis: Int = 0,
    val emiAmountMinor: Long = 0L,
    val dueDayOfMonth: Int = 5,
    val interestType: String = "REDUCING",
    val currency: String = "INR",
    val startDateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmiPaymentRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val loanId: String = "",
    val loanName: String = "",
    val amountMinor: Long = 0L,
    val principalComponentMinor: Long = 0L,
    val interestComponentMinor: Long = 0L,
    val currency: String = "INR",
    val paidDateMillis: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreditCardRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val cardName: String = "",
    val bankName: String = "",
    val lastFourDigits: String = "0000",
    val creditLimitMinor: Long = 0L,
    val outstandingMinor: Long = 0L,
    val billingCycleDay: Int = 1,
    val dueDay: Int = 15,
    val minimumDueMinor: Long = 0L,
    val currency: String = "INR",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreditCardPaymentRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val cardId: String = "",
    val cardName: String = "",
    val amountMinor: Long = 0L,
    val currency: String = "INR",
    val paidDateMillis: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavingsGoalRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val category: String = "Emergency fund",
    val targetAmountMinor: Long = 0L,
    val currentAmountMinor: Long = 0L,
    val monthlyContributionMinor: Long = 0L,
    val currency: String = "INR",
    val targetDateMillis: Long = 0L,
    val ownerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BillRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val category: String = "Electricity",
    val amountMinor: Long = 0L,
    val currency: String = "INR",
    val dueDateMillis: Long = 0L,
    val frequency: String = "MONTHLY",
    val status: String = BillStatus.UPCOMING.name,
    val reminderDaysBefore: Int = 3,
    val lastPaidMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): BillStatus = BillStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class InvestmentHoldingRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val symbol: String = "",
    val companyName: String = "",
    val exchange: String = "NSE",
    val quantity: Long = 0L,
    val avgBuyPriceMinor: Long = 0L,
    val latestPriceMinor: Long = 0L,
    val currency: String = "INR",
    val priceTimestampMillis: Long = 0L,
    val demoData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockTransactionRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val symbol: String = "",
    val exchange: String = "NSE",
    val side: String = "BUY",
    val quantity: Long = 0L,
    val priceMinor: Long = 0L,
    val currency: String = "INR",
    val realizedPnlMinor: Long = 0L,
    val txDateMillis: Long = 0L,
    val demoData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchlistRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val symbol: String = "",
    val companyName: String = "",
    val exchange: String = "NSE",
    val latestPriceMinor: Long = 0L,
    val changeBps: Long = 0L,
    val priceTimestampMillis: Long = 0L,
    val demoData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExchangeRateRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val baseCurrency: String = "USD",
    val targetCurrency: String = "INR",
    val rateScaled: Long = 1_000_000L,
    val provider: String = "",
    val rateTimestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val message: String = "",
    val type: String = "INFO",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogRecord(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorName: String = "",
    val action: String = "",
    val entityType: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
