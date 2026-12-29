package com.janis.komornikgpt.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

internal data class HistoryState(
    val events: List<JSONObject> = emptyList(),
    val loading: Boolean = false,
    val end: Boolean = false,
    val error: String? = null,
)

internal class HistoryViewModel : ViewModel() {
    private val current = MutableStateFlow(HistoryState())
    val state = current.asStateFlow()
    private var request: Job? = null

    fun clear() {
        request?.cancel()
        current.value = HistoryState()
    }

    fun load(repo: WorkspaceRepository, group: Long, older: Boolean = false, undo: Long? = null) {
        if (current.value.loading) return
        val previous = if (older) current.value.events else emptyList()
        val before = previous.lastOrNull()?.getLong("id")
        current.value = current.value.copy(loading = true, error = null)
        request = viewModelScope.launch {
            try {
                if (undo != null) {
                    repo.undo(undo)
                    current.value = HistoryState(loading = true)
                }
                val page = repo.activity(group, before)
                current.value = HistoryState(previous + page, end = page.isEmpty())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (undo != null) "Sprawdź aktualną historię przed ponowieniem cofnięcia."
                else "Nie udało się pobrać historii."
                current.value = current.value.copy(loading = false, error = message)
            }
        }
    }
}
