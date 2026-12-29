package com.janis.komornikgpt.android

internal class GroupActions(private val session: MainViewModel) {
    private val api get() = session.api
    private val mutableState get() = session.mutableState
    private fun runRequest(block: suspend () -> Unit) = session.runRequest(action = block)

    fun openGroup(group: Group) {
        if (mutableState.value.busy) return
        mutableState.value = mutableState.value.copy(selectedGroup = group, expenses = null)
        reloadGroup()
    }

    fun openGroupForm() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(groupFormOpen = true, availableMembers = null)
        loadMembers()
    }

    fun editGroupFromList(group: Group) = runRequest {
        val details = api.group(group.id)
        val expenses = api.expenses(group.id)
        val members = api.members()
        mutableState.value = mutableState.value.copy(
            selectedGroup = details, expenses = expenses, groupFormOpen = true, availableMembers = members,
        )
    }

    fun loadMembers() = runRequest {
        mutableState.value = mutableState.value.copy(availableMembers = api.members())
    }

    fun closeGroupForm() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(groupFormOpen = false, availableMembers = null, error = null)
    }

    fun saveGroup(draft: GroupDraft) = runRequest {
        val current = mutableState.value
        val group = current.selectedGroup
        if (group != null) {
            val retained = draft.members.map { it.id }.toSet()
            for (member in group.members.filter { it.id != group.ownerId && it.id !in retained }) {
                if (!api.canRemoveMember(group.id, member.id)) {
                    session.showError(
                        group.id,
                        "Nie można usunąć osoby ${member.name}, ponieważ ma wydatki w tej grupie."
                    )
                    return@runRequest
                }
            }
        }
        val saved = api.saveGroup(group?.id, draft)
        val afterSave = mutableState.value
        val list = afterSave.groups.orEmpty()
        mutableState.value = afterSave.copy(
            groupFormOpen = false,
            availableMembers = null,
            groups = if (group == null) list + saved else list.map { if (it.id == saved.id) saved else it },
            selectedGroup = if (group == null) null else saved,
        )
    }

    fun deleteGroup() {
        val id = mutableState.value.selectedGroup?.id ?: return
        deleteGroupById(id)
    }

    fun deleteGroupFromList(group: Group) = deleteGroupById(group.id)

    private fun deleteGroupById(id: Long) {
        runRequest {
            api.deleteGroup(id)
            val current = mutableState.value
            mutableState.value = current.copy(
                selectedGroup = null, expenses = null,
                groups = current.groups?.filterNot { it.id == id })
        }
    }

    fun showGroups() {
        val current = mutableState.value
        if (current.busy) return
        mutableState.value = current.copy(
            accountPage = null, selectedGroup = null, expenses = null,
            settlementOpen = false, settlements = null, error = null, notice = null,
        )
    }

    fun reloadGroup() {
        val id = mutableState.value.selectedGroup?.id ?: return
        runRequest {
            val group = api.group(id)
            if (mutableState.value.selectedGroup?.id != id) return@runRequest
            mutableState.value = mutableState.value.copy(selectedGroup = group)
            val expenses = api.expenses(id)
            if (mutableState.value.selectedGroup?.id == id) {
                mutableState.value = mutableState.value.copy(expenses = expenses)
            }
        }
    }

    fun closeGroup() {
        if (mutableState.value.busy) return
        mutableState.value = mutableState.value.copy(selectedGroup = null, expenses = null, error = null)
    }

    fun saveStyle(change: org.json.JSONObject) = runRequest {
        session.workspace.saveStyle(change)
        val current = mutableState.value
        mutableState.value = current.copy(styles = current.styles + (change.getLong("groupId") to change))
    }
}
