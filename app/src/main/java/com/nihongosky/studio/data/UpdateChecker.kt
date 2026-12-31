package com.nihongosky.studio.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String = "",
    val hasUpdate: Boolean = false,
    val downloadUrl: String = UpdateChecker.DRIVE_DOWNLOAD_URL,
    val statusText: String = "",
)

object UpdateChecker {
    const val DRIVE_FILE_ID = "1eoyDpoo-ff6zOKowJPtl_wMzPJ14NSGL"
    const val DRIVE_DOWNLOAD_URL = "https://drive.google.com/uc?export=download&id=$DRIVE_FILE_ID"
    const val DRIVE_VIEW_URL = "https://drive.google.com/file/d/$DRIVE_FILE_ID/view?usp=drivesdk"
    const val RELEASES_API = "https://api.github.com/repos/CelexZenith/Sekai-Japanese-Learing-App/releases/latest"
    const val GRADLE_RAW_URL = "https://raw.githubusercontent.com/CelexZenith/Sekai-Japanese-Learing-App/main/app/build.gradle.kts"

    private val VERSION_IN_FILENAME = Regex("""v?(\d+\.\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val GRADLE_VER_NAME = Regex("""versionName\s*=\s*"([^"]+)"""")

    fun currentVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.1.0"
    }.getOrDefault("2.1.0")

    private fun parseVersionParts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "+")
            .take(3)
            .map { it.toIntOrNull() ?: 0 }

    private fun isNewer(candidate: String, current: String): Boolean {
        val a = parseVersionParts(candidate)
        val b = parseVersionParts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }

    /** Tries extracting a version number from the Drive download response header (`Content-Disposition`). */
    private fun checkDriveFilenameVersion(): String? = runCatching {
        val conn = (URL(DRIVE_DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            instanceFollowRedirects = true
            connectTimeout = 5000
            readTimeout = 5000
        }
        val disp = conn.getHeaderField("Content-Disposition").orEmpty()
        conn.disconnect()
        if (disp.isBlank()) null
        else VERSION_IN_FILENAME.find(disp)?.groupValues?.getOrNull(1)
    }.getOrNull()

    /** Checks GitHub latest release tag if published. */
    private fun checkGitHubReleaseVersion(): String? = runCatching {
        val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return@runCatching null
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        JSONObject(body).optString("tag_name").trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** Checks versionName straight from `main/app/build.gradle.kts` on GitHub. */
    private fun checkRepoGradleVersion(): String? = runCatching {
        val conn = (URL(GRADLE_RAW_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return@runCatching null
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        GRADLE_VER_NAME.find(body)?.groupValues?.getOrNull(1)?.trim()
    }.getOrNull()

    suspend fun check(context: Context): UpdateInfo = withContext(Dispatchers.IO) {
        val cur = currentVersionName(context)
        val candidates = listOfNotNull(
            checkDriveFilenameVersion(),
            checkGitHubReleaseVersion(),
            checkRepoGradleVersion(),
        )
        val latest = candidates.maxWithOrNull { a, b ->
            when {
                isNewer(a, b) -> 1
                isNewer(b, a) -> -1
                else -> 0
            }
        }
        when {
            latest == null -> UpdateInfo(
                currentVersion = cur,
                downloadUrl = DRIVE_DOWNLOAD_URL,
                statusText = "v$cur · tap Download APK to grab latest from Drive",
            )
            isNewer(latest, cur) -> {
                val cleanTag = latest.removePrefix("v").removePrefix("V")
                UpdateInfo(
                    currentVersion = cur,
                    latestVersion = "v$cleanTag",
                    hasUpdate = true,
                    downloadUrl = DRIVE_DOWNLOAD_URL,
                    statusText = "Update available: v$cleanTag (current v$cur)",
                )
            }
            else -> UpdateInfo(
                currentVersion = cur,
                latestVersion = "v${latest.removePrefix("v").removePrefix("V")}",
                hasUpdate = false,
                downloadUrl = DRIVE_DOWNLOAD_URL,
                statusText = "Up to date (v$cur)",
            )
        }
    }
}
