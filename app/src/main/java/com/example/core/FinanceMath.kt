package com.example.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AmortizationSummary(
    val emiMinor: Long,
    val totalPayableMinor: Long,
    val totalInterestMinor: Long,
    val interestPaidToDateMinor: Long,
    val remainingInterestMinor: Long,
    val remainingPrincipalMinor: Long,
    val remainingEmis: Int,
    val completionFraction: Float,
    val schedulePreview: List<AmortizationRow>
)

data class AmortizationRow(
    val monthNumber: Int,
    val emiMinor: Long,
    val principalMinor: Long,
    val interestMinor: Long,
    val endingBalanceMinor: Long
)

object FinanceMath {
    val SUPPORTED_CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "AED", "SGD", "JPY", "CAD", "AUD")

    fun currencySymbol(code: String): String = when (code.uppercase(Locale.ROOT)) {
        "INR" -> "₹"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "AED" -> "AED "
        "SGD" -> "S$"
        "JPY" -> "¥"
        "CAD" -> "C$"
        "AUD" -> "A$"
        else -> "$code "
    }

    fun minorDivisor(currencyCode: String): Long =
        if (currencyCode.uppercase(Locale.ROOT) == "JPY") 1L else 100L

    fun parseMajorToMinor(input: String, currencyCode: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            val divisor = BigDecimal(minorDivisor(currencyCode))
            bd.multiply(divisor).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatMoney(amountMinor: Long, currencyCode: String): String {
        val code = currencyCode.uppercase(Locale.ROOT)
        val divisor = BigDecimal(minorDivisor(code))
        val major = BigDecimal(amountMinor).divide(divisor, if (divisor.toInt() == 1) 0 else 2, RoundingMode.HALF_UP)
        return try {
            val locale = if (code == "INR") Locale.Builder().setLanguage("en").setRegion("IN").build() else Locale.US
            val fmt = NumberFormat.getCurrencyInstance(locale)
            fmt.currency = Currency.getInstance(code)
            fmt.maximumFractionDigits = if (divisor.toInt() == 1) 0 else 2
            fmt.minimumFractionDigits = if (divisor.toInt() == 1) 0 else 2
            fmt.format(major)
        } catch (_: Exception) {
            "${currencySymbol(code)}${major.toPlainString()}"
        }
    }

    fun formatCompactMoney(amountMinor: Long, currencyCode: String): String {
        val code = currencyCode.uppercase(Locale.ROOT)
        val divisor = BigDecimal(minorDivisor(code))
        val major = BigDecimal(amountMinor).divide(divisor, 2, RoundingMode.HALF_UP)
        val absMajor = major.abs()
        val sym = currencySymbol(code)
        val sign = if (amountMinor < 0) "-" else ""
        return when {
            code == "INR" && absMajor >= BigDecimal(10_000_000) ->
                "$sign$sym${absMajor.divide(BigDecimal(10_000_000), 2, RoundingMode.HALF_UP).toPlainString()}Cr"
            code == "INR" && absMajor >= BigDecimal(100_000) ->
                "$sign$sym${absMajor.divide(BigDecimal(100_000), 2, RoundingMode.HALF_UP).toPlainString()}L"
            absMajor >= BigDecimal(1_000_000) ->
                "$sign$sym${absMajor.divide(BigDecimal(1_000_000), 2, RoundingMode.HALF_UP).toPlainString()}M"
            absMajor >= BigDecimal(1_000) ->
                "$sign$sym${absMajor.divide(BigDecimal(1_000), 1, RoundingMode.HALF_UP).toPlainString()}K"
            else -> formatMoney(amountMinor, code)
        }
    }

    /**
     * Converts minor units from [fromCurrency] to [toCurrency] using decimal-safe BigDecimal
     * and scaled rate (rateScaled = rate * 1_000_000).
     */
    fun convertMinor(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        rateScaled: Long?
    ): Long {
        val from = fromCurrency.uppercase(Locale.ROOT)
        val to = toCurrency.uppercase(Locale.ROOT)
        if (from == to || amountMinor == 0L) return amountMinor
        val effectiveRateScaled = rateScaled ?: return amountMinor
        if (effectiveRateScaled <= 0L) return amountMinor
        val fromDiv = BigDecimal(minorDivisor(from))
        val toDiv = BigDecimal(minorDivisor(to))
        val rate = BigDecimal(effectiveRateScaled).divide(BigDecimal(1_000_000L), 8, RoundingMode.HALF_UP)
        val majorFrom = BigDecimal(amountMinor).divide(fromDiv, 8, RoundingMode.HALF_UP)
        val majorTo = majorFrom.multiply(rate)
        return majorTo.multiply(toDiv).setScale(0, RoundingMode.HALF_UP)
            .clampToLong()
    }

    private fun BigDecimal.clampToLong(): Long = when {
        this > BigDecimal(Long.MAX_VALUE) -> Long.MAX_VALUE
        this < BigDecimal(Long.MIN_VALUE) -> Long.MIN_VALUE
        else -> toLong()
    }

    /**
     * Calculates exact reducing-balance or flat-rate EMI and amortization schedule using BigDecimal.
     */
    fun calculateLoanAmortization(
        principalMinor: Long,
        annualRateBps: Long,
        tenureMonths: Int,
        paidEmis: Int,
        interestType: String
    ): AmortizationSummary {
        if (principalMinor <= 0L || tenureMonths <= 0) {
            return AmortizationSummary(0L, 0L, 0L, 0L, 0L, 0L, 0, 0f, emptyList())
        }

        val safeTenure = tenureMonths.coerceIn(1, 600)
        val safeRateBps = annualRateBps.coerceIn(0L, 10_000L)
        val p = BigDecimal(principalMinor)
        val annualRate = BigDecimal(safeRateBps).divide(BigDecimal(10_000L), 10, RoundingMode.HALF_UP)
        val monthlyRate = annualRate.divide(BigDecimal(12), 12, RoundingMode.HALF_UP)

        val rows = mutableListOf<AmortizationRow>()
        var balance = p
        var totalInterest = BigDecimal.ZERO
        var paidInterest = BigDecimal.ZERO

        val emiDecimal: BigDecimal = if (interestType.equals("FLAT", ignoreCase = true)) {
            val totalFlatInt = p.multiply(annualRate)
                .multiply(BigDecimal(safeTenure))
                .divide(BigDecimal(12), MathContext.DECIMAL128)
            p.add(totalFlatInt).divide(BigDecimal(safeTenure), 0, RoundingMode.HALF_UP)
        } else if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            p.divide(BigDecimal(safeTenure), 0, RoundingMode.HALF_UP)
        } else {
            val onePlusR = BigDecimal.ONE.add(monthlyRate)
            val powN = onePlusR.pow(safeTenure, MathContext.DECIMAL128)
            val numerator = p.multiply(monthlyRate, MathContext.DECIMAL128).multiply(powN, MathContext.DECIMAL128)
            val denominator = powN.subtract(BigDecimal.ONE)
            if (denominator.compareTo(BigDecimal.ZERO) == 0) {
                p.divide(BigDecimal(safeTenure), 0, RoundingMode.HALF_UP)
            } else {
                numerator.divide(denominator, 0, RoundingMode.HALF_UP)
            }
        }

        val flatMonthlyInterest = if (interestType.equals("FLAT", ignoreCase = true)) {
            p.multiply(annualRate).divide(BigDecimal(12), 0, RoundingMode.HALF_UP)
        } else {
            BigDecimal.ZERO
        }

        val clampedPaid = paidEmis.coerceIn(0, safeTenure)
        for (month in 1..safeTenure) {
            val interestForMonth = if (interestType.equals("FLAT", ignoreCase = true)) {
                flatMonthlyInterest
            } else {
                balance.multiply(monthlyRate).setScale(0, RoundingMode.HALF_UP)
            }
            var principalForMonth = emiDecimal.subtract(interestForMonth).max(BigDecimal.ZERO)
            if (month == safeTenure || principalForMonth > balance) {
                principalForMonth = balance
            }
            val actualEmi = principalForMonth.add(interestForMonth)
            balance = balance.subtract(principalForMonth).max(BigDecimal.ZERO)
            totalInterest = totalInterest.add(interestForMonth)
            if (month <= clampedPaid) {
                paidInterest = paidInterest.add(interestForMonth)
            }
            rows.add(
                AmortizationRow(
                    monthNumber = month,
                    emiMinor = actualEmi.clampToLong(),
                    principalMinor = principalForMonth.clampToLong(),
                    interestMinor = interestForMonth.clampToLong(),
                    endingBalanceMinor = balance.clampToLong()
                )
            )
        }

        val remainingPrincipal = if (clampedPaid == 0) {
            principalMinor
        } else {
            rows[clampedPaid - 1].endingBalanceMinor
        }
        val remainingInterest = totalInterest.subtract(paidInterest).max(BigDecimal.ZERO).clampToLong()
        val totalPayable = p.add(totalInterest).clampToLong()
        val remainingEmis = (safeTenure - clampedPaid).coerceAtLeast(0)
        val progress = clampedPaid.toFloat() / safeTenure.toFloat()

        return AmortizationSummary(
            emiMinor = emiDecimal.clampToLong(),
            totalPayableMinor = totalPayable,
            totalInterestMinor = totalInterest.clampToLong(),
            interestPaidToDateMinor = paidInterest.clampToLong(),
            remainingInterestMinor = remainingInterest,
            remainingPrincipalMinor = remainingPrincipal,
            remainingEmis = remainingEmis,
            completionFraction = progress,
            schedulePreview = rows
        )
    }

    fun currentMonthKey(millis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM, HH:mm", Locale.US)
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(Date(millis))
    }
}
