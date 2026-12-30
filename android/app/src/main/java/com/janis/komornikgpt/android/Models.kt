package com.janis.komornikgpt.android

import java.math.BigDecimal
import java.time.LocalDateTime

internal data class Group(
    val id: Long,
    val name: String,
    val description: String,
    val currency: String,
    val members: List<Member>,
    val currencies: List<String>,
    val ownerId: Long?,
    val public: Boolean,
    val viewToken: String,
)

internal data class Member(val id: Long, val name: String, val username: String, val email: String)

internal data class Profile(
    val name: String,
    val surname: String,
    val email: String,
    val username: String,
    val requiresPasswordSetup: Boolean = false,
)

internal data class Passkey(val id: Long, val label: String)

internal data class GoogleChallenge(val clientId: String, val nonce: String)

internal data class GroupExpenses(
    val name: String,
    val expenses: List<Expense>,
    val groupId: Long? = null,
)

internal data class Expense(
    val id: Long,
    val description: String,
    val amount: BigDecimal,
    val currency: String,
    val date: LocalDateTime,
    val payer: String,
    val paid: Boolean,
    val payerId: Long,
    val category: String,
    val splits: List<ExpenseShare>,
)

internal data class ExpenseShare(val userId: Long, val name: String, val amount: BigDecimal)

internal data class Settlement(
    val from: String,
    val to: String,
    val amount: BigDecimal,
    val currency: String,
)

internal fun memberBalances(expenses: List<Expense>, user: Long?): Map<String, BigDecimal> =
    expenses
        .filterNot { it.paid }
        .groupBy { it.currency }
        .mapValues { (_, rows) ->
            rows.sumOf { row ->
                val paid = if (row.payerId == user) row.amount else BigDecimal.ZERO
                paid - row.splits.filter { it.userId == user }.sumOf { it.amount }
            }
        }
