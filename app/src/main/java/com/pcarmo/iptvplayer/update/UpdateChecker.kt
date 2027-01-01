package com.pcarmo.iptvplayer.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
)

sealed class UpdateCheckResult {
    data class Available(
        val info: AppUpdateInfo,
    ) : UpdateCheckResult()

    data object UpToDate : UpdateCheckResult()

    data class Error(
        val message: String,
    ) : UpdateCheckResult()
}

object UpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/pe-carmo/IPTV-Player/releases/latest"
    private val VERSION_CODE_REGEX = Regex("""versionCode\s*:\s*(\d+)""", RegexOption.IGNORE_CASE)

    private val client =
        OkHttpClient
            .Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

    suspend fun checkForUpdate(
        currentVersionCode: Int,
        currentVersionName: String,
    ): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val request =
                    Request
                        .Builder()
                        .url(LATEST_RELEASE_URL)
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "IPTV-Player/$currentVersionName")
                        .build()

                client.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        return@withContext UpdateCheckResult.UpToDate
                    }
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult.Error("HTTP ${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext UpdateCheckResult.UpToDate
                    }

                    val json = JSONObject(body)
                    val assets = json.optJSONArray("assets")
                    var apkUrl = ""
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "")
                                if (apkUrl.isNotBlank()) break
                            }
                        }
                    }

                    if (apkUrl.isBlank()) {
                        return@withContext UpdateCheckResult.UpToDate
                    }

                    val releaseBody = json.optString("body", "")
                    val releaseName =
                        json
                            .optString("name", "")
                            .ifBlank { json.optString("tag_name", "") }
                            .removePrefix("v")
                            .removePrefix("V")
                            .trim()
                    val remoteVersionCode =
                        VERSION_CODE_REGEX
                            .find(releaseBody)
                            ?.groupValues
                            ?.getOrNull(1)
                            ?.toIntOrNull()

                    val isNewer =
                        when {
                            remoteVersionCode != null -> remoteVersionCode > currentVersionCode
                            releaseName.isNotBlank() && !releaseName.equals("latest", ignoreCase = true) ->
                                compareVersionNames(releaseName, currentVersionName) > 0
                            else -> false
                        }

                    if (!isNewer) {
                        UpdateCheckResult.UpToDate
                    } else {
                        UpdateCheckResult.Available(
                            AppUpdateInfo(
                                versionCode = remoteVersionCode ?: (currentVersionCode + 1),
                                versionName = releaseName.ifBlank { (remoteVersionCode ?: "").toString() },
                                downloadUrl = apkUrl,
                            ),
                        )
                    }
                }
            }.getOrElse { e ->
                UpdateCheckResult.Error(e.message ?: "Network error")
            }
        }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
    ): File =
        withContext(Dispatchers.IO) {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "iptv-player-update.apk")
            if (targetFile.exists()) {
                targetFile.delete()
            }

            val request =
                Request
                    .Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "IPTV-Player")
                    .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty APK response")
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                onProgress((downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        output.flush()
                    }
                }
            }
            onProgress(1f)
            targetFile
        }

    fun installApk(
        context: Context,
        apkFile: File,
    ): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent =
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            runCatching { context.startActivity(settingsIntent) }
            return false
        }

        val apkUri =
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
        val installIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(installIntent)
        return true
    }

    internal fun compareVersionNames(
        remote: String,
        local: String,
    ): Int {
        val rParts = remote.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = local.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
