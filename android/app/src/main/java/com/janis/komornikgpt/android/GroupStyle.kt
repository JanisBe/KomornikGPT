package com.janis.komornikgpt.android

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import org.json.JSONObject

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
    val icon = value?.str("icon")?.takeIf { it in groupIcons } ?: "groups"
    val color = value?.str("color")?.takeIf { it in colors } ?: "teal"
    key(group.id) {
        var pin by remember { mutableStateOf(pinned) }
        var hide by remember { mutableStateOf(archived) }
        var symbol by remember { mutableStateOf(icon) }
        var tint by remember { mutableStateOf(color) }
        AlertDialog(
            { close() },
            title = { Text(group.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    FilterChip(pin, { pin = !pin }, { Text("Przypięta") })
                    FilterChip(hide, { hide = !hide }, { Text("Archiwum") })
                    Text("Ikona · " + groupIcons.getValue(symbol).label, style = MaterialTheme.typography.titleSmall)
                    FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 6) {
                        groupIcons.forEach { (id, icon) ->
                            IconToggleButton(
                                checked = symbol == id,
                                onCheckedChange = { symbol = id },
                                modifier = if (symbol == id) Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.primary,
                                    CircleShape
                                ) else Modifier,
                            ) {
                                Icon(painterResource(icon.drawable), icon.label, tint = colors.getValue(tint))
                            }
                        }
                    }
                    val labels = listOf("Morski", "Niebieski", "Pomarańczowy", "Różowy", "Fioletowy", "Zielony")
                    Text("Kolor", style = MaterialTheme.typography.titleSmall)
                    FlowRow(Modifier.fillMaxWidth()) {
                        colors.entries.forEachIndexed { index, (id, color) ->
                            IconToggleButton(checked = tint == id, onCheckedChange = { tint = id }) {
                                Box(
                                    Modifier.size(28.dp).background(color, CircleShape)
                                        .semantics { contentDescription = labels[index] }) {
                                    if (tint == id) Text("✓", Modifier.align(Alignment.Center), color = Color.White)
                                }
                            }
                        }
                    }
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
