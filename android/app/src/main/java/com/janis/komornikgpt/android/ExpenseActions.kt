package com.janis.komornikgpt.android

import androidx.core.content.edit

internal class ExpenseActions(private val session: MainViewModel) {
    private val api get() = session.api
    private val mutableState get() = session.mutableState
    private fun runRequest(block: suspend () -> Unit) = session.runRequest(action = block)

    fun openExpenseForm(expense: Expense?) {
        val current = mutableState.value
        if (current.busy || current.expenses == null) return
        mutableState.value =
            current.copy(quickEntry = "", expenseFormOpen = true, editedExpense = expense, error = null)
    }

    fun openRecent(group: Group, id: Long) = runRequest {
        val details = api.group(group.id)
        val expenses = api.expenses(group.id)
        val selected = expenses.find { it.id == id }
        mutableState.value = mutableState.value.copy(
            selectedGroup = details, expenses = expenses,
            quickEntry = "", expenseFormOpen = selected != null, editedExpense = selected
        )
    }

    fun startExpenseInGroup(group: Group) = startQuickEntry(group, "")

    fun startQuickEntry(group: Group, input: String) = runRequest {
        val details = api.group(group.id)
        val expenses = api.expenses(group.id)
        mutableState.value = mutableState.value.copy(
            selectedGroup = details, expenses = expenses, quickEntry = input, accountPage = null,
            settlementOpen = false, settlements = null, expenseFormOpen = true, editedExpense = null,
        )
    }

    fun closeExpenseForm() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(expenseFormOpen = false, editedExpense = null, error = null)
    }

    fun saveExpense(draft: ExpenseDraft, duplicate: Boolean) {
        val current = mutableState.value
        val group = current.selectedGroup ?: return
        runRequest {
            val id = current.editedExpense?.id.takeUnless { duplicate }
            api.saveExpense(id, group.id, draft)
            val recent = "recent-${current.userId}"
            val categories =
                (listOf(draft.category) + session.preferences.getString(recent, "").orEmpty().split(",")).distinct()
                    .take(3)
            session.preferences.edit {
                putString(recent, categories.joinToString(","))
                remove("draft-${current.userId}-${group.id}-$id")
            }
            expenseChanged(group.id)
        }
    }

    fun deleteExpense() {
        val current = mutableState.value
        val group = current.selectedGroup ?: return
        val expense = current.editedExpense ?: return
        runRequest {
            api.deleteExpense(expense.id)
            expenseChanged(group.id)
        }
    }

    suspend fun expenseChanged(groupId: Long) {
        mutableState.value = mutableState.value.copy(expenseFormOpen = false, editedExpense = null, expenses = null)
        val expenses = api.expenses(groupId)
        if (mutableState.value.selectedGroup?.id == groupId) {
            mutableState.value = mutableState.value.copy(expenses = expenses)
        }
    }
}
