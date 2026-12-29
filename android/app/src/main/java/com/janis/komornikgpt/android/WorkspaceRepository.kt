package com.janis.komornikgpt.android

import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import android.content.SharedPreferences
import java.io.File
import java.io.IOException

internal fun JSONArray.rows() = List(length()) { getJSONObject(it) }
internal fun JSONObject.list(key: String) = optJSONArray(key)?.rows().orEmpty()
internal fun JSONObject.str(key: String) = if (isNull(key)) "" else getString(key)
internal fun JSONObject.money(key: String) = getString(key).toBigDecimal()

internal class WorkspaceRepository(
    private val api: KomornikApi,
    private val prefs: SharedPreferences,
    private val user: () -> Long?
) {
    suspend fun styles() = JSONArray(api.v1("groups/preferences")).rows().associateBy { it.getLong("groupId") }
    suspend fun dashboard(pln: Boolean) = JSONObject(api.v1("dashboard?pln=$pln"))
    suspend fun activity(group: Long, before: Long?): List<JSONObject> {
        val params = listOfNotNull(group.takeIf { it != 0L }?.let { "groupId=$it" }, before?.let { "before=$it" })
        return JSONArray(api.v1("activity?" + params.joinToString("&"))).rows()
    }

    suspend fun undo(id: Long) = api.v1("activity/$id/undo", "POST")
    suspend fun analytics() = JSONObject(api.v1("analytics"))
    suspend fun saveStyle(change: JSONObject) = api.v1("groups/preferences", "PUT", change)
    suspend fun notes(id: Long) = JSONArray(api.v1("expenses/$id/notes")).rows()
    suspend fun addNote(id: Long, note: NoteInput) = api.v1("expenses/$id/notes", "POST", note = note)
    suspend fun download(id: Long, key: Long, file: File) = api.v1("expenses/$id/notes/$key/file", output = file)
    suspend fun deleteNote(id: Long, key: Long) = api.v1("expenses/$id/notes/$key", "DELETE")

    suspend fun settings(offline: Boolean = false): JSONObject {
        val key = "category-settings-${user()}"
        val now = System.currentTimeMillis()
        return try {
            val data = api.v1("category-preferences")
            prefs.edit { putString(key, data).putLong("$key-time", now) }
            JSONObject(data)
        } catch (e: IOException) {
            if (!offline || e is HttpError || now - prefs.getLong("$key-time", 0) !in 0L..86400000L) throw e
            JSONObject(prefs.getString(key, null) ?: throw e).put("automatic", false)
        }
    }

    suspend fun updateRule(change: JSONObject) {
        val key = "category-settings-${user()}"
        api.v1("category-preferences", "PUT", change)
        prefs.edit { remove(key) }
    }

    suspend fun similar(group: Long, draft: ExpenseDraft) =
        api.v1("expenses/similar", "POST", api.expensePayload(group, draft)).trim().toBooleanStrict()
}
