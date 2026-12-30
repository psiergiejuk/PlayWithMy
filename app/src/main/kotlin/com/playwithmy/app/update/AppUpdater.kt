package com.playwithmy.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Informacja o dostępnej aktualizacji z GitHub Releases. */
data class UpdateInfo(
    val tag: String,
    val version: String,
    val apkUrl: String,
    val notes: String,
    val sizeBytes: Long
)

/**
 * Aktualizacje „z GitHuba": sprawdzenie najnowszego wydania, pobranie APK i wywołanie
 * systemowego instalatora. Bez sklepu Play — APK jest podpisany tym samym kluczem, więc
 * aktualizacja wchodzi „na wierzch" bez utraty danych.
 *
 * Android zawsze pokaże systemowe okno potwierdzenia instalacji — to jedyne możliwe
 * zachowanie bez uprawnień root/Device Owner.
 */
class AppUpdater(private val context: Context) {

    companion object {
        private const val TAG = "AppUpdater"
        private const val REPO = "psiergiejuk/PlayWithMy"
        private const val API_LATEST = "https://api.github.com/repos/$REPO/releases/latest"
        private const val PREFS = "playwithmy_update"
        private const val KEY_LAST_CHECK = "last_check_ms"
        /** Nie pytamy GitHuba częściej niż raz na 6 godzin (limit API i po co męczyć sieć). */
        const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

        /** Katalog w cache, wystawiony przez FileProvider w file_paths.xml. */
        private const val UPDATE_DIR = "updates"

        /** Hostów, z których dopiero pobieramy APK z GitHub Releases. */
        private val DOWNLOAD_HOSTS = setOf(
            "objects.githubusercontent.com",
            "github.com",
            "codeload.github.com"
        )
    }

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Ostatnie sprawdzenie (ms) — do ograniczenia częstotliwości. */
    fun lastCheckMs(): Long = prefs.getLong(KEY_LAST_CHECK, 0L)

    fun markCheckedNow() {
        prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    fun shouldCheck(force: Boolean = false): Boolean =
        force || System.currentTimeMillis() - lastCheckMs() > CHECK_INTERVAL_MS

    /**
     * Pyta GitHub o najnowsze wydanie. Zwraca null, gdy nie ma nowszej wersji
     * (albo gdy GitHub nie odpowiedział — brak internetu nie może wywalić aplikacji).
     */
    suspend fun checkForUpdate(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(API_LATEST)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PlayWithMy-Android")
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "GitHub API HTTP ${response.code}")
                    return@withContext null
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name")
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                var apkSize = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            apkSize = asset.optLong("size")
                            break
                        }
                    }
                }
                val version = AppVersion.pretty(tag)
                if (apkUrl.isNullOrBlank() || !AppVersion.isNewer(tag, currentVersion)) {
                    null
                } else {
                    UpdateInfo(
                        tag = tag,
                        version = version,
                        apkUrl = apkUrl,
                        notes = json.optString("body").orEmpty(),
                        sizeBytes = apkSize
                    )
                }
            }
        }.onFailure { Log.w(TAG, "check failed: ${it.message}") }.getOrNull()
    }

    /** Pobiera APK do cache i zwraca plik (albo null przy błędzie). Postęp: 0..100. */
    suspend fun download(info: UpdateInfo, onProgress: (Int) -> Unit = {}): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                // Bezpieczeństwo: pobieramy APK tylko z dozwolonych GitHub hostów,
                // żeby przekierowanie (redirect) nie mogło wysłać APK na złośliwy serwer.
                val uri = Uri.parse(info.apkUrl)
                if (DOWNLOAD_HOSTS.none { it.equals(uri.host, ignoreCase = true) }) {
                    Log.w(TAG, "APK download URL has unexpected host: ${uri.host}")
                    return@withContext null
                }

                val dir = File(context.cacheDir, UPDATE_DIR).apply { mkdirs() }
                // czyścimy stare pliki, żeby cache nie puchł
                dir.listFiles()?.forEach { runCatching { it.delete() } }
                val target = File(dir, "PlayWithMy-${info.version}.apk")

                val request = Request.Builder()
                    .url(info.apkUrl)
                    .header("User-Agent", "PlayWithMy-Android")
                    .build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "APK download HTTP ${response.code}")
                        return@withContext null
                    }
                    val body = response.body ?: return@withContext null
                    val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
                    body.byteStream().use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var written = 0L
                            var lastPercent = -1
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                written += read
                                if (total > 0) {
                                    val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress(percent)
                                    }
                                }
                            }
                        }
                    }
                }
                if (target.length() < 1024 * 1024) {
                    // mniej niż 1 MB to na pewno nie APK — nie każmy użytkownikowi tego instalować
                    Log.w(TAG, "downloaded file suspiciously small: ${target.length()}")
                    null
                } else {
                    onProgress(100)
                    target
                }
            }.onFailure { Log.w(TAG, "download failed: ${it.message}") }.getOrNull()
        }

    /** Czy system pozwoli nam w ogóle uruchomić instalator (Android 8+). */
    fun canInstallPackages(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** Otwiera systemowe ustawienie „Instaluj nieznane aplikacje" dla naszej aplikacji. */
    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }.onFailure { Log.w(TAG, "cannot open install settings: ${it.message}") }
        }
    }

    /** Uruchamia systemowy instalator dla pobranego APK. */
    fun install(apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.onFailure { Log.w(TAG, "install failed: ${it.message}") }.getOrDefault(false)
}
