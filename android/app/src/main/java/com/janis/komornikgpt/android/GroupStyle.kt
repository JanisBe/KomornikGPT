package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import org.json.JSONObject

internal val icons =
    listOf(
        "groups",
        "home",
        "flight",
        "restaurant",
        "directions_car",
        "pets",
        "sports_soccer",
        "celebration",
        "work",
        "favorite",
    )
        .zip(listOf("👥", "🏠", "✈️", "🍴", "🚗", "🐾", "⚽", "🎉", "💼", "❤️"))
        .toMap()
internal val colors =
    mapOf(
        "teal" to Color(0xff008579),
        "blue" to Color(0xff357ace),
        "orange" to Color(0xffdf7623),
        "rose" to Color(0xffda4273),
        "violet" to Color(0xff9154c1),
        "green" to Color(0xff459648),
    )

@Composable
internal fun GroupStyle(
    group: Group,
    value: JSONObject?,
    close: () -> Unit,
    save: (JSONObject) -> Unit,
) {
    val pinned = value?.optBoolean("pinned") == true
    val archived = value?.optBoolean("archived") == true
    val icon = value?.str("icon") ?: "groups"
    val color = value?.str("color") ?: "teal"
    key(group.id) {
        var pin by remember { mutableStateOf(pinned) }
        var hide by remember { mutableStateOf(archived) }
        var symbol by remember { mutableStateOf(icon) }
        var tint by remember { mutableStateOf(color) }
        AlertDialog(
            { close() },
            title = { Text(group.name) },
            text = {
                Column {
                    FilterChip(pin, { pin = !pin }, { Text("Przypięta") })
                    FilterChip(hide, { hide = !hide }, { Text("Archiwum") })
                    ChoiceMenu("Ikona", icons.getValue(symbol), icons.toList(), true) {
                        symbol = it
                    }
                    val options =
                        colors.keys.zip(
                            listOf("Turkus", "Niebieski", "Pomarańcz", "Róż", "Fiolet", "Zielony")
                        )
                    ChoiceMenu("Kolor", options.toMap().getValue(tint), options, true) { tint = it }
                }
            },
            confirmButton = {
                TextButton({
                    close()
                    save(
                        JSONObject()
                            .put("groupId", group.id)
                            .put("pinned", pin)
                            .put("archived", hide)
                            .put("icon", symbol)
                            .put("color", tint)
                    )
                }) {
                    Text("Zapisz")
                }
            },
        )
    }
}

@Composable
internal fun ShareCode(group: Group, close: () -> Unit) {
    val bitmap =
        remember(group) {
            val link =
                BuildConfig.BACKEND_URL.toUri()
                    .buildUpon()
                    .appendPath("groups")
                    .appendPath(group.id.toString())
                    .appendQueryParameter("token", group.viewToken)
                    .build()
            val bits = QRCodeWriter().encode(link.toString(), BarcodeFormat.QR_CODE, 768, 768)
            android.graphics.Bitmap.createBitmap(
                IntArray(768 * 768) { if (bits[it % 768, it / 768]) -16777216 else -1 },
                768,
                768,
                android.graphics.Bitmap.Config.ARGB_8888,
            )
                .asImageBitmap()
        }
    AlertDialog(
        close,
        title = { Text("Podgląd grupy") },
        text = {
            androidx.compose.foundation.Image(
                bitmap,
                "Kod QR",
                Modifier.fillMaxWidth().aspectRatio(1f),
            )
        },
        confirmButton = { TextButton(close) { Text("Zamknij") } },
    )
}
