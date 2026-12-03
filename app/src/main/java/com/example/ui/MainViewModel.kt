package com.example.ui

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FacebookDownloaderApp
import com.example.core.DeviceCapabilitiesInspector
import com.example.core.DeviceMediaCapabilities
import com.example.core.LocalMediaInspector
import com.example.core.MediaDeleteResult
import com.example.core.SocialShareHelper
import com.example.core.SocialShareOutcome
import com.example.core.SocialShareTarget
import com.example.data.local.DownloadItemEntity
import com.example.data.model.InspectedMedia
import com.example.data.model.VideoStreamInfo
import com.example.data.preferences.EngineSettings
import com.example.data.preferences.ThemeMode
import com.example.editor.TrimExportState
import com.example.editor.VideoTimelineInspection
import com.example.network.ExtractionResult
import com.example.update.RemoteVersionInfo
import com.example.update.UpdateCheckStage
import com.example.update.UpdateCheckState
import com.example.update.UpdateDownloadState
import com.example.update.UpdateNotifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class AnalysisUiState {
    data object Idle : AnalysisUiState()
    data class Loading(val url: String) : AnalysisUiState()
    data class Ready(
        val media: InspectedMedia,
        val selectedStreamId: String
    ) : AnalysisUiState()
    data class Error(
        val message: String,
        val showBrowserHelperHint: Boolean
    ) : AnalysisUiState()
}

data class EditorUiState(
    val sourceUri: Uri? = null,
    val sourceEntity: DownloadItemEntity? = null,
    val sourceTitle: String = "",
    val inspection: VideoTimelineInspection? = null,
    val isLoadingTimeline: Boolean = false,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val exportState: TrimExportState = TrimExportState.Idle
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FacebookDownloaderApp
    private val repository = app.repository
    private val downloadEngine = app.downloadEngine
    private val streamExtractor = app.streamExtractor
    private val preferencesRepository = app.preferencesRepository
    private val trimEngine = app.trimEngine
    private val updateChecker = app.updateChecker

    val deviceCapabilities: DeviceMediaCapabilities = DeviceCapabilitiesInspector.inspect(application)

    val activeQueue: StateFlow<List<DownloadItemEntity>> = repository.activeQueue
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedVideos: StateFlow<List<DownloadItemEntity>> = repository.completedVideos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val engineSettings: StateFlow<EngineSettings> = preferencesRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EngineSettings())

    val isNetworkConnected: StateFlow<Boolean> = downloadEngine.isNetworkConnected

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private val _dismissedUpdateTag = MutableStateFlow<String?>(null)
    val dismissedUpdateTag: StateFlow<String?> = _dismissedUpdateTag.asStateFlow()

    private val _pendingDeleteConsent = MutableStateFlow<Pair<String, IntentSender>?>(null)
    val pendingDeleteConsent: StateFlow<Pair<String, IntentSender>?> = _pendingDeleteConsent.asStateFlow()

    private var analysisJob: Job? = null
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null

    init {
        viewModelScope.launch {
            val result = updateChecker.autoDetectUpdates()
            if (result is UpdateCheckState.UpdateAvailable) {
                _updateState.value = result
                val lastNotified = preferencesRepository.settingsFlow.first().lastNotifiedUpdateTag
                if (lastNotified != result.remote.tag &&
                    UpdateNotifier.notifyUpdateAvailable(app, result.remote)
                ) {
                    preferencesRepository.setLastNotifiedUpdateTag(result.remote.tag)
                }
            }
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun clearUrlAndReset() {
        analysisJob?.cancel()
        _urlInput.value = ""
        _analysisState.value = AnalysisUiState.Idle
    }

    fun cancelAnalysis() {
        analysisJob?.cancel()
        _analysisState.value = AnalysisUiState.Idle
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun analyzeUrl(rawUrl: String = _urlInput.value) {
        val target = rawUrl.trim()
        if (target.isBlank()) {
            _analysisState.value = AnalysisUiState.Error(
                message = "Paste a Facebook video, Reel, Watch, or direct media URL to inspect quality.",
                showBrowserHelperHint = false
            )
            return
        }
        analysisJob?.cancel()
        _urlInput.value = target
        _analysisState.value = AnalysisUiState.Loading(target)
        analysisJob = viewModelScope.launch {
            when (val result = streamExtractor.inspectUrl(target)) {
                is ExtractionResult.Success -> {
                    val bestId = result.media.streams.firstOrNull()?.id.orEmpty()
                    _analysisState.value = AnalysisUiState.Ready(
                        media = result.media,
                        selectedStreamId = bestId
                    )
                }
                is ExtractionResult.Error -> {
                    _analysisState.value = AnalysisUiState.Error(
                        message = result.message,
                        showBrowserHelperHint = result.requiresBrowserAuth
                    )
                }
            }
        }
    }

    fun analyzeWebCapture(
        pageUrl: String,
        htmlContent: String,
        interceptedUrls: List<String>
    ) {
        analysisJob?.cancel()
        _urlInput.value = pageUrl
        _analysisState.value = AnalysisUiState.Loading(pageUrl)
        analysisJob = viewModelScope.launch {
            when (val result = streamExtractor.inspectHtmlCapture(pageUrl, htmlContent, interceptedUrls)) {
                is ExtractionResult.Success -> {
                    val bestId = result.media.streams.firstOrNull()?.id.orEmpty()
                    _analysisState.value = AnalysisUiState.Ready(
                        media = result.media,
                        selectedStreamId = bestId
                    )
                }
                is ExtractionResult.Error -> {
                    _analysisState.value = AnalysisUiState.Error(
                        message = result.message,
                        showBrowserHelperHint = true
                    )
                }
            }
        }
    }

    fun selectStreamQuality(streamId: String) {
        val current = _analysisState.value
        if (current is AnalysisUiState.Ready) {
            _analysisState.value = current.copy(selectedStreamId = streamId)
        }
    }

    fun startSelectedDownload() {
        val current = _analysisState.value as? AnalysisUiState.Ready ?: return
        val stream: VideoStreamInfo = current.media.streams
            .firstOrNull { it.id == current.selectedStreamId }
            ?: current.media.streams.firstOrNull()
            ?: return
        downloadEngine.enqueue(current.media, stream)
        _statusBanner.value = "Queued ${stream.tierLabel} (${stream.hdrFormat.badge}) download"
    }

    fun pauseDownload(id: String) = downloadEngine.pause(id)
    fun resumeDownload(id: String) = downloadEngine.resume(id)
    fun retryDownload(id: String) = downloadEngine.retry(id)
    fun cancelOrDeleteItem(id: String) = downloadEngine.cancelAndDelete(id)

    fun requestPermanentDelete(item: DownloadItemEntity) {
        viewModelScope.launch {
            when (val result = downloadEngine.deleteItemPermanently(item.id)) {
                is MediaDeleteResult.Deleted -> {
                    _statusBanner.value = "Permanently deleted \"${item.title}\" from Library and device Gallery."
                }
                is MediaDeleteResult.RequiresUserConsent -> {
                    _pendingDeleteConsent.value = item.id to result.intentSender
                }
                is MediaDeleteResult.Error -> {
                    _statusBanner.value = result.message
                }
            }
        }
    }

    fun onDeleteConsentResult(granted: Boolean) {
        val pending = _pendingDeleteConsent.value ?: return
        _pendingDeleteConsent.value = null
        if (granted) {
            viewModelScope.launch {
                downloadEngine.completePendingDelete(pending.first)
                _statusBanner.value = "Permanently deleted video from device storage and Gallery."
            }
        } else {
            _statusBanner.value = "Gallery delete cancelled."
        }
    }

    fun shareVideoToFacebook(item: DownloadItemEntity) = launchSocialShare(item, SocialShareTarget.FACEBOOK)

    fun shareVideoToTikTok(item: DownloadItemEntity) = launchSocialShare(item, SocialShareTarget.TIKTOK)

    fun shareVideoViaSheet(item: DownloadItemEntity) {
        if (SocialShareHelper.shareViaSystemSheet(app, item) is SocialShareOutcome.Failed) {
            _statusBanner.value = "Video file is no longer available on device."
        }
    }

    private fun launchSocialShare(item: DownloadItemEntity, target: SocialShareTarget) {
        when (val outcome = SocialShareHelper.shareToTargetApp(app, item, target)) {
            is SocialShareOutcome.LaunchedDirect -> Unit
            is SocialShareOutcome.LaunchedChooserFallback -> {
                _statusBanner.value = "${outcome.missingAppName} app not found — choose an app to post."
            }
            is SocialShareOutcome.Failed -> {
                _statusBanner.value = outcome.reason
            }
        }
    }

    fun importLocalVideoUri(uri: Uri, openInEditor: Boolean = false) {
        viewModelScope.launch {
            val entity = LocalMediaInspector.inspectContentUri(app, uri)
            if (entity == null) {
                _statusBanner.value = "Could not inspect selected video format."
                return@launch
            }
            repository.upsert(entity)
            _statusBanner.value = "Imported ${entity.title} (${entity.width}x${entity.height} • ${entity.hdrFormat.badge})"
            if (openInEditor) {
                loadVideoIntoEditor(entity)
            }
        }
    }

    fun loadVideoIntoEditor(entity: DownloadItemEntity) {
        val uri = entity.localFilePath?.let { path ->
            val f = java.io.File(path)
            if (f.exists()) Uri.fromFile(f) else null
        } ?: entity.mediaStoreUri?.let { Uri.parse(it) }
            ?: return

        _editorState.value = EditorUiState(
            sourceUri = uri,
            sourceEntity = entity,
            sourceTitle = entity.title,
            isLoadingTimeline = true,
            exportState = TrimExportState.Idle
        )

        viewModelScope.launch {
            val inspection = trimEngine.extractTimelineFrames(uri, frameCount = 12)
            _editorState.value = _editorState.value.copy(
                inspection = inspection,
                isLoadingTimeline = false,
                startMs = 0L,
                endMs = inspection.durationMs
            )
        }
    }

    fun loadPickedUriIntoEditor(uri: Uri) {
        viewModelScope.launch {
            val entity = LocalMediaInspector.inspectContentUri(app, uri)
            if (entity != null) {
                repository.upsert(entity)
                loadVideoIntoEditor(entity)
            } else {
                _editorState.value = EditorUiState(
                    sourceUri = uri,
                    sourceTitle = "Device Video",
                    isLoadingTimeline = true
                )
                val inspection = trimEngine.extractTimelineFrames(uri, frameCount = 12)
                _editorState.value = _editorState.value.copy(
                    inspection = inspection,
                    isLoadingTimeline = false,
                    startMs = 0L,
                    endMs = inspection.durationMs
                )
            }
        }
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        val duration = _editorState.value.inspection?.durationMs ?: return
        val clampedStart = startMs.coerceIn(0L, (endMs - 100L).coerceAtLeast(0L))
        val clampedEnd = endMs.coerceIn((clampedStart + 100L).coerceAtMost(duration), duration)
        _editorState.value = _editorState.value.copy(
            startMs = clampedStart,
            endMs = clampedEnd,
            exportState = TrimExportState.Idle
        )
    }

    fun exportTrimmedVideo() {
        val state = _editorState.value
        val uri = state.sourceUri ?: return
        val inspection = state.inspection ?: return
        val entity = state.sourceEntity

        _editorState.value = state.copy(
            exportState = TrimExportState.Exporting(0f, "Initializing hardware pipeline...")
        )

        viewModelScope.launch {
            val result = trimEngine.trimAndExport(
                sourceUri = uri,
                sourceTitle = state.sourceTitle.ifBlank { "Video" },
                sourceWidth = inspection.width,
                sourceHeight = inspection.height,
                sourceFps = inspection.fps,
                sourceHdr = inspection.hdrFormat,
                sourceVideoCodec = entity?.videoCodec ?: "H.264 / HEVC",
                sourceAudioCodec = entity?.audioCodec ?: "AAC",
                startMs = state.startMs,
                endMs = state.endMs,
                onProgress = { pct ->
                    _editorState.value = _editorState.value.copy(
                        exportState = TrimExportState.Exporting(
                            progress = pct,
                            statusText = "Lossless HDR trim • ${(pct * 100).toInt()}%"
                        )
                    )
                }
            )
            result.onSuccess { exported ->
                repository.upsert(exported)
                _editorState.value = _editorState.value.copy(
                    exportState = TrimExportState.Completed(exported)
                )
                _statusBanner.value = "Trimmed clip saved without watermark to Movies/FacebookDownloaderPro"
            }.onFailure { err ->
                _editorState.value = _editorState.value.copy(
                    exportState = TrimExportState.Error(err.localizedMessage ?: "Export failed on this codec/device")
                )
            }
        }
    }

    fun checkForUpdates() {
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            _dismissedUpdateTag.value = null
            _updateState.value = UpdateCheckState.Checking(UpdateCheckStage.LOCATING_CHANNEL)
            val result = updateChecker.autoDetectUpdates { stage ->
                _updateState.value = UpdateCheckState.Checking(stage)
            }
            _updateState.value = result
            if (result is UpdateCheckState.UpdateAvailable) {
                if (UpdateNotifier.notifyUpdateAvailable(app, result.remote)) {
                    preferencesRepository.setLastNotifiedUpdateTag(result.remote.tag)
                }
            }
        }
    }

    fun notifyPendingUpdateIfPermitted() {
        val available = _updateState.value as? UpdateCheckState.UpdateAvailable ?: return
        viewModelScope.launch {
            if (UpdateNotifier.notifyUpdateAvailable(app, available.remote)) {
                preferencesRepository.setLastNotifiedUpdateTag(available.remote.tag)
            }
        }
    }

    fun reopenUpdatePrompt() {
        _dismissedUpdateTag.value = null
    }

    fun dismissUpdateDialog(tag: String) {
        _dismissedUpdateTag.value = tag
    }

    fun startInAppUpdate(remote: RemoteVersionInfo) {
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            updateChecker.downloadAndVerifyUpdate(app, remote) { state ->
                _updateDownloadState.value = state
            }
        }
    }

    fun installDownloadedApk(apkFilePath: String) {
        if (!updateChecker.canInstallPackages(app)) {
            _updateDownloadState.value = UpdateDownloadState.NeedsInstallPermission(apkFilePath)
            return
        }
        if (updateChecker.launchApkInstaller(app, apkFilePath)) {
            _updateDownloadState.value = UpdateDownloadState.InstallerLaunched(apkFilePath)
        } else {
            _statusBanner.value = "Could not start Android package installer."
        }
    }

    fun buildInstallPermissionIntent() = updateChecker.buildInstallPermissionIntent(app)

    fun buildAppDetailsIntent() = updateChecker.buildAppDetailsIntent(app)

    fun canInstallPackages(): Boolean = updateChecker.canInstallPackages(app)

    fun setMaxConcurrentDownloads(count: Int) {
        viewModelScope.launch { preferencesRepository.setMaxConcurrentDownloads(count) }
    }

    fun setAutoResumeOnNetworkRecovery(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoResumeOnNetworkRecovery(enabled) }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setWifiOnlyDownloads(enabled) }
    }

    fun setAutoExportToGallery(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoExportToGallery(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }
}
