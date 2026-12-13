package com.janis.komornikgpt.android

import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import java.io.StringReader
import java.math.BigDecimal
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.HttpCookie
import java.net.URI
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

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
internal data class GroupExpenses(val name: String, val expenses: List<Expense>, val groupId: Long? = null)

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

internal data class Settlement(val from: String, val to: String, val amount: BigDecimal, val currency: String)

internal class HttpError(val status: Int) : IOException("HTTP $status")

private const val USER = "Użytkownik"

private const val _API_AUTH_USER = "/api/auth/user"

private const val _API_USERS_ME = "/api/users/me"

internal class KomornikApi(baseUrl: String, private val sessionStorage: SessionStorage? = null) {
    private val base = URI(baseUrl)
    private val cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)

    suspend fun login(email: String, password: String) = withContext(Dispatchers.IO) {
        clearSession()
        JSONObject(request("/api/auth/login", "POST", JSONObject().put("email", email).put("password", password)))
            .getLong("id")
    }

    suspend fun restoreSession(): Long? = withContext(Dispatchers.IO) {
        val saved = sessionStorage?.restore() ?: return@withContext null
        cookies.cookieStore.add(base.resolve("/"), saved)
        try {
            refresh()
            JSONObject(request(_API_AUTH_USER)).getLong("id")
        } catch (error: HttpError) {
            if (error.status != 401) throw error
            null
        }
    }

    suspend fun exchangeMobileCode(code: String, verifier: String): Long = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("code", code).put("verifier", verifier)
        JSONObject(request("/api/auth/mobile/exchange", "POST", payload)).getLong("id")
    }

    suspend fun beginGoogleSignIn(challenge: String): GoogleChallenge = withContext(Dispatchers.IO) {
        val result =
            JSONObject(publicPost("/api/auth/mobile/google/challenge", JSONObject().put("challenge", challenge)))
        GoogleChallenge(result.getString("clientId"), result.getString("nonce"))
    }

    suspend fun googleSignIn(idToken: String, verifier: String): Long = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("idToken", idToken).put("verifier", verifier)
        JSONObject(publicPost("/api/auth/mobile/google", payload)).getLong("id")
    }

    suspend fun register(username: String, email: String, name: String, surname: String, password: String) =
        withContext(Dispatchers.IO) {
            publicPost(
                "/api/users/register", JSONObject().put("username", username).put("email", email)
                    .put("name", name).put("surname", surname).put("password", password)
            )
            Unit
        }

    suspend fun forgotPassword(email: String) = withContext(Dispatchers.IO) {
        try {
            publicPost("/api/pwd/forgot-password", JSONObject().put("email", email))
        } catch (error: HttpError) {
            if (error.status != 404) throw error
        }
        Unit
    }

    suspend fun finishEmailFlow(page: AuthPage, token: String, password: String): Long = withContext(Dispatchers.IO) {
        val query = "?token=${Uri.encode(token)}"
        val response = when (page) {
            AuthPage.CONFIRM_EMAIL -> request("/api/pwd/confirm-email$query")
            AuthPage.RESET_PASSWORD -> publicPost(
                "/api/pwd/reset-password$query",
                JSONObject().put("password", password)
            )

            AuthPage.SET_PASSWORD -> publicPost(
                "/api/pwd/set-password-with-token$query",
                JSONObject().put("password", password)
            )

            else -> error("Unsupported email action")
        }
        JSONObject(response).getLong("id")
    }

    suspend fun groups(): List<Group> = withContext(Dispatchers.IO) {
        val response = JSONArray(authenticatedRequest("/api/groups/my"))
        List(response.length()) { response.getJSONObject(it).toGroup() }
    }

    suspend fun group(id: Long, viewToken: String? = null): Group = withContext(Dispatchers.IO) {
        JSONObject(groupRequest("/api/groups/$id", viewToken)).toGroup()
    }

    suspend fun members(): List<Member> = withContext(Dispatchers.IO) {
        val response = JSONArray(authenticatedRequest("/api/users"))
        List(response.length()) { response.getJSONObject(it).toMember() }
    }

    suspend fun saveGroup(id: Long?, draft: GroupDraft): Group = withContext(Dispatchers.IO) {
        val members = JSONArray()
        draft.members.forEach {
            members.put(
                JSONObject().put("userId", it.id).put("userName", it.username.ifBlank { it.name })
            )
        }
        draft.invitations.forEach { (name, email) ->
            val member = JSONObject().put("userName", name)
            if (email.isNotBlank()) member.put("email", email)
            members.put(member)
        }
        val payload = JSONObject()
            .put("name", draft.name)
            .put("description", draft.description)
            .put("isPublic", draft.public)
            .put("defaultCurrency", draft.defaultCurrency)
            .put("currencies", JSONArray(draft.currencies))
            .put("members", members)
            .put("sendInvitationEmail", draft.sendInvitationEmail)
        val response = if (id == null) authenticatedRequest("/api/groups", "POST", payload)
        else authenticatedRequest("/api/groups/$id", "PUT", payload)
        JSONObject(response).toGroup()
    }

    suspend fun canRemoveMember(groupId: Long, userId: Long): Boolean = withContext(Dispatchers.IO) {
        authenticatedRequest("/api/expenses/groups/$groupId/user/$userId/can-be-deleted").trim() == "true"
    }

    suspend fun deleteGroup(id: Long) = withContext(Dispatchers.IO) {
        authenticatedRequest("/api/groups/$id", "DELETE")
        Unit
    }

    suspend fun expenses(groupId: Long, viewToken: String? = null): List<Expense> = withContext(Dispatchers.IO) {
        val response = groupRequest("/api/expenses/group/$groupId", viewToken)
        readArray(response) { readExpense() }.sortedByDescending { it.date }
    }

    suspend fun myExpenses(userId: Long): List<GroupExpenses> = withContext(Dispatchers.IO) {
        readArray(authenticatedRequest("/api/expenses/user/$userId")) {
            var groupName = ""
            var groupId: Long? = null
            val expenses = mutableListOf<Expense>()
            beginObject()
            while (hasNext()) {
                when (nextName()) {
                    "group" -> {
                        beginObject()
                        while (hasNext()) {
                            when (nextName()) {
                                "id" -> groupId = nextLong()
                                "name" -> groupName = nextString()
                                else -> skipValue()
                            }
                        }
                        endObject()
                    }

                    "expenses" -> {
                        beginArray()
                        while (hasNext()) expenses.add(readExpense())
                        endArray()
                    }

                    else -> skipValue()
                }
            }
            endObject()
            GroupExpenses(groupName, expenses.sortedByDescending { it.date }, groupId)
        }.sortedBy { it.name }
    }

    suspend fun profile(): Profile = withContext(Dispatchers.IO) {
        val profile = JSONObject(authenticatedRequest(_API_USERS_ME)).toProfile()
        val session = JSONObject(authenticatedRequest(_API_AUTH_USER))
        profile.copy(requiresPasswordSetup = session.optBoolean("requiresPasswordSetup"))
    }

    suspend fun updateProfile(profile: Profile, currentPassword: String, newPassword: String): Profile =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("name", profile.name.ifBlank { null })
                .put("surname", profile.surname.ifBlank { null })
                .put("email", profile.email)
            if (newPassword.isNotEmpty()) {
                payload.put("currentPassword", currentPassword).put("newPassword", newPassword)
            }
            val updated = JSONObject(authenticatedRequest(_API_USERS_ME, "PUT", payload)).toProfile()
            updated.copy(requiresPasswordSetup = profile.requiresPasswordSetup)
        }

    suspend fun setInitialPassword(password: String) = withContext(Dispatchers.IO) {
        try {
            authenticatedRequest("/api/pwd/set-password", "POST", JSONObject().put("password", password))
        } catch (error: HttpError) {
            if (error.status != 302) throw error
        }
        Unit
    }

    suspend fun passkeys(): List<Passkey> = withContext(Dispatchers.IO) {
        val response = JSONArray(authenticatedRequest("/api/auth/webauthn/credentials"))
        List(response.length()) {
            val item = response.getJSONObject(it)
            Passkey(item.getLong("id"), item.text("label").ifBlank { "Klucz dostępu" })
        }
    }

    suspend fun deletePasskey(id: Long) = withContext(Dispatchers.IO) {
        authenticatedRequest("/api/auth/webauthn/credentials/$id", "DELETE")
        Unit
    }

    suspend fun settlements(groupId: Long, recalculate: Boolean): List<Settlement> = withContext(Dispatchers.IO) {
        val response = authenticatedRequest("/api/expenses/groups/$groupId/settlement?recalculate=$recalculate")
        readArray(response) {
            val fields = JSONObject()
            beginObject()
            while (hasNext()) {
                when (val name = nextName()) {
                    "from", "to", "amount", "currency" -> fields.put(name, readScalar())
                    else -> skipValue()
                }
            }
            endObject()
            Settlement(
                fields.text("from").ifBlank { USER },
                fields.text("to").ifBlank { USER },
                fields.getString("amount").toBigDecimalOrNull() ?: throw JSONException("Invalid settlement amount"),
                fields.getString("currency"),
            )
        }
    }

    suspend fun settleGroup(groupId: Long) = withContext(Dispatchers.IO) {
        authenticatedRequest("/api/expenses/groups/$groupId/settle", "POST")
        Unit
    }

    suspend fun saveExpense(id: Long?, groupId: Long, draft: ExpenseDraft) = withContext(Dispatchers.IO) {
        val splits = JSONArray()
        draft.splits.forEach { (userId, amount) ->
            splits.put(JSONObject().put("userId", userId).put("amountOwed", amount))
        }
        val payload = JSONObject()
            .put("groupId", groupId)
            .put("description", draft.description)
            .put("amount", draft.amount)
            .put("currency", draft.currency)
            .put("date", draft.date.toString())
            .put("payerId", draft.payerId)
            .put("category", draft.category)
            .put("splits", splits)
        if (id == null) authenticatedRequest("/api/expenses", "POST", payload)
        else authenticatedRequest("/api/expenses/$id", "PUT", payload)
        Unit
    }

    suspend fun deleteExpense(id: Long) = withContext(Dispatchers.IO) {
        authenticatedRequest("/api/expenses/$id", "DELETE")
        Unit
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        // The logout endpoint is public, so renew expired access before server-side revocation.
        authenticatedRequest(_API_USERS_ME)
        authenticatedRequest("/api/auth/logout", "POST")
        clearSession()
        Unit
    }

    private fun authenticatedRequest(path: String, method: String = "GET", json: JSONObject? = null): String {
        try {
            return request(path, method, json)
        } catch (error: HttpError) {
            if (error.status != 401) throw error
        }
        refresh()
        return request(path, method, json)
    }

    private fun refresh() {
        try {
            request("/api/auth/refresh", "POST")
        } catch (error: HttpError) {
            if (error.status != 401 && error.status != 403) throw error
            clearSession()
            throw HttpError(401)
        }
    }

    private fun clearSession() {
        cookies.cookieStore.removeAll()
        sessionStorage?.clear()
    }

    private fun groupRequest(path: String, token: String?): String =
        if (token == null) authenticatedRequest(path) else request("$path?viewToken=${Uri.encode(token)}")

    private fun publicPost(path: String, payload: JSONObject): String {
        if (csrfToken(base) == null) request(_API_AUTH_USER)
        return request(path, "POST", payload)
    }

    private fun csrfToken(uri: URI): String? =
        cookies.cookieStore.get(uri).firstOrNull { it.name == "XSRF-TOKEN" && !it.hasExpired() }?.value

    private fun request(path: String, method: String = "GET", json: JSONObject? = null): String {
        val uri = base.resolve(path)
        val connection = uri.toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.requestMethod = method
            connection.setRequestProperty("Accept", "application/json")
            cookies.get(uri, emptyMap()).forEach { (header, values) ->
                values.forEach { connection.addRequestProperty(header, it) }
            }
            if (method in listOf("POST", "PUT", "DELETE")) {
                csrfToken(uri)?.let { connection.setRequestProperty("X-XSRF-TOKEN", it) }
            }
            if (json != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(json.toString()) }
            }
            val status = connection.responseCode
            cookies.put(uri, connection.headerFields)
            if (sessionStorage != null && status in 200..299) {
                connection.headerFields.entries.filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                    .flatMap { it.value }.forEach { value ->
                        if (value.startsWith("JWT_REFRESH_TOKEN=", ignoreCase = true)) {
                            runCatching { HttpCookie.parse(value).single() }
                                .onSuccess { sessionStorage.store(it) }
                        }
                    }
            }
            if (status !in 200..299) throw HttpError(status)
            return if (status == 204) "" else connection.inputStream.bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

private fun <T> readArray(json: String, read: JsonReader.() -> T): List<T> {
    try {
        return JsonReader(StringReader(json)).use { reader ->
            reader.beginArray()
            val values = buildList {
                while (reader.hasNext()) add(reader.read())
            }
            reader.endArray()
            if (reader.peek() != JsonToken.END_DOCUMENT) throw JSONException("Unexpected data after JSON array")
            values
        }
    } catch (_: IOException) {
        throw JSONException("Invalid array response")
    } catch (_: IllegalStateException) {
        throw JSONException("Invalid array response")
    }
}

private fun JSONObject.toGroup(): Group {
    val members = getJSONArray("members")
    val currencies = optJSONArray("currencies") ?: JSONArray()
    return Group(
        id = getLong("id"),
        name = getString("name"),
        description = text("description"),
        currency = text("defaultCurrency"),
        members = List(members.length()) { members.getJSONObject(it).toMember() },
        currencies = List(currencies.length()) { currencies.getString(it) },
        ownerId = optJSONObject("createdBy")?.getLong("id"),
        public = optBoolean("isPublic"),
        viewToken = text("viewToken"),
    )
}

private fun JSONObject.toMember(): Member = Member(getLong("id"), displayName(), text("username"), text("email"))

private fun JSONObject.toProfile(): Profile = Profile(text("name"), text("surname"), text("email"), text("username"))

private fun JsonReader.readExpense(): Expense {
    val fields = JSONObject()
    var payer: JSONObject? = null
    val splits = mutableListOf<ExpenseShare>()
    beginObject()
    while (hasNext()) {
        when (val field = nextName()) {
            "id", "amount", "description", "currency", "date", "isPaid", "category" ->
                fields.put(field, readScalar())

            "payer" -> payer = readUser()
            "splits" -> {
                beginArray()
                while (hasNext()) {
                    var member: JSONObject? = null
                    var amount: BigDecimal? = null
                    beginObject()
                    while (hasNext()) {
                        when (nextName()) {
                            "user" -> member = readUser()
                            "amountOwed" -> amount = nextString().toBigDecimalOrNull()
                            else -> skipValue()
                        }
                    }
                    endObject()
                    if (member == null || amount == null) throw JSONException("Invalid expense split")
                    splits.add(ExpenseShare(member.getLong("id"), member.displayName(), amount))
                }
                endArray()
            }

            else -> skipValue()
        }
    }
    endObject()
    val user = payer ?: throw JSONException("Missing expense payer")
    val date = try {
        LocalDateTime.parse(fields.getString("date"))
    } catch (_: DateTimeParseException) {
        throw JSONException("Invalid expense date")
    }
    return Expense(
        id = fields.getString("id").toLongOrNull() ?: throw JSONException("Invalid expense id"),
        description = fields.text("description"),
        amount = fields.getString("amount").toBigDecimalOrNull() ?: throw JSONException("Invalid expense amount"),
        currency = fields.getString("currency"),
        date = date,
        payer = user.displayName(),
        paid = fields.optBoolean("isPaid"),
        payerId = user.getLong("id"),
        category = fields.text("category"),
        splits = splits,
    )
}

private fun JsonReader.readUser(): JSONObject {
    val user = JSONObject()
    beginObject()
    while (hasNext()) {
        when (val name = nextName()) {
            "id", "name", "surname", "username" -> user.put(name, readScalar())
            else -> skipValue()
        }
    }
    endObject()
    return user
}

private fun JsonReader.readScalar(): Any? = when (peek()) {
    JsonToken.NULL -> {
        nextNull(); null
    }

    JsonToken.BOOLEAN -> nextBoolean()
    else -> nextString()
}

private fun JSONObject.displayName(): String =
    listOf(text("name"), text("surname")).filter { it.isNotBlank() }.joinToString(" ")
        .ifBlank { text("username") }
        .ifBlank { USER }

private fun JSONObject.text(field: String): String = if (isNull(field)) "" else getString(field)
