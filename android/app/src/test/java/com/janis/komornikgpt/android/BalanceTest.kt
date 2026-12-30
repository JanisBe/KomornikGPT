package com.janis.komornikgpt.android

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class BalanceTest {
    @Test
    fun unpaidBalancesKeepCurrenciesAndExcludeSettledExpenses() {
        val expense =
            Expense(
                1,
                "Pizza",
                "10.25".toBigDecimal(),
                "PLN",
                LocalDateTime.parse("2026-01-03T15:00"),
                "Jan",
                false,
                1,
                "FOOD_OTHER",
                listOf(
                    ExpenseShare(2, "Ala", "5.00".toBigDecimal()),
                    ExpenseShare(1, "Jan", "5.25".toBigDecimal()),
                ),
            )
        val rows =
            listOf(
                expense,
                expense.copy(id = 2, currency = "EUR", payerId = 2),
                expense.copy(id = 3, paid = true),
            )
        assertEquals(
            mapOf("PLN" to "5.00".toBigDecimal(), "EUR" to "-5.25".toBigDecimal()),
            memberBalances(rows, 1),
        )
        assertEquals(
            mapOf("PLN" to "-5.00".toBigDecimal(), "EUR" to "5.25".toBigDecimal()),
            memberBalances(rows, 2),
        )
    }
}
