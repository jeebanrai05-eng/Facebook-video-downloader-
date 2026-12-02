package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemoteVersionInfo(
    val applicationId: String,
    val versionCode: Int,
    val versionName: String,
    val tag: String,
    val apkName: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val sha256: String,
    val signingKeyAlias: String,
    val publishedAt: String,
    val releaseNotes: List<String>
)

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val remoteVersionName: String
    ) : UpdateCheckState()
    data class UpdateAvailable(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val remote: RemoteVersionInfo
    ) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

class AppUpdateChecker(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    suspend fun checkForUpdates(feedUrl: String): UpdateCheckState = withContext(Dispatchers.IO) {
        val trimmed = feedUrl.trim()
        if (!trimmed.startsWith("https://")) {
            return@withContext UpdateCheckState.Error("Update feed URL must use HTTPS.")
        }

        val request = Request.Builder()
            .url(trimmed)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .build()

        val body = runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckState.Error("GitHub version.json returned HTTP ${response.code}.")
                }
                response.body?.string().orEmpty()
            }
        }.getOrElse { err ->
            return@withContext UpdateCheckState.Error(
                "Could not reach GitHub update feed: ${err.localizedMessage ?: "Network unavailable"}"
            )
        }

        val remote = runCatching { parseVersionJson(body) }.getOrElse { err ->
            return@withContext UpdateCheckState.Error("Invalid version.json format: ${err.localizedMessage}")
        }

        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME

        if (isUpdateAvailable(remote.versionCode, remote.versionName, currentCode, currentName)) {
            UpdateCheckState.UpdateAvailable(
                currentVersionName = currentName,
                currentVersionCode = currentCode,
                remote = remote
            )
        } else {
            UpdateCheckState.UpToDate(
                currentVersionName = currentName,
                currentVersionCode = currentCode,
                remoteVersionName = remote.versionName
            )
        }
    }

    fun openReleaseDownload(context: Context, remote: RemoteVersionInfo): Boolean {
        val target = listOf(remote.downloadUrl, remote.releasePageUrl)
            .firstOrNull { it.startsWith("https://") }
            ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        fun parseVersionJson(rawJson: String): RemoteVersionInfo {
            val json = JSONObject(rawJson)
            val notesArray = json.optJSONArray("releaseNotes")
            val notes = buildList {
                if (notesArray != null) {
                    for (i in 0 until notesArray.length()) {
                        val line = notesArray.optString(i).trim()
                        if (line.isNotEmpty()) add(line)
                    }
                }
            }
            return RemoteVersionInfo(
                applicationId = json.optString("applicationId"),
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", "1.0.0"),
                tag = json.optString("tag", ""),
                apkName = json.optString("apkName", ""),
                downloadUrl = json.optString("downloadUrl", ""),
                releasePageUrl = json.optString("releasePageUrl", ""),
                sha256 = json.optString("sha256", ""),
                signingKeyAlias = json.optString("signingKeyAlias", "upload"),
                publishedAt = json.optString("publishedAt", ""),
                releaseNotes = notes
            )
        }

        fun isUpdateAvailable(
            remoteVersionCode: Int,
            remoteVersionName: String,
            currentVersionCode: Int,
            currentVersionName: String
        ): Boolean {
            if (remoteVersionCode > currentVersionCode) return true
            if (remoteVersionCode < currentVersionCode) return false
            return compareSemver(remoteVersionName, currentVersionName) > 0
        }

        fun compareSemver(a: String, b: String): Int {
            val partsA = a.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
            val partsB = b.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }
    }
}
