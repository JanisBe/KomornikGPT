package com.janis.komornikgpt.android

import android.app.Instrumentation
import android.os.Bundle
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.time.LocalDateTime
import java.io.File

/** Only against a disposable local Flyway fixture, via adb reverse. */
class BackendIntegration : Instrumentation() {
    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = runCatching { runBlocking { exercise() } }
        finish(if (result.isSuccess) -1 else 0, Bundle().apply {
            putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "BackendIntegration OK")
        })
    }

    private suspend fun exercise() {
        val api = KomornikApi("http://127.0.0.1:18756")
        val user = api.login("a@a.pl", "aaaa")
        val repo = WorkspaceRepository(api, targetContext.getSharedPreferences("it", 0)) { user }
        val other = api.members().first { it.id != user }
        val group = api.saveGroup(
            null,
            GroupDraft(
                "Android IT " + System.nanoTime(),
                "",
                "PLN",
                listOf("PLN", "EUR"),
                false,
                listOf(other),
                emptyList(),
                false
            )
        )
        val id = group.id
        try {
            check(api.groups().any { it.id == id })
            check(api.group(id).members.any { it.id == user })
            repo.saveStyle(
                JSONObject().put("groupId", id).put("icon", "home").put("color", "rose").put("archived", true)
                    .put("pinned", false)
            )
            check(repo.styles().getValue(id).getBoolean("archived"))
            val draft = ExpenseDraft(
                "Test obiadu", "12.34".toBigDecimal(), "PLN", LocalDateTime.now().withNano(0), user,
                "FOOD_RESTAURANT", mapOf(user to "6.17".toBigDecimal(), other.id to "6.17".toBigDecimal())
            )
            check(!repo.similar(id, draft))
            val failure = runCatching {
                api.saveExpense(
                    null,
                    id,
                    draft.copy(note = NoteInput("", "invalid".toByteArray()))
                )
            }.exceptionOrNull()
            check(failure is HttpError && failure.status == 400)
            check(api.expenses(id).isEmpty())
            val pdf = "%PDF-1.4\n%%EOF".toByteArray()
            api.saveExpense(null, id, draft.copy(note = NoteInput("Żółć", pdf)))
            val expense = api.expenses(id).single()
            check(repo.similar(id, draft))
            check(api.myExpenses(user).any { it.groupId == id })
            check(repo.dashboard(false).list("activity").any { it.getLong("id") == expense.id })
            check(repo.analytics().list("entries").any { it.getLong("id") == expense.id })
            check(api.settlements(id, false).single().amount.compareTo("6.17".toBigDecimal()) == 0)
            val note = repo.notes(expense.id).single()
            check(note.str("body") == "Żółć")
            val file = File.createTempFile("pdf", ".tmp", targetContext.cacheDir)
            try {
                repo.download(expense.id, note.getLong("id"), file)
                check(file.readBytes().contentEquals(pdf))
            } finally {
                file.delete()
            }
            repo.addNote(expense.id, NoteInput("Drugi"))
            repo.deleteNote(expense.id, note.getLong("id"))
            check(repo.notes(expense.id).single().str("body") == "Drugi")
            api.saveExpense(expense.id, id, draft.copy(description = "Zmiana"))
            val change = repo.activity(id, null).first()
            check(change.getBoolean("undoable"))
            check(repo.activity(id, change.getLong("id")).all { it.getLong("id") < change.getLong("id") })
            repo.undo(change.getLong("id"))
            check(api.expenses(id).single().description == draft.description)
            api.deleteExpense(expense.id)
            check(api.expenses(id).isEmpty())
            repo.undo(repo.activity(id, null).first().getLong("id"))
            check(repo.notes(api.expenses(id).single().id).single().str("body") == "Drugi")
            repo.updateRule(JSONObject().put("automatic", false))
            check(!repo.settings().getBoolean("automatic"))
            repo.updateRule(JSONObject().put("automatic", true))
            repo.updateRule(JSONObject().put("name", "Test obiadu").put("category", "FOOD_OTHER"))
            check(repo.settings().list("entries").any { it.optBoolean("rule") && it.str("name") == "test obiadu" })
            repo.updateRule(JSONObject().put("name", "Test obiadu").put("forget", true))
            api.settleGroup(id)
            check(api.expenses(id).single().paid)
        } finally {
            api.deleteGroup(id)
        }
        api.logout()
    }
}
