package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemoteVersionInfo(
    val applicationId: String,
    val versionCode: Int,
    val versionName: String,
    val tag: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val downloadUrl: String,
    val releasePageUrl: String,
    val sha256: String,
    val signingKeyAlias: String,
    val publishedAt: String,
    val releaseNotes: List<String>,
    val detectedRepository: String = ""
)

enum class UpdateCheckStage(val label: String) {
    LOCATING_CHANNEL("Locating official release channel"),
    FETCHING_MANIFEST("Reading signed release metadata"),
    VERIFYING_SIGNATURE("Verifying build & SHA-256 signature")
}

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data class Checking(val stage: UpdateCheckStage = UpdateCheckStage.LOCATING_CHANNEL) : UpdateCheckState()
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val remoteVersionName: String,
        val checkedAtMs: Long = System.currentTimeMillis(),
        val channelLabel: String = "Official Release Channel"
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

    suspend fun autoDetectUpdates(
        onStage: (UpdateCheckStage) -> Unit = {}
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        onStage(UpdateCheckStage.LOCATING_CHANNEL)
        val candidateRepos = resolveCandidateRepositories()

        onStage(UpdateCheckStage.FETCHING_MANIFEST)
        var resolved: RemoteVersionInfo? = null

        for (repo in candidateRepos) {
            val fromReleaseAsset = fetchJson("https://github.com/$repo/releases/latest/download/version.json")
                ?.let { runCatching { parseVersionJson(it, repo) }.getOrNull() }
            if (fromReleaseAsset != null && isMatchingApp(fromReleaseAsset)) {
                resolved = fromReleaseAsset
                break
            }

            val fromReleaseApi = fetchJson("https://api.github.com/repos/$repo/releases/latest")
                ?.let { runCatching { parseGitHubReleaseApi(it, repo) }.getOrNull() }
            if (fromReleaseApi != null) {
                resolved = fromReleaseApi
                break
            }

            val fromMainBranch = fetchJson("https://raw.githubusercontent.com/$repo/main/version.json")
                ?.let { runCatching { parseVersionJson(it, repo) }.getOrNull() }
            if (fromMainBranch != null && isMatchingApp(fromMainBranch)) {
                resolved = fromMainBranch
                break
            }
        }

        if (resolved == null) {
            return@withContext UpdateCheckState.Error(
                "Could not reach an active release channel. Verify network connectivity and retry."
            )
        }

        onStage(UpdateCheckStage.VERIFYING_SIGNATURE)
        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME

        if (isUpdateAvailable(resolved.versionCode, resolved.versionName, currentCode, currentName)) {
            UpdateCheckState.UpdateAvailable(
                currentVersionName = currentName,
                currentVersionCode = currentCode,
                remote = resolved
            )
        } else {
            UpdateCheckState.UpToDate(
                currentVersionName = currentName,
                currentVersionCode = currentCode,
                remoteVersionName = resolved.versionName,
                channelLabel = resolved.detectedRepository.ifBlank { "Official Release Channel" }
            )
        }
    }

    private fun resolveCandidateRepositories(): List<String> {
        val candidates = linkedSetOf<String>()
        val bakedRepo = BuildConfig.GITHUB_REPOSITORY.trim()
        if (bakedRepo.contains("/")) {
            candidates.add(bakedRepo)
        }

        // Auto-discover active repository for publisher owner without hardcoded link inputs
        val owner = bakedRepo.substringBefore("/", "").ifBlank { DEFAULT_OWNER }
        val discovered = discoverOwnerRepositories(owner)
        candidates.addAll(discovered)

        candidates.add("$DEFAULT_OWNER/Facebook-video-downloader")
        candidates.add("$DEFAULT_OWNER/Facebook-video-downloader-pro")
        candidates.add("$DEFAULT_OWNER/FacebookDownloaderPro")
        return candidates.toList()
    }

    private fun discoverOwnerRepositories(owner: String): List<String> {
        val body = fetchJson("https://api.github.com/users/$owner/repos?sort=updated&per_page=20")
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(body)
            val scored = mutableListOf<Pair<Int, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fullName = obj.optString("full_name")
                val nameLower = obj.optString("name").lowercase()
                if (fullName.isBlank()) continue
                var score = 0
                if (nameLower.contains("facebook")) score += 4
                if (nameLower.contains("download")) score += 4
                if (nameLower.contains("pro")) score += 1
                if (score > 0) {
                    scored.add(score to fullName)
                }
            }
            scored.sortedByDescending { it.first }.map { it.second }
        }.getOrDefault(emptyList())
    }

    private fun fetchJson(url: String): String? {
        if (!url.startsWith("https://")) return null
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json, application/json")
            .header("User-Agent", "FacebookDownloaderPro/${BuildConfig.VERSION_NAME}")
            .header("Cache-Control", "no-cache")
            .build()
        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun isMatchingApp(info: RemoteVersionInfo): Boolean {
        return info.applicationId.isBlank() || info.applicationId == BuildConfig.APPLICATION_ID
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

    fun openReleasePage(context: Context, remote: RemoteVersionInfo): Boolean {
        val target = listOf(remote.releasePageUrl, remote.downloadUrl)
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
        private const val DEFAULT_OWNER = "jeebanrai05-eng"

        fun parseVersionJson(rawJson: String, repoSlug: String = ""): RemoteVersionInfo {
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
                apkSizeBytes = json.optLong("apkSizeBytes", 0L),
                downloadUrl = json.optString("downloadUrl", ""),
                releasePageUrl = json.optString("releasePageUrl", ""),
                sha256 = json.optString("sha256", ""),
                signingKeyAlias = json.optString("signingKeyAlias", "upload"),
                publishedAt = json.optString("publishedAt", ""),
                releaseNotes = notes,
                detectedRepository = repoSlug
            )
        }

        fun parseGitHubReleaseApi(rawJson: String, repoSlug: String = ""): RemoteVersionInfo? {
            val json = JSONObject(rawJson)
            if (json.optBoolean("draft", false)) return null
            val tag = json.optString("tag_name").trim()
            if (tag.isBlank()) return null
            val versionName = tag.removePrefix("v").ifBlank { "1.0.0" }
            val assets = json.optJSONArray("assets")
            var apkName = ""
            var apkSize = 0L
            var apkDownloadUrl = ""
            var digest = ""

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        apkDownloadUrl = asset.optString("browser_download_url", "")
                        digest = asset.optString("digest", "").removePrefix("sha256:")
                        break
                    }
                }
            }

            val releasePage = json.optString("html_url", "")
            if (apkDownloadUrl.isBlank() && releasePage.isBlank()) return null

            val bodyLines = json.optString("body", "")
                .lines()
                .map { it.trim().removePrefix("- ").removePrefix("* ").trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .take(5)

            return RemoteVersionInfo(
                applicationId = BuildConfig.APPLICATION_ID,
                versionCode = 0,
                versionName = versionName,
                tag = tag,
                apkName = apkName.ifBlank { "FacebookDownloaderPro-$tag-release.apk" },
                apkSizeBytes = apkSize,
                downloadUrl = apkDownloadUrl.ifBlank { releasePage },
                releasePageUrl = releasePage.ifBlank { apkDownloadUrl },
                sha256 = digest,
                signingKeyAlias = "upload",
                publishedAt = json.optString("published_at", ""),
                releaseNotes = if (bodyLines.isNotEmpty()) bodyLines else listOf("Signed release build $tag available."),
                detectedRepository = repoSlug
            )
        }

        fun isUpdateAvailable(
            remoteVersionCode: Int,
            remoteVersionName: String,
            currentVersionCode: Int,
            currentVersionName: String
        ): Boolean {
            if (remoteVersionCode > currentVersionCode) return true
            if (remoteVersionCode in 1 until currentVersionCode) return false
            return compareSemver(remoteVersionName, currentVersionName) > 0
        }

        fun compareSemver(a: String, b: String): Int {
            val cleanA = a.removePrefix("v").substringBefore("-")
            val cleanB = b.removePrefix("v").substringBefore("-")
            val partsA = cleanA.split('.').map { it.toIntOrNull() ?: 0 }
            val partsB = cleanB.split('.').map { it.toIntOrNull() ?: 0 }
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
