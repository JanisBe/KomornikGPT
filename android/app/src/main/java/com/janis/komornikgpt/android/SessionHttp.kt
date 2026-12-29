package com.janis.komornikgpt.android

import android.net.Uri
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal const val AUTH_USER = "/api/auth/user"

internal class SessionHttp(baseUrl: String, private val sessionStorage: SessionStorage?) {
    private val base = URI(baseUrl)
    private val cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)

    fun authenticatedRequest(
        path: String,
        method: String = "GET",
        json: JSONObject? = null,
        note: NoteInput? = null,
        output: java.io.File? = null
    ): String {
        try {
            return request(path, method, json, note, output)
        } catch (error: HttpError) {
            if (error.status != 401) throw error
        }
        refresh()
        return request(path, method, json, note, output)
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

    fun clearSession() {
        cookies.cookieStore.removeAll()
        sessionStorage?.clear()
    }

    fun groupRequest(path: String, token: String?): String =
        if (token == null) authenticatedRequest(path) else request("$path?viewToken=${Uri.encode(token)}")

    fun publicPost(path: String, payload: JSONObject): String {
        if (csrfToken(base) == null) request(AUTH_USER)
        return request(path, "POST", payload)
    }

    private fun csrfToken(uri: URI): String? =
        cookies.cookieStore.get(uri).firstOrNull { it.name == "XSRF-TOKEN" && !it.hasExpired() }?.value

    fun request(
        path: String,
        method: String = "GET",
        json: JSONObject? = null,
        note: NoteInput? = null,
        output: java.io.File? = null
    ): String {
        val uri = base.resolve(path)
        val connection = uri.toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.requestMethod = method
            connection.setRequestProperty("Accept", if (output == null) "application/json" else "*/*")
            cookies.get(uri, emptyMap()).forEach { (header, values) ->
                values.forEach { connection.addRequestProperty(header, it) }
            }
            if (method in listOf("POST", "PUT", "DELETE")) {
                csrfToken(uri)?.let { connection.setRequestProperty("X-XSRF-TOKEN", it) }
            }
            if (note != null) note.send(connection, json)
            else if (json != null) {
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
            if (output != null) {
                connection.inputStream.use { input -> output.outputStream().use { input.copyTo(it) } }
                return ""
            }
            return if (status == 204) "" else connection.inputStream.bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun restoreSession(): Long? = withContext(Dispatchers.IO) {
        val saved = sessionStorage?.restore() ?: return@withContext null
        cookies.cookieStore.add(base.resolve("/"), saved)
        try {
            refresh()
            JSONObject(request(AUTH_USER)).getLong("id")
        } catch (error: HttpError) {
            if (error.status != 401) throw error
            null
        }
    }
}
