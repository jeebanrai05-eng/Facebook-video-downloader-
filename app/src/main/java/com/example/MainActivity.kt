package com.example

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.DownloadItemEntity
import com.example.data.model.DownloadStatus
import com.example.network.VideoStreamExtractor
import com.example.ui.MainViewModel
import com.example.ui.components.UpdateReleaseSheet
import com.example.ui.components.WaveBackdropBackground
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.theme.FacebookDownloaderProTheme
import com.example.ui.theme.LocalAppColors
import com.example.update.RemoteVersionInfo
import com.example.update.UpdateCheckState
import com.example.update.UpdateDownloadState
import com.example.update.UpdateNotifier

object AppRoutes {
    const val DOWNLOADER = "downloader"
    const val LIBRARY = "library"
    const val EDITOR = "editor"
    const val DIAGNOSTICS = "diagnostics"
    const val PLAYER = "player/{itemId}"

    fun playerRoute(itemId: String): String = "player/$itemId"
}

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private var isPlayerActive = false
    private var isInPipModeState by mutableStateOf(false)
    private var sharedUrlState by mutableStateOf<String?>(null)
    private var openUpdateSheetSignal by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val useNavRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            val mainViewModel: MainViewModel = viewModel()
            val engineSettings by mainViewModel.engineSettings.collectAsStateWithLifecycle()

            FacebookDownloaderProTheme(themeMode = engineSettings.themeMode) {
                FacebookDownloaderRoot(
                    useNavRail = useNavRail,
                    isInPipMode = isInPipModeState,
                    sharedUrl = sharedUrlState,
                    openUpdateSignal = openUpdateSheetSignal,
                    onConsumeSharedUrl = { sharedUrlState = null },
                    onConsumeOpenUpdateSignal = { openUpdateSheetSignal = false },
                    onPlayerRouteActive = { active -> isPlayerActive = active },
                    onPipEntered = { isInPipModeState = true },
                    viewModel = mainViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isPlayerActive && !isInPipModeState) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false) == true) {
            openUpdateSheetSignal = true
        }
        val action = intent?.action
        if (action == Intent.ACTION_SEND &&
            (intent.type == null || intent.type?.startsWith("text/") == true)
        ) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                ?: intent.getStringExtra(Intent.EXTRA_HTML_TEXT)?.trim()
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            if (!sharedText.isNullOrBlank()) {
                val extracted = VideoStreamExtractor.extractSharedUrl(sharedText) ?: sharedText
                sharedUrlState = extracted
            }
        }
    }
}

@Composable
private fun FacebookDownloaderRoot(
    useNavRail: Boolean,
    isInPipMode: Boolean,
    sharedUrl: String?,
    openUpdateSignal: Boolean,
    onConsumeSharedUrl: () -> Unit,
    onConsumeOpenUpdateSignal: () -> Unit,
    onPlayerRouteActive: (Boolean) -> Unit,
    onPipEntered: () -> Unit,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAppColors.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val activeQueue by viewModel.activeQueue.collectAsStateWithLifecycle()
    val completedVideos by viewModel.completedVideos.collectAsStateWithLifecycle()
    val engineSettings by viewModel.engineSettings.collectAsStateWithLifecycle()
    val isNetworkConnected by viewModel.isNetworkConnected.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val dismissedUpdateTag by viewModel.dismissedUpdateTag.collectAsStateWithLifecycle()

    val pendingDeleteConsent by viewModel.pendingDeleteConsent.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var manualUpdateSheetRemote by remember { mutableStateOf<RemoteVersionInfo?>(null) }
    var notificationsEnabled by remember { mutableStateOf(UpdateNotifier.hasNotificationPermission(context)) }
    var pendingInstallApkPath by remember { mutableStateOf<String?>(null) }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val apkPath = pendingInstallApkPath
        if (apkPath != null && viewModel.canInstallPackages()) {
            viewModel.installDownloadedApk(apkPath)
        }
        pendingInstallApkPath = null
    }

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDeleteConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingDeleteConsent) {
        val sender = pendingDeleteConsent?.second ?: return@LaunchedEffect
        deleteConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            navController.navigate(AppRoutes.DOWNLOADER) {
                popUpTo(AppRoutes.DOWNLOADER) { inclusive = false }
                launchSingleTop = true
            }
            viewModel.analyzeUrl(sharedUrl)
            onConsumeSharedUrl()
        }
    }

    LaunchedEffect(openUpdateSignal) {
        if (openUpdateSignal) {
            viewModel.reopenUpdatePrompt()
            val availableRemote = (updateState as? UpdateCheckState.UpdateAvailable)?.remote
            if (availableRemote != null) {
                manualUpdateSheetRemote = availableRemote
            } else {
                viewModel.checkForUpdates()
            }
            onConsumeOpenUpdateSignal()
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val isPlayerScreen = currentRoute?.startsWith("player") == true
    LaunchedEffect(isPlayerScreen) {
        onPlayerRouteActive(isPlayerScreen)
    }

    var openPickedInEditor by remember { mutableStateOf(false) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (openPickedInEditor) {
                viewModel.loadPickedUriIntoEditor(uri)
                navController.navigate(AppRoutes.EDITOR) {
                    launchSingleTop = true
                }
            } else {
                viewModel.importLocalVideoUri(uri, openInEditor = false)
            }
        }
    }

    val updateAlertPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted || UpdateNotifier.hasNotificationPermission(context)
        if (notificationsEnabled) {
            viewModel.notifyPendingUpdateIfPermitted()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !UpdateNotifier.hasNotificationPermission(context)
        ) {
            updateAlertPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted || UpdateNotifier.hasNotificationPermission(context)
        viewModel.startSelectedDownload()
    }

    fun triggerDownloadWithNotificationPermissionCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.startSelectedDownload()
    }

    val tabs = remember {
        listOf(
            NavTabItem(
                route = AppRoutes.DOWNLOADER,
                labelRes = R.string.nav_downloader,
                selectedIcon = Icons.Filled.Download,
                unselectedIcon = Icons.Outlined.Download,
                testTag = "nav_tab_downloader"
            ),
            NavTabItem(
                route = AppRoutes.LIBRARY,
                labelRes = R.string.nav_library,
                selectedIcon = Icons.Filled.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                testTag = "nav_tab_library"
            ),
            NavTabItem(
                route = AppRoutes.EDITOR,
                labelRes = R.string.nav_editor,
                selectedIcon = Icons.Filled.ContentCut,
                unselectedIcon = Icons.Outlined.ContentCut,
                testTag = "nav_tab_editor"
            ),
            NavTabItem(
                route = AppRoutes.DIAGNOSTICS,
                labelRes = R.string.nav_diagnostics,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_diagnostics"
            )
        )
    }

    val activeDownloadCount = activeQueue.count {
        it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.VERIFYING
    }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(AppRoutes.DOWNLOADER) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    WaveBackdropBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = if (isPlayerScreen) Color.Black else Color.Transparent,
            contentWindowInsets = if (isPlayerScreen) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail && !isPlayerScreen) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                        color = scheme.surface,
                        shadowElevation = if (accents.isDark) 0.dp else 12.dp,
                        tonalElevation = if (accents.isDark) 0.dp else 2.dp
                    ) {
                        NavigationBar(
                            containerColor = Color.Transparent,
                            contentColor = scheme.onSurface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
                                        if (tab.route == AppRoutes.LIBRARY && activeDownloadCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = scheme.primary, contentColor = scheme.onPrimary) {
                                                        Text("$activeDownloadCount")
                                                    }
                                                }
                                            ) {
                                                Icon(icon, contentDescription = stringResource(tab.labelRes))
                                            }
                                        } else {
                                            Icon(icon, contentDescription = stringResource(tab.labelRes))
                                        }
                                    },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = scheme.primary,
                                        selectedTextColor = scheme.primary,
                                        indicatorColor = scheme.primary.copy(alpha = 0.12f),
                                        unselectedIconColor = accents.textMuted,
                                        unselectedTextColor = accents.textMuted
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isPlayerScreen) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = scheme.surface,
                        contentColor = scheme.onSurface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    if (tab.route == AppRoutes.LIBRARY && activeDownloadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = scheme.primary, contentColor = scheme.onPrimary) {
                                                    Text("$activeDownloadCount")
                                                }
                                            }
                                        ) {
                                            Icon(icon, contentDescription = stringResource(tab.labelRes))
                                        }
                                    } else {
                                        Icon(icon, contentDescription = stringResource(tab.labelRes))
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = scheme.primary,
                                    selectedTextColor = scheme.primary,
                                    indicatorColor = scheme.surfaceVariant,
                                    unselectedIconColor = accents.textMuted,
                                    unselectedTextColor = accents.textMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = if (isPlayerScreen) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.widthIn(max = 880.dp).fillMaxSize()
                    }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.DOWNLOADER,
                    modifier = contentModifier
                ) {
                    composable(AppRoutes.DOWNLOADER) {
                        DownloaderScreen(
                            urlInput = urlInput,
                            analysisState = analysisState,
                            activeQueue = activeQueue,
                            capabilities = viewModel.deviceCapabilities,
                            onUrlChange = viewModel::updateUrlInput,
                            onAnalyze = { viewModel.analyzeUrl() },
                            onCancelAnalyze = viewModel::cancelAnalysis,
                            onClearUrl = viewModel::clearUrlAndReset,
                            onSelectStream = viewModel::selectStreamQuality,
                            onDownloadSelected = { triggerDownloadWithNotificationPermissionCheck() },
                            onPauseDownload = viewModel::pauseDownload,
                            onResumeDownload = viewModel::resumeDownload,
                            onRetryDownload = viewModel::retryDownload,
                            onCancelDownload = viewModel::cancelOrDeleteItem,
                            onWebCapture = viewModel::analyzeWebCapture,
                            onPickDeviceVideo = {
                                openPickedInEditor = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onNavigateToLibrary = { navigateTab(AppRoutes.LIBRARY) },
                            onOpenSettings = { navigateTab(AppRoutes.DIAGNOSTICS) }
                        )
                    }

                    composable(AppRoutes.LIBRARY) {
                        LibraryScreen(
                            activeQueue = activeQueue,
                            completedVideos = completedVideos,
                            isNetworkConnected = isNetworkConnected,
                            onPause = viewModel::pauseDownload,
                            onResume = viewModel::resumeDownload,
                            onRetry = viewModel::retryDownload,
                            onCancelQueueItem = viewModel::cancelOrDeleteItem,
                            onDeletePermanently = viewModel::requestPermanentDelete,
                            onPlay = { entity ->
                                navController.navigate(AppRoutes.playerRoute(entity.id))
                            },
                            onTrim = { entity ->
                                viewModel.loadVideoIntoEditor(entity)
                                navigateTab(AppRoutes.EDITOR)
                            },
                            onShareFacebook = viewModel::shareVideoToFacebook,
                            onShareTikTok = viewModel::shareVideoToTikTok,
                            onShareMore = viewModel::shareVideoViaSheet,
                            onPickDeviceVideo = {
                                openPickedInEditor = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                    }

                    composable(AppRoutes.EDITOR) {
                        EditorScreen(
                            editorState = editorState,
                            completedVideos = completedVideos,
                            onPickVideoForEditor = {
                                openPickedInEditor = true
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onSelectLibraryVideo = viewModel::loadVideoIntoEditor,
                            onUpdateTrimRange = viewModel::updateTrimRange,
                            onExportTrim = viewModel::exportTrimmedVideo,
                            onPlayExported = { exported ->
                                navController.navigate(AppRoutes.playerRoute(exported.id))
                            }
                        )
                    }

                    composable(AppRoutes.DIAGNOSTICS) {
                        DiagnosticsScreen(
                            capabilities = viewModel.deviceCapabilities,
                            settings = engineSettings,
                            updateState = updateState,
                            updateDownloadState = updateDownloadState,
                            updateNotificationsEnabled = notificationsEnabled,
                            onRequestUpdateNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    updateAlertPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onMaxConcurrentChange = viewModel::setMaxConcurrentDownloads,
                            onAutoResumeChange = viewModel::setAutoResumeOnNetworkRecovery,
                            onWifiOnlyChange = viewModel::setWifiOnlyDownloads,
                            onAutoExportGalleryChange = viewModel::setAutoExportToGallery,
                            onThemeModeChange = viewModel::setThemeMode,
                            onCheckForUpdates = { viewModel.checkForUpdates() },
                            onOpenUpdateCenter = { remote -> manualUpdateSheetRemote = remote },
                            onStartInAppUpdate = { remote ->
                                manualUpdateSheetRemote = remote
                                viewModel.startInAppUpdate(remote)
                            },
                            onGrantInstallPermission = { apkPath ->
                                pendingInstallApkPath = apkPath
                                unknownSourcesLauncher.launch(viewModel.buildInstallPermissionIntent())
                            },
                            onInstallApk = viewModel::installDownloadedApk,
                            onOpenAppInfo = { context.startActivity(viewModel.buildAppDetailsIntent()) }
                        )
                    }

                    composable(
                        route = AppRoutes.PLAYER,
                        arguments = listOf(navArgument("itemId") { type = NavType.StringType })
                    ) { entry ->
                        val itemId = entry.arguments?.getString("itemId").orEmpty()
                        val targetItem: DownloadItemEntity? = completedVideos.firstOrNull { it.id == itemId }
                            ?: activeQueue.firstOrNull { it.id == itemId }

                        if (targetItem != null) {
                            PlayerScreen(
                                item = targetItem,
                                isInPipMode = isInPipMode,
                                onPipEntered = onPipEntered,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    val available = updateState as? UpdateCheckState.UpdateAvailable
    val activeSheetRemote = manualUpdateSheetRemote
        ?: available?.takeIf { dismissedUpdateTag != it.remote.tag }?.remote

    if (activeSheetRemote != null && !isPlayerScreen) {
        UpdateReleaseSheet(
            currentVersionName = available?.currentVersionName ?: BuildConfig.VERSION_NAME,
            currentVersionCode = available?.currentVersionCode ?: BuildConfig.VERSION_CODE,
            remote = activeSheetRemote,
            downloadState = updateDownloadState,
            onDismiss = {
                manualUpdateSheetRemote = null
                viewModel.dismissUpdateDialog(activeSheetRemote.tag)
            },
            onDownloadClick = {
                viewModel.startInAppUpdate(activeSheetRemote)
            },
            onGrantInstallPermission = { apkPath ->
                pendingInstallApkPath = apkPath
                unknownSourcesLauncher.launch(viewModel.buildInstallPermissionIntent())
            },
            onInstallApk = viewModel::installDownloadedApk,
            onOpenAppInfo = {
                context.startActivity(viewModel.buildAppDetailsIntent())
            }
        )
    }
}
