package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.HealthFileViewModel
import com.example.ui.components.rememberReducedMotion
import com.example.ui.screens.AskScreen
import com.example.ui.screens.CreditsScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthFileTheme
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh

object Routes {
    const val HOME = "home"
    const val ASK = "ask"
    const val SETUP = "setup"
    const val CREDITS = "credits"
    const val DETAIL = "detail/{docId}"
    fun detail(docId: Long) = "detail/$docId"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TopTabs = listOf(
    NavTab(Routes.HOME, "Vault", Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy, "nav_vault"),
    NavTab(Routes.ASK, "Ask", Icons.Filled.Mic, Icons.Outlined.Mic, "nav_ask"),
    NavTab(Routes.SETUP, "Setup", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_setup"),
)

class MainActivity : ComponentActivity() {

    private val viewModel: HealthFileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleIncomingShareIntent(intent)

        setContent {
            HealthFileTheme {
                HealthFileRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val uris = mutableListOf<Uri>()

        when (action) {
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
                if (streamUri != null) uris.add(streamUri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!streamUris.isNullOrEmpty()) uris.addAll(streamUris)
            }
        }

        if (uris.isNotEmpty()) {
            val readFlags = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            if (readFlags != 0) {
                uris.forEach { uri ->
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
            }
            viewModel.ingestUris(uris, sourceTag = "shared")
            intent.action = null
        }
    }
}

@Composable
private fun HealthFileRoot(viewModel: HealthFileViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pendingToast by viewModel.pendingToast.collectAsStateWithLifecycle()

    LaunchedEffect(pendingToast) {
        pendingToast?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    // First-run 3-page skippable onboarding
    if (!settings.onboardingCompleted) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            OnboardingScreen(onFinish = viewModel::completeOnboarding)
        }
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
    val showTopLevelNav = currentRoute in setOf(Routes.HOME, Routes.ASK, Routes.SETUP)
    val reducedMotion = rememberReducedMotion()

    val documents by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val allDocumentCount by viewModel.allDocumentCount.collectAsStateWithLifecycle()
    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val selectedFilterId by viewModel.selectedPersonFilterId.collectAsStateWithLifecycle()
    val selectedPersonMeasurements by viewModel.selectedPersonMeasurements.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val modelState by viewModel.modelState.collectAsStateWithLifecycle()
    val ingestProgress by viewModel.ingestProgress.collectAsStateWithLifecycle()
    val downloadStatus by viewModel.downloadStatus.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val demoDocumentCount by viewModel.demoDocumentCount.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isAnswering by viewModel.isAnswering.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    val navigateTab: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(Routes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val readerLabel = when {
        settings.liteMode || !telemetry.hasEnoughRamForGemma || !modelState.modelFileExists -> "Lite"
        modelState.isLoaded -> modelState.activeBackendLabel
        else -> "Lite (Gemma idle)"
    }
    val effectiveModelMs = if (ingestProgress.lastModelMs > 0L) ingestProgress.lastModelMs else modelState.lastInferenceMs

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)),
            ) {
                if (showTopLevelNav) {
                    NavigationRail(
                        containerColor = HealthSurface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = HealthPrimary,
                                    selectedTextColor = HealthPrimary,
                                    indicatorColor = HealthSurfaceHigh,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    HealthFileNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        reducedMotion = reducedMotion,
                        documents = documents,
                        allDocumentCount = allDocumentCount,
                        persons = persons,
                        selectedFilterId = selectedFilterId,
                        selectedPersonMeasurements = selectedPersonMeasurements,
                        readerLabel = readerLabel,
                        effectiveModelMs = effectiveModelMs,
                        docsPerMin = ingestProgress.docsPerMinute,
                        telemetry = telemetry,
                        ingestProgress = ingestProgress,
                        messages = messages,
                        isAnswering = isAnswering,
                        settings = settings,
                        voiceState = voiceState,
                        modelState = modelState,
                        downloadStatus = downloadStatus,
                        storageStats = storageStats,
                        demoDocumentCount = demoDocumentCount,
                        navigateTab = navigateTab,
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = HealthBg,
                contentWindowInsets = WindowInsets.safeDrawing.union(WindowInsets.ime),
                bottomBar = {
                    if (showTopLevelNav) {
                        NavigationBar(
                            containerColor = HealthSurface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            TopTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = HealthPrimary,
                                        selectedTextColor = HealthPrimary,
                                        indicatorColor = HealthSurfaceHigh,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                HealthFileNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    reducedMotion = reducedMotion,
                    documents = documents,
                    allDocumentCount = allDocumentCount,
                    persons = persons,
                    selectedFilterId = selectedFilterId,
                    selectedPersonMeasurements = selectedPersonMeasurements,
                    readerLabel = readerLabel,
                    effectiveModelMs = effectiveModelMs,
                    docsPerMin = ingestProgress.docsPerMinute,
                    telemetry = telemetry,
                    ingestProgress = ingestProgress,
                    messages = messages,
                    isAnswering = isAnswering,
                    settings = settings,
                    voiceState = voiceState,
                    modelState = modelState,
                    downloadStatus = downloadStatus,
                    storageStats = storageStats,
                    demoDocumentCount = demoDocumentCount,
                    navigateTab = navigateTab,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun HealthFileNavHost(
    navController: androidx.navigation.NavHostController,
    viewModel: HealthFileViewModel,
    reducedMotion: Boolean,
    documents: List<com.example.data.DocumentWithDetails>,
    allDocumentCount: Int,
    persons: List<com.example.data.PersonEntity>,
    selectedFilterId: Long?,
    selectedPersonMeasurements: List<com.example.data.MeasurementEntity>,
    readerLabel: String,
    effectiveModelMs: Long,
    docsPerMin: Float,
    telemetry: com.example.device.DeviceTelemetry,
    ingestProgress: com.example.ingest.IngestProgress,
    messages: List<com.example.ask.AskMessage>,
    isAnswering: Boolean,
    settings: com.example.data.HealthSettings,
    voiceState: com.example.ask.VoiceUiState,
    modelState: com.example.ai.ModelRuntimeState,
    downloadStatus: com.example.ai.DownloadStatus,
    storageStats: com.example.data.StorageStats,
    demoDocumentCount: Int,
    navigateTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = modifier,
        enterTransition = {
            if (reducedMotion) EnterTransition.None
            else fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 16 }
        },
        exitTransition = {
            if (reducedMotion) ExitTransition.None
            else fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 20 }
        },
        popEnterTransition = {
            if (reducedMotion) EnterTransition.None
            else fadeIn(tween(220)) + slideInHorizontally(tween(220)) { -it / 16 }
        },
        popExitTransition = {
            if (reducedMotion) ExitTransition.None
            else fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 16 }
        },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                documents = documents,
                allDocumentCount = allDocumentCount,
                persons = persons,
                selectedPersonFilterId = selectedFilterId,
                selectedPersonMeasurements = selectedPersonMeasurements,
                onSelectPersonFilter = viewModel::selectPersonFilter,
                readerLabel = readerLabel,
                modelMs = effectiveModelMs,
                docsPerMin = docsPerMin,
                telemetry = telemetry,
                ingestProgress = ingestProgress,
                onIngestUris = viewModel::ingestUris,
                onDismissBanner = viewModel::dismissIngestBanner,
                onOpenDocument = { docId -> navController.navigate(Routes.detail(docId)) },
                onNavigateAsk = { navigateTab(Routes.ASK) },
                onNavigateSetup = { navigateTab(Routes.SETUP) },
            )
        }

        composable(Routes.ASK) {
            AskScreen(
                messages = messages,
                isAnswering = isAnswering,
                speechLocale = settings.speechLocale,
                ttsEnabled = settings.ttsEnabled,
                voiceState = voiceState,
                onSendQuestion = { q -> viewModel.submitQuestion(q) },
                onReplayAnswer = { text -> viewModel.voiceController.speak(text, settings.speechLocale) },
                onStartVoice = viewModel::startVoiceInput,
                onStopVoice = viewModel::stopVoiceInput,
                onToggleLocale = viewModel::toggleSpeechLocale,
                onToggleTts = viewModel::toggleTtsEnabled,
                onStopSpeaking = viewModel::stopSpeaking,
                onClearChat = viewModel::clearChat,
                onOpenDocument = { docId -> navController.navigate(Routes.detail(docId)) },
            )
        }

        composable(Routes.SETUP) {
            SetupScreen(
                persons = persons,
                settings = settings,
                modelState = modelState,
                downloadStatus = downloadStatus,
                telemetry = telemetry,
                storageStats = storageStats,
                demoDocumentCount = demoDocumentCount,
                onLoadDemoRecords = viewModel::loadDemoFamilyRecords,
                onClearDemoData = viewModel::clearDemoData,
                onOpenCredits = { navController.navigate(Routes.CREDITS) },
                onAddFamilyMember = viewModel::addFamilyMember,
                onDeleteFamilyMember = viewModel::deleteFamilyMember,
                onSetLiteMode = viewModel::setLiteMode,
                onStartGemmaDownload = viewModel::startGemmaDownload,
                onCancelGemmaDownload = viewModel::cancelGemmaDownload,
                onDeleteGemmaModel = viewModel::deleteGemmaModel,
                onUnloadModelNow = viewModel::unloadModelNow,
                onSetScanCamera = viewModel::setScanCamera,
                onSetScanWhatsApp = viewModel::setScanWhatsApp,
                onSetScanDownloads = viewModel::setScanDownloads,
                onScanNow = viewModel::triggerFolderScanNow,
                onSetScanWhileCharging = viewModel::setScanWhileCharging,
                onClearSkippedLogs = viewModel::clearSkippedLogs,
                onClearAllRecords = viewModel::clearAllRecords,
            )
        }

        composable(Routes.CREDITS) {
            CreditsScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("docId") { type = NavType.LongType }),
        ) { entry ->
            val docId = entry.arguments?.getLong("docId") ?: -1L
            val docItem by viewModel.observeDocument(docId).collectAsStateWithLifecycle(initialValue = null)
            DocumentDetailScreen(
                item = docItem,
                persons = persons,
                onBack = { navController.popBackStack() },
                onReassignPerson = viewModel::reassignDocumentPerson,
                onDeleteDocument = viewModel::deleteDocument,
            )
        }
    }
}
