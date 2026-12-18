package com.evil.photoalbum.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.evil.photoalbum.util.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val htmlUrl: String
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class Failure(val message: String) : UpdateCheckResult
}

/**
 * Встроенные обновления: приложение проверяет последний релиз на GitHub
 * (Vayse-cod/photo-album-android), скачивает APK-ассет и передаёт его системному установщику.
 * Интернет используется только для этих запросов.
 */
class UpdateRepository(context: Context) {
    private val appContext = context.applicationContext

    suspend fun check(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PhotoAlbum-Android/$currentVersionName")
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Failure("GitHub ответил кодом $code")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name")
            if (tag.isBlank()) {
                return@withContext UpdateCheckResult.Failure("В ответе GitHub нет тега релиза")
            }
            val remoteVersion = AppVersion.normalize(tag)
            if (!AppVersion.isNewer(remoteVersion, currentVersionName)) {
                return@withContext UpdateCheckResult.UpToDate
            }
            var apkUrl: String? = null
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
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
            if (apkUrl.isNullOrBlank()) {
                return@withContext UpdateCheckResult.Failure("В релизе $tag нет APK-файла")
            }
            UpdateCheckResult.Available(
                UpdateInfo(
                    tagName = tag,
                    versionName = remoteVersion.ifBlank { tag },
                    notes = json.optString("body"),
                    apkUrl = apkUrl,
                    apkSize = apkSize,
                    htmlUrl = json.optString("html_url")
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Проверка обновлений не удалась: ${e.message}")
            UpdateCheckResult.Failure(e.message ?: "ошибка сети")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(info: UpdateInfo, onProgress: (Float?) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                val tmp = File(dir, "PhotoAlbum-update.apk.part")
                val target = File(dir, "PhotoAlbum-update.apk")
                if (tmp.exists()) tmp.delete()
                val connection = openAssetConnection(info.apkUrl)
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val total = connection.contentLengthLong.takeIf { it > 0L } ?: info.apkSize
                    var downloaded = 0L
                    var lastPercent = -1
                    onProgress(0f)
                    connection.inputStream.use { input ->
                        tmp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                downloaded += count
                                if (total > 0L) {
                                    val percent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                    }
                                }
                            }
                        }
                    }
                    if (downloaded <= 0L) throw IllegalStateException("Скачан пустой файл")
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    onProgress(1f)
                    target
                } finally {
                    connection.disconnect()
                }
            }
        }

    private fun openAssetConnection(url: String): HttpURLConnection {
        var current = url
        var redirects = 0
        while (true) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PhotoAlbum-Android")
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || redirects >= 6) {
                    throw IllegalStateException("Слишком много редиректов (HTTP $code)")
                }
                current = URL(URL(current), location).toString()
                redirects++
                continue
            }
            return connection
        }
    }

    fun canInstallPackages(): Boolean = appContext.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { appContext.startActivity(intent) }
            .onFailure { Log.w(TAG, "Не удалось открыть настройки установки: ${it.message}") }
    }

    fun installApk(file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }

    companion object {
        private const val TAG = "UpdateRepository"
        const val REPO = "Vayse-cod/photo-album-android"
        private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    }
}
