package com.gresuk.autovpnclient.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.gresuk.autovpnclient.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object GithubUpdater {
    private const val RELEASE_API = "https://api.github.com/repos/gresuk/autovpn-client/releases/tags/nightly"

    suspend fun checkAndInstall(context: Context): String = withContext(Dispatchers.IO) {
        val release = try {
            getJson(RELEASE_API)
        } catch (e: ReleaseNotFoundException) {
            return@withContext "Оновлень поки немає: GitHub Release ще не опубліковано."
        }
        val tag = release.optString("tag_name")
        if (tag.isBlank()) return@withContext "GitHub не повернув номер версії."
        if (tag.removePrefix("v") == BuildConfig.VERSION_NAME) {
            return@withContext "Встановлена остання версія: ${BuildConfig.VERSION_NAME}"
        }
        val assets = release.optJSONArray("assets") ?: return@withContext "У релізі немає APK."
        val supported = Build.SUPPORTED_ABIS.toList()
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk") }
            .sortedBy { item ->
                val name = item.optString("name")
                supported.indexOfFirst { abi -> name.contains(abi) }.let { if (it < 0) 999 else it }
            }.firstOrNull() ?: return@withContext "Не знайдено APK для архітектури цього пристрою."
        val assetName = asset.optString("name")
        val downloadUrl = asset.optString("browser_download_url")
        if (downloadUrl.isBlank()) return@withContext "Посилання на APK відсутнє."
        val apk = File(context.cacheDir, "autovpn-update.apk")
        download(downloadUrl, apk)
        withContext(Dispatchers.Main) {
            if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")))
                return@withContext "Дозволь встановлення AutoVPN з цього джерела, потім повтори перевірку."
            }
            val uri = FileProvider.getUriForFile(context,
                "com.gresuk.autovpnclient.fileprovider", apk)
            val install = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(install)
            "Завантажено $tag ($assetName). Підтверди встановлення у вікні Android."
        }
    }

    private class ReleaseNotFoundException : Exception()

    private fun getJson(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "AutoVPN-Android")
        try {
            if (connection.responseCode == 404) throw ReleaseNotFoundException()
            if (connection.responseCode !in 200..299) error("GitHub API HTTP ${connection.responseCode}")
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }

    private fun download(address: String, target: File) {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 60000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "AutoVPN-Android")
        try {
            if (connection.responseCode !in 200..299) error("Не вдалося завантажити APK: HTTP ${connection.responseCode}")
            connection.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            if (target.length() < 1_000_000) error("Завантажений APK має підозріло малий розмір.")
        } finally { connection.disconnect() }
    }
}
