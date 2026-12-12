package com.janis.komornikgpt.android

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseSplitTest {
    @Test
    fun keepsRoundingDifferenceOnFirstMember() {
        assertEquals(
            listOf(BigDecimal("3.34"), BigDecimal("3.33"), BigDecimal("3.33")),
            distribute(BigDecimal("10.00"), 3),
        )
    }

    @Test
    fun splitsAFewCentsWithoutNegativeShares() {
        val total = BigDecimal("0.02")
        val shares = distribute(total, 4)
        assertTrue(shares.all { it.signum() >= 0 })
        assertEquals(total, shares.reduce(BigDecimal::add))
    }
}
