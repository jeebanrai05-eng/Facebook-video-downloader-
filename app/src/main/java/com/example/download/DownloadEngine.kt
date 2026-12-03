package com.example.download

import android.content.Context
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.webkit.CookieManager
import androidx.core.content.ContextCompat
import com.example.core.FormatUtils
import com.example.core.LocalMediaInspector
import com.example.core.MediaDeleteResult
import com.example.core.MediaStoreExporter
import com.example.data.MediaRepository
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.InspectedMedia
import com.example.data.model.VideoStreamInfo
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.EngineSettings
import com.example.network.VideoStreamExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadEngine(
    private val context: Context,
    private val repository: MediaRepository,
    private val preferencesRepository: AppPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedByUser = ConcurrentHashMap.newKeySet<String>()
    private val pausedByNetwork = ConcurrentHashMap.newKeySet<String>()

    private val _settings = MutableStateFlow(EngineSettings())
    val settings: StateFlow<EngineSettings> = _settings.asStateFlow()

    private val _isNetworkConnected = MutableStateFlow(true)
    val isNetworkConnected: StateFlow<Boolean> = _isNetworkConnected.asStateFlow()

    private val downloadsDir: File by lazy {
        File(context.filesDir, "downloads").apply { mkdirs() }
    }

    init {
        scope.launch {
            preferencesRepository.settingsFlow.collectLatest { latest ->
                _settings.value = latest
                scheduleNextQueuedItems()
            }
        }
        registerNetworkMonitor()
        recoverInterruptedOnBoot()
    }

    private fun recoverInterruptedOnBoot() {
        scope.launch {
            val pending = repository.getPendingItems()
            for (item in pending) {
                if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.VERIFYING) {
                    repository.updateStatus(item.id, DownloadStatus.QUEUED, null)
                }
            }
            scheduleNextQueuedItems()
        }
    }

    private fun registerNetworkMonitor() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        _isNetworkConnected.value = isNetworkCurrentlyAvailable(cm)

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isNetworkConnected.value = true
                if (_settings.value.autoResumeOnNetworkRecovery) {
                    val toResume = pausedByNetwork.toList()
                    pausedByNetwork.clear()
                    scope.launch {
                        for (id in toResume) {
                            val item = repository.getById(id)
                            if (item != null && item.status == DownloadStatus.PAUSED) {
                                repository.updateStatus(id, DownloadStatus.QUEUED, null)
                            }
                        }
                        scheduleNextQueuedItems()
                    }
                }
            }

            override fun onLost(network: Network) {
                _isNetworkConnected.value = isNetworkCurrentlyAvailable(cm)
            }
        })
    }

    private fun isNetworkCurrentlyAvailable(cm: ConnectivityManager): Boolean {
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun enqueue(media: InspectedMedia, stream: VideoStreamInfo) {
        scope.launch {
            val item = repository.enqueueDownload(media, stream)
            val partFile = File(downloadsDir, "${item.id}.${item.fileExtension}.part")
            repository.upsert(item.copy(partFilePath = partFile.absolutePath))
            startForegroundServiceIfNeeded()
            scheduleNextQueuedItems()
        }
    }

    fun pause(id: String) {
        pausedByUser.add(id)
        pausedByNetwork.remove(id)
        activeJobs.remove(id)?.cancel()
        scope.launch {
            repository.updateStatus(id, DownloadStatus.PAUSED, null)
            scheduleNextQueuedItems()
        }
    }

    fun resume(id: String) {
        pausedByUser.remove(id)
        pausedByNetwork.remove(id)
        scope.launch {
            repository.updateStatus(id, DownloadStatus.QUEUED, null)
            startForegroundServiceIfNeeded()
            scheduleNextQueuedItems()
        }
    }

    fun retry(id: String) {
        pausedByUser.remove(id)
        pausedByNetwork.remove(id)
        scope.launch {
            repository.updateStatus(id, DownloadStatus.QUEUED, null)
            startForegroundServiceIfNeeded()
            scheduleNextQueuedItems()
        }
    }

    fun cancelAndDelete(id: String) {
        pausedByUser.remove(id)
        pausedByNetwork.remove(id)
        activeJobs.remove(id)?.cancel()
        scope.launch {
            deleteItemPermanently(id)
            scheduleNextQueuedItems()
        }
    }

    suspend fun deleteItemPermanently(id: String): MediaDeleteResult {
        pausedByUser.remove(id)
        pausedByNetwork.remove(id)
        activeJobs.remove(id)?.cancel()

        val item = repository.getById(id) ?: return MediaDeleteResult.Deleted
        val result = MediaStoreExporter.deleteMediaFromDevice(
            context = context,
            itemId = item.id,
            localFilePath = item.localFilePath,
            partFilePath = item.partFilePath,
            mediaStoreUri = item.mediaStoreUri
        )
        if (result is MediaDeleteResult.Deleted) {
            repository.deleteById(id)
        }
        return result
    }

    suspend fun completePendingDelete(id: String) {
        repository.deleteById(id)
        scheduleNextQueuedItems()
    }

    private fun scheduleNextQueuedItems() {
        scope.launch {
            val maxSlots = _settings.value.maxConcurrentDownloads
            val runningCount = activeJobs.count { it.value.isActive }
            val availableSlots = (maxSlots - runningCount).coerceAtLeast(0)
            if (availableSlots == 0) return@launch

            val pending = repository.getPendingItems()
                .filter { it.status == DownloadStatus.QUEUED }
                .sortedBy { it.createdAtMs }

            if (pending.isEmpty()) return@launch

            if (_settings.value.wifiOnlyDownloads && !isOnWifi()) {
                for (item in pending) {
                    repository.updateStatus(
                        item.id,
                        DownloadStatus.PAUSED,
                        "Waiting for Wi-Fi connection"
                    )
                    pausedByNetwork.add(item.id)
                }
                return@launch
            }

            pending.take(availableSlots).forEach { item ->
                if (!activeJobs.containsKey(item.id)) {
                    val job = scope.launch { executeDownload(item.id) }
                    activeJobs[item.id] = job
                }
            }
        }
    }

    private suspend fun executeDownload(id: String) {
        try {
            val item = repository.getById(id) ?: return
            if (pausedByUser.contains(id)) return

            val partFile = item.partFilePath?.let { File(it) }
                ?: File(downloadsDir, "${item.id}.${item.fileExtension}.part")
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val canResume = existingBytes > 0L && item.supportsRange

            val reqBuilder = Request.Builder()
                .url(item.streamUrl)
                .header("User-Agent", VideoStreamExtractor.DESKTOP_USER_AGENT)
            val cookies = runCatching { CookieManager.getInstance().getCookie(item.streamUrl) }.getOrNull()
            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
            }
            if (canResume) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
                if (!item.eTag.isNullOrBlank()) {
                    reqBuilder.header("If-Range", item.eTag)
                }
            }

            repository.updateProgress(
                id = id,
                downloadedBytes = if (canResume) existingBytes else 0L,
                totalBytes = item.totalBytes,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                status = DownloadStatus.DOWNLOADING
            )

            val response = okHttpClient.newCall(reqBuilder.build()).execute()
            response.use { res ->
                if (!res.isSuccessful && res.code != 206) {
                    throw IOException("HTTP ${res.code} ${res.message}")
                }

                val isPartial = res.code == 206
                val contentRangeTotal = res.header("Content-Range")
                    ?.substringAfter('/')
                    ?.toLongOrNull()
                    ?: -1L
                val contentLen = res.header("Content-Length")?.toLongOrNull() ?: -1L
                val totalBytes = when {
                    isPartial && contentRangeTotal > 0L -> contentRangeTotal
                    isPartial && contentLen > 0L -> existingBytes + contentLen
                    contentLen > 0L -> contentLen
                    else -> item.totalBytes
                }

                val appendMode = isPartial && existingBytes > 0L
                var downloaded = if (appendMode) existingBytes else 0L
                if (!appendMode && partFile.exists()) {
                    partFile.delete()
                }

                val body = res.body ?: throw IOException("Empty response body")
                val detectedMime = res.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.takeIf { it.startsWith("video/") }
                    ?: item.mimeType
                val detectedExt = VideoStreamExtractor.detectExtension(detectedMime, item.streamUrl)

                val buffer = ByteArray(64 * 1024)
                var windowBytes = 0L
                var windowStartNs = System.nanoTime()

                FileOutputStream(partFile, appendMode).use { fos ->
                    body.byteStream().use { input ->
                        while (true) {
                            if (pausedByUser.contains(id)) {
                                throw CancellationException("Paused by user")
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            fos.write(buffer, 0, read)
                            downloaded += read
                            windowBytes += read

                            val nowNs = System.nanoTime()
                            val elapsedNs = nowNs - windowStartNs
                            if (elapsedNs >= 450_000_000L) {
                                val speedBps = (windowBytes * 1_000_000_000L) / elapsedNs
                                val remaining = if (totalBytes > downloaded && speedBps > 0L) {
                                    (totalBytes - downloaded) / speedBps
                                } else -1L
                                repository.updateProgress(
                                    id = id,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speedBps,
                                    etaSeconds = remaining,
                                    status = DownloadStatus.DOWNLOADING
                                )
                                windowBytes = 0L
                                windowStartNs = nowNs
                            }
                        }
                        fos.flush()
                    }
                }

                // Verification phase: exact size check, SHA-256 checksum, container integrity check
                repository.updateProgress(
                    id = id,
                    downloadedBytes = downloaded,
                    totalBytes = if (totalBytes > 0L) totalBytes else downloaded,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    status = DownloadStatus.VERIFYING
                )

                if (totalBytes > 0L && downloaded != totalBytes) {
                    throw IOException("Incomplete download ($downloaded / $totalBytes bytes)")
                }

                val finalFileName = "${FormatUtils.sanitizeFileName(item.title)}_${item.id.take(6)}.$detectedExt"
                val finalFile = File(downloadsDir, finalFileName)
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                val sha256 = computeSha256(finalFile)
                val containerValid = verifyMediaContainer(finalFile)
                val (realW, realH, realFps) = LocalMediaInspector.inspectLocalFileMetadata(finalFile)

                val galleryUri = if (_settings.value.autoExportToGallery) {
                    MediaStoreExporter.exportVideoToGallery(
                        context = context,
                        sourceFile = finalFile,
                        displayName = finalFileName,
                        mimeType = detectedMime
                    )
                } else null

                val posterPath = LocalMediaInspector.extractAndSavePosterThumbnail(
                    context = context,
                    id = item.id,
                    localFilePath = finalFile.absolutePath,
                    contentUri = galleryUri
                )

                val updated = item.copy(
                    thumbnailUrl = posterPath ?: item.thumbnailUrl,
                    width = if (realW > 0) realW else item.width,
                    height = if (realH > 0) realH else item.height,
                    fps = if (realFps > 0f) realFps else item.fps,
                    fileExtension = detectedExt,
                    mimeType = detectedMime,
                    totalBytes = finalFile.length(),
                    downloadedBytes = finalFile.length(),
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    statusName = DownloadStatus.COMPLETED.name,
                    errorMessage = null,
                    partFilePath = null,
                    localFilePath = finalFile.absolutePath,
                    mediaStoreUri = galleryUri?.toString(),
                    sha256Checksum = sha256,
                    integrityVerified = containerValid && sha256 != null,
                    completedAtMs = System.currentTimeMillis()
                )
                repository.upsert(updated)
            }
        } catch (_: CancellationException) {
            if (pausedByUser.contains(id)) {
                repository.updateStatus(id, DownloadStatus.PAUSED, null)
            }
        } catch (err: Exception) {
            val isNetworkFailure = err is IOException && !_isNetworkConnected.value
            if (isNetworkFailure && _settings.value.autoResumeOnNetworkRecovery) {
                pausedByNetwork.add(id)
                repository.updateStatus(
                    id,
                    DownloadStatus.PAUSED,
                    "Network interrupted • Waiting to resume"
                )
            } else {
                repository.updateStatus(
                    id,
                    DownloadStatus.FAILED,
                    err.localizedMessage ?: "Download failed"
                )
            }
        } finally {
            activeJobs.remove(id)
            scheduleNextQueuedItems()
        }
    }

    private fun verifyMediaContainer(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var hasVideo = false
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    hasVideo = true
                    break
                }
            }
            hasVideo
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun startForegroundServiceIfNeeded() {
        val intent = Intent(context, DownloadForegroundService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
