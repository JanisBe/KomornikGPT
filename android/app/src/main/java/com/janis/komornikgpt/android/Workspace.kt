package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal enum class Page(val label: String, val icon: Int) {
    HOME("Pulpit", R.drawable.ic_home),
    GROUPS("Grupy", R.drawable.ic_groups),
    ADD("Dodaj", R.drawable.ic_add),
    ANALYSIS("Analizy", R.drawable.ic_analytics),
    PROFILE("Profil", R.drawable.ic_profile),
    HISTORY("Historia", R.drawable.ic_calendar),
    RULES("Kategorie", R.drawable.ic_star),
}

internal val LocalWorkspace = staticCompositionLocalOf<WorkspaceRepository> { error("Brak sesji") }

@Composable
internal fun Navigation(page: Page, enabled: Boolean, select: (Page) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        listOf(Page.HOME, Page.GROUPS, Page.ADD, Page.ANALYSIS, Page.PROFILE).forEach {
            NavigationBarItem(
                page == it,
                { select(it) },
                enabled = enabled,
                colors =
                    NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.surface,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                    ),
                icon = {
                    if (it == Page.ADD)
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Icon(
                                androidx.compose.ui.res.painterResource(it.icon),
                                null,
                                Modifier.padding(8.dp),
                            )
                        }
                    else Icon(androidx.compose.ui.res.painterResource(it.icon), null)
                },
                label = { Text(it.label, maxLines = 1) },
            )
        }
    }
}

@Composable
internal fun <T> Resource(
    key: Any?,
    load: suspend () -> T,
    content: @Composable (T, () -> Unit) -> Unit,
) {
    var revision by remember { mutableIntStateOf(0) }
    var data by remember(key) { mutableStateOf<T?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, revision) {
        failed = false
        try {
            data = load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    if (failed) TextButton({ revision++ }) { Text("Błąd pobierania · Ponów") }
    else if (data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    data?.let { content(it) { revision++ } }
}

@Composable
internal fun rememberOperation(): (suspend () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (failed)
        Text(
            "Operacja nie powiodła się. Sprawdź połączenie i spróbuj ponownie.",
            color = MaterialTheme.colorScheme.error,
        )
    return { action ->
        if (!running) {
            running = true
            failed = false
            scope.launch {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                } finally {
                    running = false
                }
            }
        }
    }
}

@Composable
internal fun WorkspaceScreen(
    page: Page,
    state: ScreenState,
    modifier: Modifier,
    model: MainViewModel,
    history: HistoryViewModel,
    navigate: (Page) -> Unit,
) {
    val repo = LocalWorkspace.current
    val groups = state.groups.orEmpty().associateBy { it.id }
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (page != Page.HOME)
            ScreenToolbar(
                page.label,
                onBack = if (page == Page.HOME) null else ({ navigate(Page.HOME) }),
            )
        RequestStatus(state)
        when (page) {
            Page.HOME -> Dashboard(state, model, navigate)
            Page.RULES -> CategoryRules(repo)
            else -> {
                var group by rememberSaveable(page) { mutableStateOf(0L) }
                ChoiceMenu(
                    "Grupa",
                    groups[group]?.name ?: "Wszystkie",
                    listOf(0L to "Wszystkie") + groups.values.map { it.id to it.name },
                    true,
                ) {
                    group = it
                }
                if (page == Page.HISTORY) History(repo, group, groups, history)
                else Analytics(repo, group, state.userId)
            }
        }
    }
}
