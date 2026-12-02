package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.core.LocalMediaInspector
import com.example.core.SigningInfoInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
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

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : UpdateDownloadState()
    data object Verifying : UpdateDownloadState()
    data class NeedsInstallPermission(val apkFilePath: String) : UpdateDownloadState()
    data class ReadyToInstall(
        val apkFilePath: String,
        val signingMatchesInstalled: Boolean,
        val isInstalledDebugSigned: Boolean
    ) : UpdateDownloadState()
    data class InstallerLaunched(val apkFilePath: String) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

class AppUpdateChecker(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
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
                resolved = enrichWithLiveReleaseAssetIfNeeded(fromReleaseAsset, repo)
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
                resolved = enrichWithLiveReleaseAssetIfNeeded(fromMainBranch, repo)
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

    suspend fun downloadAndVerifyUpdate(
        context: Context,
        remote: RemoteVersionInfo,
        onState: (UpdateDownloadState) -> Unit
    ): UpdateDownloadState = withContext(Dispatchers.IO) {
        val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
        // Keep storage tidy by removing old cached APKs
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.name.endsWith(".apk") || existing.name.endsWith(".part")) {
                existing.delete()
            }
        }

        val resolvedRemote = enrichWithLiveReleaseAssetIfNeeded(remote, remote.detectedRepository)
        val directUrls = buildList {
            if (isDirectApkUrl(resolvedRemote.downloadUrl)) add(resolvedRemote.downloadUrl)
            if (isDirectApkUrl(remote.downloadUrl) && remote.downloadUrl != resolvedRemote.downloadUrl) {
                add(remote.downloadUrl)
            }
        }

        if (directUrls.isEmpty()) {
            val err = UpdateDownloadState.Error(
                "No signed APK asset was attached to release ${remote.tag.ifBlank { "v${remote.versionName}" }} yet."
            )
            onState(err)
            return@withContext err
        }

        val safeTag = resolvedRemote.tag.ifBlank { "v${resolvedRemote.versionName}" }
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        val partFile = File(updatesDir, "FacebookDownloaderPro-$safeTag.apk.part")
        val finalApk = File(updatesDir, "FacebookDownloaderPro-$safeTag.apk")

        var lastError = "Failed to download release APK."
        var downloadedOk = false

        for (apkUrl in directUrls) {
            onState(
                UpdateDownloadState.Downloading(
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = resolvedRemote.apkSizeBytes.coerceAtLeast(0L),
                    speedBytesPerSec = 0L
                )
            )
            val request = Request.Builder()
                .url(apkUrl)
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                .header("User-Agent", "FacebookDownloaderPro/${BuildConfig.VERSION_NAME}")
                .build()

            val attemptResult = runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "Release server returned HTTP ${response.code}."
                        return@use false
                    }
                    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                    if (contentType.contains("text/html")) {
                        lastError = "Release APK asset is still building or unavailable."
                        return@use false
                    }
                    val body = response.body ?: run {
                        lastError = "Empty response from release server."
                        return@use false
                    }
                    val contentLength = body.contentLength().let {
                        if (it > 0L) it else resolvedRemote.apkSizeBytes.coerceAtLeast(0L)
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var totalRead = 0L
                            var windowBytes = 0L
                            var windowStartNs = System.nanoTime()
                            var lastEmitNs = windowStartNs
                            var speedBps = 0L

                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                if (totalRead == 0L && read >= 2) {
                                    // Verify ZIP/APK magic bytes ('P','K') so an HTML page is never written as APK
                                    if (buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                                        lastError = "Release file is not a valid Android APK package."
                                        return@use false
                                    }
                                }
                                output.write(buffer, 0, read)
                                totalRead += read
                                windowBytes += read

                                val nowNs = System.nanoTime()
                                val windowElapsedNs = nowNs - windowStartNs
                                if (windowElapsedNs >= 350_000_000L) {
                                    speedBps = (windowBytes * 1_000_000_000L) / windowElapsedNs
                                    windowBytes = 0L
                                    windowStartNs = nowNs
                                }
                                if (nowNs - lastEmitNs >= 120_000_000L || (contentLength > 0L && totalRead >= contentLength)) {
                                    val progress = if (contentLength > 0L) {
                                        (totalRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                    onState(
                                        UpdateDownloadState.Downloading(
                                            progress = progress,
                                            downloadedBytes = totalRead,
                                            totalBytes = contentLength,
                                            speedBytesPerSec = speedBps
                                        )
                                    )
                                    lastEmitNs = nowNs
                                }
                            }
                            output.flush()
                        }
                    }
                    partFile.exists() && partFile.length() > 1024L
                }
            }.getOrElse { err ->
                lastError = err.localizedMessage ?: "Network error while downloading update."
                false
            }

            if (attemptResult) {
                downloadedOk = true
                break
            } else {
                partFile.delete()
            }
        }

        if (!downloadedOk) {
            val err = UpdateDownloadState.Error(lastError)
            onState(err)
            return@withContext err
        }

        if (finalApk.exists()) finalApk.delete()
        if (!partFile.renameTo(finalApk)) {
            partFile.copyTo(finalApk, overwrite = true)
            partFile.delete()
        }

        onState(UpdateDownloadState.Verifying)

        if (resolvedRemote.sha256.isNotBlank()) {
            val computedSha = LocalMediaInspector.computeFileSha256(finalApk)
            if (computedSha == null || !computedSha.equals(resolvedRemote.sha256, ignoreCase = true)) {
                finalApk.delete()
                val err = UpdateDownloadState.Error(
                    "Update verification failed: SHA-256 checksum mismatch."
                )
                onState(err)
                return@withContext err
            }
        }

        val compat = SigningInfoInspector.verifyArchiveCompatibility(context, finalApk.absolutePath)
        if (!compat.packageMatches) {
            finalApk.delete()
            val err = UpdateDownloadState.Error(
                compat.errorReason ?: "Update APK is incompatible with this app."
            )
            onState(err)
            return@withContext err
        }

        if (!compat.signingMatches) {
            val mismatchState = UpdateDownloadState.ReadyToInstall(
                apkFilePath = finalApk.absolutePath,
                signingMatchesInstalled = false,
                isInstalledDebugSigned = compat.isInstalledDebugSigned
            )
            onState(mismatchState)
            return@withContext mismatchState
        }

        if (!canInstallPackages(context)) {
            val permState = UpdateDownloadState.NeedsInstallPermission(finalApk.absolutePath)
            onState(permState)
            return@withContext permState
        }

        val launched = launchApkInstaller(context, finalApk.absolutePath)
        val resultState = if (launched) {
            UpdateDownloadState.InstallerLaunched(finalApk.absolutePath)
        } else {
            UpdateDownloadState.ReadyToInstall(
                apkFilePath = finalApk.absolutePath,
                signingMatchesInstalled = true,
                isInstalledDebugSigned = compat.isInstalledDebugSigned
            )
        }
        onState(resultState)
        resultState
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun buildAppDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchApkInstaller(context: Context, apkFilePath: String): Boolean {
        val file = File(apkFilePath)
        if (!file.exists() || file.length() == 0L) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun enrichWithLiveReleaseAssetIfNeeded(
        info: RemoteVersionInfo,
        repoSlug: String
    ): RemoteVersionInfo {
        val repo = repoSlug.ifBlank { info.detectedRepository }
        if (repo.isBlank()) return info
        val alreadyHasDirectApkAndSha = isDirectApkUrl(info.downloadUrl) &&
            info.sha256.isNotBlank() &&
            info.apkSizeBytes > 0L
        if (alreadyHasDirectApkAndSha) return info

        val tagEndpoint = if (info.tag.isNotBlank()) {
            "https://api.github.com/repos/$repo/releases/tags/${info.tag}"
        } else {
            "https://api.github.com/repos/$repo/releases/latest"
        }
        val apiJson = fetchJson(tagEndpoint) ?: fetchJson("https://api.github.com/repos/$repo/releases/latest")
        val apiParsed = apiJson?.let { runCatching { parseGitHubReleaseApi(it, repo) }.getOrNull() }
            ?: return info

        val resolvedUrl = if (isDirectApkUrl(apiParsed.downloadUrl)) apiParsed.downloadUrl else info.downloadUrl
        return info.copy(
            downloadUrl = resolvedUrl,
            apkName = apiParsed.apkName.ifBlank { info.apkName },
            apkSizeBytes = if (apiParsed.apkSizeBytes > 0L) apiParsed.apkSizeBytes else info.apkSizeBytes,
            sha256 = info.sha256.ifBlank { apiParsed.sha256 },
            detectedRepository = repo
        )
    }

    private fun resolveCandidateRepositories(): List<String> {
        val candidates = linkedSetOf<String>()
        val bakedRepo = BuildConfig.GITHUB_REPOSITORY.trim()
        if (bakedRepo.contains("/")) {
            candidates.add(bakedRepo)
        }

        val owner = bakedRepo.substringBefore("/", "").ifBlank { DEFAULT_OWNER }
        val discovered = discoverOwnerRepositories(owner)
        candidates.addAll(discovered)

        candidates.add("$DEFAULT_OWNER/Facebook-video-downloader-")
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

    private fun isDirectApkUrl(url: String): Boolean {
        return url.startsWith("https://") &&
            (url.substringBefore('?').endsWith(".apk", ignoreCase = true) ||
                url.contains("/releases/download/", ignoreCase = true))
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
            if (apkDownloadUrl.isBlank()) return null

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
                downloadUrl = apkDownloadUrl,
                releasePageUrl = releasePage,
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
