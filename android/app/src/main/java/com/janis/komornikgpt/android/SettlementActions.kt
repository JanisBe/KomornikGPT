package com.janis.komornikgpt.android

internal class SettlementActions(private val session: MainViewModel) {
    private val api get() = session.api
    private val mutableState get() = session.mutableState
    private fun runRequest(block: suspend () -> Unit) = session.runRequest(action = block)

    fun openSettlement() {
        val current = mutableState.value
        if (current.busy || current.expenses == null) return
        mutableState.value = current.copy(settlementOpen = true, settlements = null, convertedToPln = false)
        loadSettlement(false)
    }

    fun openSettlementFromList(group: Group) = runRequest {
        val details = api.group(group.id)
        val expenses = api.expenses(group.id)
        val settlements = api.settlements(group.id, false)
        mutableState.value = mutableState.value.copy(
            selectedGroup = details, expenses = expenses, settlementOpen = true,
            settlements = settlements, convertedToPln = false,
        )
    }

    fun loadSettlement(recalculate: Boolean) {
        val id = mutableState.value.selectedGroup?.id ?: return
        runRequest {
            val settlements = api.settlements(id, recalculate)
            mutableState.value = mutableState.value.copy(settlements = settlements, convertedToPln = recalculate)
        }
    }

    fun closeSettlement() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(settlementOpen = false, settlements = null, error = null)
    }

    fun settleGroup() {
        val id = mutableState.value.selectedGroup?.id ?: return
        runRequest {
            api.settleGroup(id)
            mutableState.value = mutableState.value.copy(settlementOpen = false, settlements = null)
            session.expense.expenseChanged(id)
        }
    }
}
