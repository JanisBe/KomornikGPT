package com.janis.komornikgpt.android

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection

internal data class NoteInput(val body: String, val attachment: ByteArray? = null) {
    fun send(connection: HttpURLConnection, expense: JSONObject?) {
        val boundary = java.util.UUID.randomUUID().toString()
        connection.doOutput = true
        connection.setChunkedStreamingMode(16384)
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.outputStream.buffered().use { out ->
            fun line(value: String) = out.write((value + "\r\n").toByteArray())
            fun part(name: String, type: String, bytes: ByteArray, file: String = "") {
                line("--$boundary")
                line("Content-Disposition: form-data; name=\"$name\"$file")
                line("Content-Type: $type")
                line("")
                out.write(bytes)
                line("")
            }
            expense?.let { part("expense", "application/json", it.toString().toByteArray()) }
            part("body", "text/plain; charset=UTF-8", body.toByteArray())
            attachment?.let { part("file", "application/octet-stream", it, "; filename=\"rachunek\"") }
            line("--$boundary--")
        }
    }
}

private fun File.deleteTempFile() {
    if (!delete() && exists()) {
        Log.w("Notes", "Failed to delete temporary attachment file")
    }
}

private fun Context.cameraFile(name: String) = File(File(cacheDir, "exports").apply { mkdirs() }, name)
private fun Context.cameraUri(name: String) = FileProvider.getUriForFile(this, "$packageName.exports", cameraFile(name))

@Composable
internal fun Notes(id: Long?, note: NoteInput, change: (NoteInput) -> Unit) {
    val context = LocalContext.current
    val repo = LocalWorkspace.current
    val run = rememberOperation()
    var revision by remember { mutableIntStateOf(0) }
    var download by rememberSaveable { mutableStateOf<Long?>(null) }
    var photo by rememberSaveable { mutableStateOf("") }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) run {
                val file = File.createTempFile("note", ".tmp", context.cacheDir)
                try {
                    repo.download(requireNotNull(id), requireNotNull(download), file)
                    withContext(Dispatchers.IO) {
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { output ->
                            file.inputStream().use { it.copyTo(output) }
                        }
                    }
                } finally {
                    file.deleteTempFile()
                }
            }
        }
    var invalid by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(note)
    fun read(uri: Uri, temp: File? = null) {
        run {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val buffer = ByteArray(8192)
                        val result = java.io.ByteArrayOutputStream()
                        while (result.size() <= 8388608) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            result.write(buffer, 0, count)
                        }
                        result.toByteArray()
                    }
                }
                invalid = bytes.size !in 1..8388608
                change(latest.copy(attachment = bytes.takeUnless { invalid }))
            } finally {
                temp?.deleteTempFile()
            }
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { read(it) } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) {
        val file = context.cameraFile(photo)
        if (it) read(context.cameraUri(photo), file) else file.deleteTempFile()
    }
    Text("Komentarze i załączniki", style = MaterialTheme.typography.titleMedium)
    if (id != null) Resource(revision, { repo.notes(id) }) { rows, _ ->
        rows.forEach { row ->
            val key = row.getLong("id")
            Text(row.str("author") + " · " + row.str("postedAt").take(10) + "  " + row.str("body"))
            val filename = row.str("filename")
            if (filename.substringAfterLast('.').lowercase() in listOf("jpeg", "jpg", "png")) {
                key(id, key) { AttachmentPreview(id, key, filename) }
            }
            if (filename.isNotEmpty()) TextButton({ download = key; save.launch(row.str("filename")) }) {
                Text("Pobierz " + row.str("filename"))
            }
            if (row.optBoolean("mine")) {
                var confirm by remember(key) { mutableStateOf(false) }
                TextButton({ confirm = true }) { Text("Usuń wpis") }
                if (confirm) AlertDialog(
                    { confirm = false }, title = { Text("Usunąć wpis z załącznikiem?") },
                    confirmButton = {
                        TextButton({
                            confirm = false; run {
                            repo.deleteNote(
                                id,
                                key
                            ); revision++
                        }
                        }) { Text("Usuń") }
                    })
            }
        }
    }
    OutlinedTextField(note.body, { if (it.length <= 2000) change(note.copy(body = it)) }, label = { Text("Komentarz") })
    Row {
        TextButton({ pick.launch(arrayOf("image/jpeg", "image/png", "application/pdf")) }) { Text("Plik do 8 MiB") }
        TextButton({
            photo = java.util.UUID.randomUUID().toString() + ".jpg"
            try {
                camera.launch(context.cameraUri(photo))
            } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(context, "Brak aparatu", android.widget.Toast.LENGTH_SHORT).show()
            }
        }) { Text("Aparat") }
    }
    if (invalid) Text("Nieprawidłowy rozmiar pliku (maks. 8 MiB)")
    if (note.attachment != null) TextButton({ change(note.copy(attachment = null)) }) { Text("Odłącz plik") }
    if (id != null && (note.body.isNotBlank() || note.attachment != null)) {
        Button({ run { repo.addNote(id, note); change(NoteInput("")); revision++ } }) { Text("Dodaj wpis") }
    }
}

@Composable
private fun AttachmentPreview(expense: Long, note: Long, filename: String) {
    val repo = LocalWorkspace.current
    val cache = LocalContext.current.cacheDir
    var expanded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val file by produceState<File?>(null) {
        try {
            val temp = File.createTempFile("preview", ".tmp", cache)
            try {
                repo.download(expense, note, temp)
                value = temp
                awaitCancellation()
            } finally {
                temp.deleteTempFile()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failed = true
        }
    }
    val source = file
    if (failed) Text("Podgląd niedostępny")
    else if (source == null) LinearProgressIndicator()
    else {
        PreviewImage(
            source, 384, "Powiększ $filename",
            Modifier.clickable { expanded = true }.size(116.dp)
        )
        if (expanded) Dialog({ expanded = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding().padding(12.dp)) {
                    TextButton({ expanded = false }) { Text("Zamknij") }
                    PreviewImage(source, 2560, filename, Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun PreviewImage(file: File, limit: Int, label: String, modifier: Modifier) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, file, limit) {
        value = withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > limit) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            BitmapFactory.decodeFile(file.path, options)
        }
    }
    bitmap?.let { Image(it.asImageBitmap(), label, modifier) }
}
