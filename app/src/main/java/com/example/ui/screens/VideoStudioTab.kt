package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.DocumentaryProject
import com.example.model.ResearchFact
import com.example.model.StoryboardScene
import com.example.model.ThreeDMotionStyle
import com.example.model.UiState
import com.example.ui.components.AddCustom3dSceneDialog
import com.example.ui.components.ThreeDMakerDeck
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ResearchCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.ExportVideoState
import java.io.File

@Composable
fun VideoStudioTab(
    project: DocumentaryProject,
    factsState: UiState<List<ResearchFact>>,
    scenesState: UiState<List<StoryboardScene>>,
    isGeneratingStoryboard: Boolean,
    storyboardError: String?,
    generatingSceneIds: Set<String>,
    sceneImageErrors: Map<String, String>,
    exportState: ExportVideoState,
    onGenerateStoryboard: (List<ResearchFact>) -> Unit,
    onAddCustomScene: (
        nextSceneNumber: Long,
        chapterTitle: String,
        narrationScript: String,
        factOverlay: String,
        durationSec: Long,
        motion3d: String,
        pickedImageUri: Uri?
    ) -> Unit,
    onGenerateSceneFrame: (StoryboardScene) -> Unit,
    onAttachScenePhoto: (StoryboardScene, Uri) -> Unit,
    onUpdateSceneMotion: (StoryboardScene, String) -> Unit,
    onUpdate3dSettings: (String, Boolean, Double) -> Unit,
    onEditScene: (StoryboardScene, String, String, String, Long, String) -> Unit,
    onLaunchScreening: () -> Unit,
    onExportMp4: (List<StoryboardScene>) -> Unit,
    onResetExport: () -> Unit
) {
    val context = LocalContext.current
    val factsList = (factsState as? UiState.Success)?.data ?: emptyList()
    val scenesList = (scenesState as? UiState.Success)?.data ?: emptyList()
    var editingScene by remember { mutableStateOf<StoryboardScene?>(null) }
    var showAddCustomDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ThreeDMakerDeck(
                    project = project,
                    scenesList = scenesList,
                    isGeneratingStoryboard = isGeneratingStoryboard,
                    exportState = exportState,
                    onGenerateStoryboard = { onGenerateStoryboard(factsList) },
                    onOpenAddCustomScene = { showAddCustomDialog = true },
                    onUpdate3dSettings = onUpdate3dSettings,
                    onLaunchScreening = onLaunchScreening,
                    onExportMp4 = { onExportMp4(scenesList) }
                )
            }

            if (storyboardError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = storyboardError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            when (exportState) {
                is ExportVideoState.Exporting -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Rendering 3D Perspective HD MP4 (${(exportState.progress * 100).toInt()}%)...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ResearchCyan
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { exportState.progress },
                                    color = ResearchCyan,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                is ExportVideoState.Success -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = VerifiedEmerald.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, VerifiedEmerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "3D MP4 Video Rendered",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = VerifiedEmerald
                                    )
                                    Text(
                                        text = if (exportState.result.savedToGallery) {
                                            "Saved to Movies/DocuForge (${exportState.result.fileName})"
                                        } else {
                                            exportState.result.fileName
                                        },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, exportState.result.shareUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share 3D Documentary MP4"))
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share 3D MP4", tint = VerifiedEmerald)
                                    }
                                    TextButton(onClick = onResetExport) {
                                        Text("Dismiss")
                                    }
                                }
                            }
                        }
                    }
                }
                is ExportVideoState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = exportState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                ExportVideoState.Idle -> Unit
            }

            when (scenesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CinemaAmber)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(text = scenesState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    if (scenesState.data.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = StudioSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MovieCreation,
                                        contentDescription = null,
                                        tint = CinemaAmber,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Tap AI Script 6 Scenes or + Custom 3D Scene above to build your 3D animated video with camera motion presets and photo frames.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(scenesState.data, key = { it.id }) { scene ->
                            SceneStoryboardCard(
                                scene = scene,
                                isGeneratingImage = scene.id in generatingSceneIds,
                                imageError = sceneImageErrors[scene.id],
                                onGenerateFrame = { onGenerateSceneFrame(scene) },
                                onAttachPhoto = { uri -> onAttachScenePhoto(scene, uri) },
                                onUpdateMotion3d = { motion -> onUpdateSceneMotion(scene, motion) },
                                onEdit = { editingScene = scene }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showAddCustomDialog) {
        val nextNum = (scenesList.maxOfOrNull { it.sceneNumber } ?: 0L) + 1L
        AddCustom3dSceneDialog(
            nextSceneNumber = nextNum,
            onDismiss = { showAddCustomDialog = false },
            onCreateScene = { title, script, fact, dur, motion, uri ->
                showAddCustomDialog = false
                onAddCustomScene(nextNum, title, script, fact, dur, motion, uri)
            }
        )
    }

    editingScene?.let { scene ->
        EditSceneDialog(
            scene = scene,
            onDismiss = { editingScene = null },
            onSave = { title, script, fact, dur, motion ->
                editingScene = null
                onEditScene(scene, title, script, fact, dur, motion)
            }
        )
    }
}

@Composable
private fun SceneStoryboardCard(
    scene: StoryboardScene,
    isGeneratingImage: Boolean,
    imageError: String?,
    onGenerateFrame: () -> Unit,
    onAttachPhoto: (Uri) -> Unit,
    onUpdateMotion3d: (String) -> Unit,
    onEdit: () -> Unit
) {
    val frameBitmap = remember(scene.localImagePath) {
        if (scene.localImagePath.isNotBlank() && File(scene.localImagePath).exists()) {
            BitmapFactory.decodeFile(scene.localImagePath)
        } else null
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachPhoto(uri)
        }
    }
    val currentMotion = ThreeDMotionStyle.fromWire(scene.motion3d)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = StudioSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StudioOutline, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CinemaAmber.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "SC ${scene.sceneNumber.toString().padStart(2, '0')}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CinemaAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${scene.durationSec}s  •  ${currentMotion.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ResearchCyan
                    )
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit scene narration",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = scene.chapterTitle,
                style = MaterialTheme.typography.headlineSmall
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Per-scene 3D Camera Motion Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ThreeDMotionStyle.entries.forEach { motion ->
                    FilterChip(
                        selected = currentMotion == motion,
                        onClick = { onUpdateMotion3d(motion.wireValue) },
                        label = { Text(motion.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaAmber.copy(alpha = 0.22f),
                            selectedLabelColor = CinemaAmber
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 16:9 Visual Frame Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioOutline, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isGeneratingImage -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = CinemaAmber)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Synthesizing 16:9 Cinema Frame (30–60s)...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    frameBitmap != null -> {
                        Image(
                            bitmap = frameBitmap.asImageBitmap(),
                            contentDescription = scene.chapterTitle,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = scene.visualDirection,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3
                            )
                        }
                    }
                }
            }

            if (imageError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Frame error: $imageError",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onGenerateFrame,
                    enabled = !isGeneratingImage,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_frame_btn_${scene.sceneNumber}")
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (frameBitmap == null) "AI 16:9 Frame" else "Regenerate AI",
                        color = CinemaAmber,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pick_photo_btn_${scene.sceneNumber}")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Pick photo for scene", tint = ResearchCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Photo", color = ResearchCyan, maxLines = 1)
                }
            }

            if (scene.factOverlay.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CinemaAmber.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "FACT LOWER-THIRD: ${scene.factOverlay}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CinemaAmber,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "NARRATION SCRIPT",
                style = MaterialTheme.typography.labelSmall,
                color = ResearchCyan
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = scene.narrationScript,
                style = MaterialTheme.typography.bodyLarge
            )

            if (scene.musicCue.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Music Cue: ${scene.musicCue}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerifiedEmerald
                )
            }
        }
    }
}

@Composable
private fun EditSceneDialog(
    scene: StoryboardScene,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, String) -> Unit
) {
    var title by remember { mutableStateOf(scene.chapterTitle) }
    var narration by remember { mutableStateOf(scene.narrationScript) }
    var fact by remember { mutableStateOf(scene.factOverlay) }
    var duration by remember { mutableStateOf(scene.durationSec.toString()) }
    var selectedMotion by remember { mutableStateOf(ThreeDMotionStyle.fromWire(scene.motion3d)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        title = { Text("Edit 3D Scene ${scene.sceneNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Chapter Title") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it },
                    label = { Text("Voiceover Script") },
                    minLines = 3,
                    maxLines = 5
                )
                OutlinedTextField(
                    value = fact,
                    onValueChange = { fact = it },
                    label = { Text("Fact Overlay") },
                    maxLines = 2
                )
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Duration (sec)") },
                    singleLine = true
                )
                Text(
                    text = "3D Camera Effect",
                    style = MaterialTheme.typography.labelMedium,
                    color = ResearchCyan
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThreeDMotionStyle.entries.forEach { motion ->
                        FilterChip(
                            selected = selectedMotion == motion,
                            onClick = { selectedMotion = motion },
                            label = { Text(motion.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaAmber.copy(alpha = 0.22f),
                                selectedLabelColor = CinemaAmber
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val dur = (duration.toLongOrNull() ?: scene.durationSec).coerceIn(3L, 180L)
                    onSave(title, narration, fact, dur, selectedMotion.wireValue)
                }
            ) {
                Text("Save", color = CinemaAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

