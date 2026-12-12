package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.StoryboardScene
import com.example.model.UiState
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.DocuStudioViewModel

private enum class StudioTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    RESEARCH("Research", Icons.Rounded.FactCheck, Icons.Outlined.FactCheck),
    VIDEO("Video Studio", Icons.Rounded.MovieCreation, Icons.Outlined.MovieCreation),
    MUSIC("Music Lab", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectWorkspaceScreen(
    viewModel: DocuStudioViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val activeProjectState by viewModel.activeProjectState.collectAsStateWithLifecycle()
    val factsState by viewModel.factsState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val musicDesignState by viewModel.musicDesignState.collectAsStateWithLifecycle()

    val isResearching by viewModel.researchLoading.collectAsStateWithLifecycle()
    val researchError by viewModel.researchError.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatLoading by viewModel.chatLoading.collectAsStateWithLifecycle()

    val isGeneratingStoryboard by viewModel.storyboardLoading.collectAsStateWithLifecycle()
    val storyboardError by viewModel.storyboardError.collectAsStateWithLifecycle()
    val generatingSceneIds by viewModel.generatingSceneIds.collectAsStateWithLifecycle()
    val sceneImageErrors by viewModel.sceneImageErrors.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    val isGeneratingMusic by viewModel.musicLoading.collectAsStateWithLifecycle()
    val musicError by viewModel.musicError.collectAsStateWithLifecycle()
    val actionBanner by viewModel.actionBanner.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(StudioTab.RESEARCH) }
    var screeningScenes by remember { mutableStateOf<List<StoryboardScene>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionBanner) {
        actionBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val project = (activeProjectState as? UiState.Success)?.data

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianBg,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to cloud projects"
                            )
                        }
                    },
                    title = {
                        Text(
                            text = project?.title ?: "DocuForge Studio",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "Synced to Firestore",
                            tint = VerifiedEmerald,
                            modifier = Modifier.padding(end = 16.dp)
                        )
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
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
                if (useRail) {
                    NavigationRail(containerColor = StudioSurface) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (activeProjectState) {
                        is UiState.Loading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CinemaAmber)
                            }
                        }
                        is UiState.Error -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = (activeProjectState as UiState.Error).message,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }
                        is UiState.Success -> {
                            if (project == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Project not found in cloud.")
                                }
                            } else {
                                when (currentTab) {
                                    StudioTab.RESEARCH -> ResearchTab(
                                        project = project,
                                        factsState = factsState,
                                        isResearching = isResearching,
                                        researchError = researchError,
                                        chatMessages = chatMessages,
                                        isChatLoading = isChatLoading,
                                        onRunDeepResearch = { viewModel.runDeepResearch(project) },
                                        onAskFollowUp = { q -> viewModel.askFollowUpResearch(project, q) }
                                    )
                                    StudioTab.VIDEO -> VideoStudioTab(
                                        project = project,
                                        factsState = factsState,
                                        scenesState = scenesState,
                                        isGeneratingStoryboard = isGeneratingStoryboard,
                                        storyboardError = storyboardError,
                                        generatingSceneIds = generatingSceneIds,
                                        sceneImageErrors = sceneImageErrors,
                                        exportState = exportState,
                                        onGenerateStoryboard = { facts ->
                                            viewModel.generateStoryboard(project, facts)
                                        },
                                        onAddCustomScene = { nextNum, title, script, fact, dur, motion, uri ->
                                            viewModel.addCustom3dScene(
                                                context = context,
                                                projectId = project.id,
                                                nextSceneNumber = nextNum,
                                                chapterTitle = title,
                                                narrationScript = script,
                                                factOverlay = fact,
                                                durationSec = dur,
                                                motion3d = motion,
                                                pickedImageUri = uri
                                            )
                                        },
                                        onGenerateSceneFrame = { scene ->
                                            viewModel.generateSceneFrame(project.id, scene)
                                        },
                                        onAttachScenePhoto = { scene, uri ->
                                            viewModel.attachPhotoToScene(context, project.id, scene.id, uri)
                                        },
                                        onUpdateSceneMotion = { scene, motion ->
                                            viewModel.updateSceneMotion3d(project.id, scene.id, motion)
                                        },
                                        onUpdate3dSettings = { transition3d, particles, intensity ->
                                            viewModel.updateProject3dSettings(
                                                projectId = project.id,
                                                transition3d = transition3d,
                                                particles = particles,
                                                intensity = intensity
                                            )
                                        },
                                        onEditScene = { scene, title, script, fact, dur, motion ->
                                            viewModel.updateSceneContent(
                                                projectId = project.id,
                                                sceneId = scene.id,
                                                chapterTitle = title,
                                                narrationScript = script,
                                                factOverlay = fact,
                                                durationSec = dur,
                                                motion3d = motion
                                            )
                                        },
                                        onLaunchScreening = {
                                            val list = (scenesState as? UiState.Success)?.data.orEmpty()
                                            if (list.isNotEmpty()) screeningScenes = list
                                        },
                                        onExportMp4 = { list ->
                                            viewModel.exportDocumentaryMp4(context, project, list)
                                        },
                                        onResetExport = { viewModel.resetExportState() }
                                    )
                                    StudioTab.MUSIC -> MusicLabTab(
                                        project = project,
                                        musicDesignState = musicDesignState,
                                        musicEngine = viewModel.musicEngine,
                                        isGeneratingMusic = isGeneratingMusic,
                                        musicError = musicError,
                                        onGenerateScore = { viewModel.generateMusicBlueprint(project) },
                                        onSaveMusicMix = { design ->
                                            viewModel.saveMusicDesignChanges(project.id, design)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeScreening = screeningScenes
    if (activeScreening != null && project != null) {
        ScreeningPlayerDialog(
            project = project,
            scenes = activeScreening,
            musicEngine = viewModel.musicEngine,
            onDismiss = { screeningScenes = null }
        )
    }
}
