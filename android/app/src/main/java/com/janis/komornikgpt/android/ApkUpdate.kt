package com.janis.komornikgpt.android

import androidx.core.content.edit
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

private const val REPOSITORY = "JanisBe/KomornikGPT"
private const val RELEASE_API = "https://api.github.com/repos/$REPOSITORY/releases/latest"
private const val APK_NAME = "komornikgpt.apk"
private const val APK_MIME = "application/vnd.android.package-archive"

// Matches the version code assigned by .github/workflows/android.yml.
private const val VERSION_CODE_OFFSET = 2L
private val releaseTag = Regex("android-([1-9][0-9]*)")

internal fun newerAndroidRelease(tag: String, installedVersion: Long, isIgnored: (Int) -> Boolean): Int? {
    val release = releaseTag.matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
    return release.takeIf { it + VERSION_CODE_OFFSET > installedVersion && !isIgnored(it) }
}

@Composable
internal fun ApkUpdatePrompt() {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("apk_updates", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var checked by rememberSaveable { mutableStateOf(false) }
    var release by rememberSaveable { mutableStateOf<Int?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!checked) {
            release = withContext(Dispatchers.IO) {
                try {
                    findUpdate(context) { preferences.contains("ignored_$it") }
                } catch (_: IOException) {
                    null
                } catch (_: JSONException) {
                    null
                }
            }
            checked = true
        }
    }

    fun downloadAndInstall(version: Int) {
        downloading = true
        error = null
        scope.launch {
            try {
                val apk = withContext(Dispatchers.IO) { downloadUpdate(context, version) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", apk)
                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                release = null
            } catch (_: IOException) {
                error = "Nie udało się pobrać aktualizacji. Spróbuj ponownie."
            } catch (_: ActivityNotFoundException) {
                error = "Nie udało się otworzyć instalatora Androida."
            } catch (_: SecurityException) {
                error = "Android zablokował uruchomienie instalatora."
            } finally {
                downloading = false
            }
        }
    }

    val requestInstallPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) {
            release?.let(::downloadAndInstall)
        } else {
            error = "Aby zaktualizować apkę, zezwól Komornikowi na instalowanie aplikacji w ustawieniach Androida."
        }
    }

    release?.let { version ->
        AlertDialog(
            onDismissRequest = { if (!downloading) release = null },
            title = { Text("Dostępna aktualizacja") },
            text = {
                Text(
                    error ?: if (downloading) "Pobieranie wydania $version…" else "Wydanie $version jest dostępne na GitHubie.",
                    color = if (error == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            },
            confirmButton = {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                    TextButton(onClick = { release = null }, enabled = !downloading) { Text("Odrzuć") }
                    TextButton(onClick = {
                        preferences.edit { putBoolean("ignored_$version", true) }
                        release = null
                    }, enabled = !downloading) { Text("Odrzuć tę wersję") }
                    Button(onClick = {
                        if (context.packageManager.canRequestPackageInstalls()) {
                            downloadAndInstall(version)
                        } else {
                            try {
                                requestInstallPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.fromParts("package", context.packageName, null)))
                            } catch (_: ActivityNotFoundException) {
                                error = "Nie udało się otworzyć ustawień instalacji Androida."
                            }
                        }
                    }, enabled = !downloading) { Text("Aktualizuj") }
                }
            },
        )
    }
}

private fun findUpdate(context: Context, isIgnored: (Int) -> Boolean): Int? {
    val installed = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
    val connection = connect(RELEASE_API)
    try {
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
        val version = newerAndroidRelease(release.optString("tag_name"), installed, isIgnored) ?: return null
        val assets = release.getJSONArray("assets")
        return version.takeIf {
            (0 until assets.length()).any { index -> assets.optJSONObject(index)?.optString("name") == APK_NAME }
        }
    } finally {
        connection.disconnect()
    }
}

private fun downloadUpdate(context: Context, release: Int): File {
    val directory = File(context.cacheDir, "updates")
    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Update cache unavailable")
    val temporary = File.createTempFile("update-", ".apk", directory)
    try {
        val connection = connect("https://github.com/$REPOSITORY/releases/download/android-$release/$APK_NAME")
        try {
            connection.inputStream.use { input -> temporary.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
        val archive = context.packageManager.getPackageArchiveInfo(temporary.path, 0)
        if (archive == null || archive.packageName != context.packageName ||
            PackageInfoCompat.getLongVersionCode(archive) != release + VERSION_CODE_OFFSET
        ) throw IOException("Unexpected APK package or version")

        val apk = File(directory, APK_NAME)
        if (!temporary.renameTo(apk)) throw IOException("Could not prepare APK")
        return apk
    } finally {
        temporary.delete()
    }
}

private fun connect(url: String): HttpURLConnection = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
    connectTimeout = 8_000
    readTimeout = 15_000
}
