package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.components.ScriptAssistantSheet
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VoicesScreen

const val ROUTE_STUDIO = "studio"
const val ROUTE_VOICES = "voices"
const val ROUTE_LIBRARY = "library"

private data class StudioDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val DESTINATIONS = listOf(
    StudioDestination(
        route = ROUTE_STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_studio"
    ),
    StudioDestination(
        route = ROUTE_VOICES,
        labelRes = R.string.nav_voices,
        selectedIcon = Icons.Filled.RecordVoiceOver,
        unselectedIcon = Icons.Outlined.RecordVoiceOver,
        testTag = "nav_voices"
    ),
    StudioDestination(
        route = ROUTE_LIBRARY,
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Filled.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic,
        testTag = "nav_library"
    )
)

@Composable
fun VoiceCraftApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val controls by viewModel.controls.collectAsStateWithLifecycle()
    val synthesisState by viewModel.synthesisState.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val allClips by viewModel.allClips.collectAsStateWithLifecycle()
    val filteredClips by viewModel.filteredClips.collectAsStateWithLifecycle()
    val snackbarEvent by viewModel.snackbarEvent.collectAsStateWithLifecycle()
    val pendingSafDownload by viewModel.pendingSafDownload.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val safCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri ->
        viewModel.completeSafDownload(context, uri)
    }

    LaunchedEffect(snackbarEvent) {
        val event = snackbarEvent ?: return@LaunchedEffect
        val actionLabel = if (event.savedUri != null) "Open" else null
        val result = snackbarHostState.showSnackbar(
            message = event.message,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed && event.savedUri != null) {
            viewModel.openSavedAudioUri(context, event.savedUri, event.mimeType)
        }
        viewModel.clearSnackbarEvent()
    }

    LaunchedEffect(pendingSafDownload) {
        val req = pendingSafDownload ?: return@LaunchedEffect
        safCreateLauncher.launch(req.suggestedFileName)
    }

    var showAssistantSheet by remember { mutableStateOf(false) }

    val activeClip = remember(playbackState.activeClipId, allClips) {
        allClips.firstOrNull { it.id == playbackState.activeClipId }
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 640.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    Column {
                        AnimatedVisibility(visible = activeClip != null) {
                            activeClip?.let { clip ->
                                MiniAudioPlayerBar(
                                    clip = clip,
                                    playbackState = playbackState,
                                    onTogglePlay = { viewModel.togglePlayClip(clip) },
                                    onCycleSpeed = { viewModel.cyclePlaybackSpeed() },
                                    onClose = { viewModel.stopPlayback() }
                                )
                            }
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            DESTINATIONS.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag)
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioScreen(
                                controls = controls,
                                synthesisState = synthesisState,
                                playbackState = playbackState,
                                onScriptChange = viewModel::updateScriptText,
                                onClearScript = viewModel::clearScript,
                                onInsertTag = viewModel::insertTag,
                                onQuickPrompt = viewModel::loadQuickPrompt,
                                onLoadSample = viewModel::loadSampleScript,
                                onOpenAssistant = {
                                    viewModel.resetAssistantState()
                                    showAssistantSheet = true
                                },
                                onSelectEngine = viewModel::selectEngine,
                                onToggleMultiSpeaker = viewModel::toggleMultiSpeaker,
                                onSelectPrimaryVoice = viewModel::selectPrimaryVoice,
                                onSelectSecondaryVoice = viewModel::selectSecondaryVoice,
                                onSelectStyle = viewModel::selectStyle,
                                onSelectMood = viewModel::selectMood,
                                onSelectIntensity = viewModel::selectIntensity,
                                onToggleAutoHumanize = viewModel::toggleAutoHumanize,
                                onHumanizeScript = viewModel::humanizeCurrentScript,
                                onSelectLanguage = viewModel::selectLanguage,
                                onSelectDeviceVoice = viewModel::selectDeviceVoice,
                                onUpdateDeviceTuning = viewModel::updateDeviceTuning,
                                onGenerateSpeech = viewModel::generateSpeech,
                                onTogglePlayClip = viewModel::togglePlayClip,
                                onSeekPlayback = viewModel::seekPlayback,
                                onDownloadClip = { clip -> viewModel.downloadClipToStorage(context, clip) },
                                onShareClip = { clip -> viewModel.shareClip(context, clip) },
                                onDismissFeedback = viewModel::dismissSynthesisFeedback,
                                onRetryOffline = viewModel::retryWithOfflineDevice,
                                onOpenVoicesTab = { navigateToTab(ROUTE_VOICES) }
                            )
                        }

                        composable(ROUTE_VOICES) {
                            VoicesScreen(
                                selectedVoiceId = controls.selectedVoice.id,
                                auditioningVoiceId = controls.auditioningVoiceId,
                                playbackState = playbackState,
                                onAuditionVoice = viewModel::auditionVoice,
                                onDownloadVoiceSample = { persona -> viewModel.downloadVoiceSample(context, persona) },
                                onUseVoice = { persona ->
                                    viewModel.selectPrimaryVoice(persona)
                                    navigateToTab(ROUTE_STUDIO)
                                }
                            )
                        }

                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(
                                clips = filteredClips,
                                searchQuery = controls.librarySearchQuery,
                                favoritesOnly = controls.favoritesOnly,
                                playbackState = playbackState,
                                onSearchChange = viewModel::updateLibrarySearch,
                                onToggleFavoritesFilter = viewModel::toggleFavoritesFilter,
                                onTogglePlay = viewModel::togglePlayClip,
                                onSeekPlayback = viewModel::seekPlayback,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onRenameClip = viewModel::renameClip,
                                onDeleteClip = viewModel::deleteClip,
                                onDownloadClip = { clip -> viewModel.downloadClipToStorage(context, clip) },
                                onShareClip = { clip -> viewModel.shareClip(context, clip) }
                            )
                        }
                    }

                    if (useNavigationRail) {
                        AnimatedVisibility(visible = activeClip != null) {
                            activeClip?.let { clip ->
                                MiniAudioPlayerBar(
                                    clip = clip,
                                    playbackState = playbackState,
                                    onTogglePlay = { viewModel.togglePlayClip(clip) },
                                    onCycleSpeed = { viewModel.cyclePlaybackSpeed() },
                                    onClose = { viewModel.stopPlayback() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAssistantSheet) {
        ScriptAssistantSheet(
            initialDraft = controls.scriptText,
            assistantState = assistantState,
            onGenerate = viewModel::runScriptAssistant,
            onApplyScript = { script, isDialogue ->
                viewModel.applyAssistantScript(script, isDialogue)
                showAssistantSheet = false
            },
            onDismiss = {
                viewModel.resetAssistantState()
                showAssistantSheet = false
            }
        )
    }
}
