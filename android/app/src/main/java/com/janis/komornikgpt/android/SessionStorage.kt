package com.janis.komornikgpt.android

import androidx.core.content.edit
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.HttpCookie
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal class SessionStorage(context: Context, private val origin: String) {
    private val preferences = context.getSharedPreferences("komornik_session", Context.MODE_PRIVATE)
    private val alias = "komornik-refresh-cookie-v1"

    fun store(cookie: HttpCookie) {
        if (cookie.maxAge <= 0 || !cookie.secure) {
            clear()
            return
        }
        runCatching {
            val encrypted = Cipher.getInstance("AES/GCM/NoPadding")
            encrypted.init(Cipher.ENCRYPT_MODE, key())
            encrypted.updateAAD(origin.toByteArray(Charsets.UTF_8))
            val payload = JSONObject()
                .put("value", cookie.value)
                .put("path", cookie.path ?: "/")
                .put("domain", cookie.domain)
                .put("expires", System.currentTimeMillis() / 1000 + cookie.maxAge)
                .toString().toByteArray(Charsets.UTF_8)
            val bytes = encrypted.doFinal(payload)
            preferences.edit { putString("refresh", encode(encrypted.iv) + "." + encode(bytes)) }
        }.onFailure { clear() }
    }

    fun restore(): HttpCookie? {
        val saved = preferences.getString("refresh", null) ?: return null
        return runCatching {
            val (iv, bytes) = saved.split(".", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, decode(iv)))
            cipher.updateAAD(origin.toByteArray(Charsets.UTF_8))
            val json = JSONObject(String(cipher.doFinal(decode(bytes)), Charsets.UTF_8))
            val remaining = json.getLong("expires") - System.currentTimeMillis() / 1000
            if (remaining <= 0) {
                clear()
                null
            } else {
                HttpCookie("JWT_REFRESH_TOKEN", json.getString("value")).apply {
                    if (!json.isNull("domain")) domain = json.getString("domain")
                    path = json.getString("path")
                    maxAge = remaining
                    secure = true
                    isHttpOnly = true
                    version = 0
                }
            }
        }.onFailure { clear() }.getOrNull()
    }

    fun clear() {
        preferences.edit { remove("refresh") }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encode(data: ByteArray) = Base64.encodeToString(data, Base64.NO_WRAP)
    private fun decode(data: String) = Base64.decode(data, Base64.NO_WRAP)
}
