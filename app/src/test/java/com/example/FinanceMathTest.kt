package com.example

import com.example.core.FinanceMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceMathTest {

    @Test
    fun parseMajorToMinor_handlesDecimalsAndZeroDecimalCurrencies() {
        assertEquals(123450L, FinanceMath.parseMajorToMinor("1234.50", "INR"))
        assertEquals(10000L, FinanceMath.parseMajorToMinor("100", "USD"))
        assertEquals(500L, FinanceMath.parseMajorToMinor("500", "JPY"))
    }

    @Test
    fun convertMinor_convertsAcrossZeroAndTwoDecimalCurrencies() {
        // 1 USD = 85.000000 INR -> rateScaled = 85_000_000
        val inrMinor = FinanceMath.convertMinor(
            amountMinor = 1000L, // $10.00
            fromCurrency = "USD",
            toCurrency = "INR",
            rateScaled = 85_000_000L
        )
        assertEquals(85000L, inrMinor) // ₹850.00

        // 1 USD = 150.000000 JPY -> rateScaled = 150_000_000
        val jpyMinor = FinanceMath.convertMinor(
            amountMinor = 1000L, // $10.00
            fromCurrency = "USD",
            toCurrency = "JPY",
            rateScaled = 150_000_000L
        )
        assertEquals(1500L, jpyMinor) // ¥1500
    }

    @Test
    fun calculateLoanAmortization_reducingAndFlatSchedulesAreConsistent() {
        val reducing = FinanceMath.calculateLoanAmortization(
            principalMinor = 10_000_000L, // ₹100,000
            annualRateBps = 1200L,        // 12% p.a.
            tenureMonths = 12,
            paidEmis = 3,
            interestType = "REDUCING"
        )
        assertEquals(9, reducing.remainingEmis)
        assertEquals(12, reducing.schedulePreview.size)
        assertEquals(0L, reducing.schedulePreview.last().endingBalanceMinor)
        assertTrue(reducing.remainingPrincipalMinor in 7_000_000L..8_000_000L)
        assertTrue(reducing.totalPayableMinor > 10_000_000L)

        val flat = FinanceMath.calculateLoanAmortization(
            principalMinor = 10_000_000L,
            annualRateBps = 1200L,
            tenureMonths = 12,
            paidEmis = 6,
            interestType = "FLAT"
        )
        assertEquals(6, flat.remainingEmis)
        assertEquals(1_200_000L, flat.totalInterestMinor)
        assertEquals(0L, flat.schedulePreview.last().endingBalanceMinor)
    }
}
