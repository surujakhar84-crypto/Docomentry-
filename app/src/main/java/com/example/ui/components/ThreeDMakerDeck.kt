package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DocumentaryProject
import com.example.model.StoryboardScene
import com.example.model.ThreeDMotionStyle
import com.example.model.ThreeDTransitionStyle
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ResearchCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.ExportVideoState

@Composable
fun ThreeDMakerDeck(
    project: DocumentaryProject,
    scenesList: List<StoryboardScene>,
    isGeneratingStoryboard: Boolean,
    exportState: ExportVideoState,
    onGenerateStoryboard: () -> Unit,
    onOpenAddCustomScene: () -> Unit,
    onUpdate3dSettings: (String, Boolean, Double) -> Unit,
    onLaunchScreening: () -> Unit,
    onExportMp4: () -> Unit
) {
    var previewIndex by remember { mutableIntStateOf(0) }
    var isPreviewPlaying by remember { mutableStateOf(true) }
    var selectedTransition by remember(project.video3dTransition) {
        mutableStateOf(ThreeDTransitionStyle.fromWire(project.video3dTransition))
    }
    var particlesEnabled by remember(project.video3dParticles) {
        mutableStateOf(project.video3dParticles)
    }
    var intensitySlider by remember(project.video3dIntensity) {
        mutableFloatStateOf(project.video3dIntensity.toFloat().coerceIn(0.1f, 1.0f))
    }

    val safeIndex = previewIndex.coerceIn(0, (scenesList.size - 1).coerceAtLeast(0))
    val previewScene = scenesList.getOrNull(safeIndex) ?: StoryboardScene(
        sceneNumber = 1L,
        chapterTitle = project.title.ifBlank { "3D Documentary Stage" },
        narrationScript = project.angle,
        factOverlay = "3D Perspective Camera Active",
        motion3d = ThreeDMotionStyle.ORBIT_3D.wireValue
    )

    val transitionAnim = remember { Animatable(1f) }
    LaunchedEffect(safeIndex, selectedTransition) {
        transitionAnim.snapTo(0f)
        transitionAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = StudioSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StudioOutline, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            tint = CinemaAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "3D ANIMATED VIDEO MAKER",
                            style = MaterialTheme.typography.labelMedium,
                            color = CinemaAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${scenesList.size} Scenes • ${scenesList.sumOf { it.durationSec }}s 3D Timeline",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(
                    onClick = { isPreviewPlaying = !isPreviewPlaying },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_3d_preview_btn")
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPreviewPlaying) "Pause 3D preview" else "Play 3D preview",
                        tint = ResearchCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live 3D Stage Preview
            ThreeDCinemaStage(
                scene = previewScene,
                isPlaying = isPreviewPlaying,
                intensity = intensitySlider,
                showParticles = particlesEnabled,
                transitionStyle = selectedTransition,
                transitionProgress = transitionAnim.value,
                modifier = Modifier.testTag("live_3d_stage_preview")
            )

            if (scenesList.size > 1) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    scenesList.forEachIndexed { idx, sc ->
                        FilterChip(
                            selected = idx == safeIndex,
                            onClick = { previewIndex = idx },
                            label = { Text("SC ${sc.sceneNumber.toString().padStart(2, '0')}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ResearchCyan.copy(alpha = 0.22f),
                                selectedLabelColor = ResearchCyan
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "3D SCENE TRANSITION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThreeDTransitionStyle.entries.forEach { style ->
                    FilterChip(
                        selected = selectedTransition == style,
                        onClick = {
                            selectedTransition = style
                            onUpdate3dSettings(style.wireValue, particlesEnabled, intensitySlider.toDouble())
                        },
                        label = { Text(style.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaAmber.copy(alpha = 0.22f),
                            selectedLabelColor = CinemaAmber
                        ),
                        modifier = Modifier.testTag("transition_chip_${style.wireValue.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3D Depth Motion: ${(intensitySlider * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = intensitySlider,
                        onValueChange = { intensitySlider = it },
                        onValueChangeFinished = {
                            onUpdate3dSettings(
                                selectedTransition.wireValue,
                                particlesEnabled,
                                intensitySlider.toDouble()
                            )
                        },
                        valueRange = 0.1f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = CinemaAmber,
                            activeTrackColor = CinemaAmber
                        )
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("3D Particles", style = MaterialTheme.typography.labelSmall)
                    Switch(
                        checked = particlesEnabled,
                        onCheckedChange = { checked ->
                            particlesEnabled = checked
                            onUpdate3dSettings(
                                selectedTransition.wireValue,
                                checked,
                                intensitySlider.toDouble()
                            )
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = ResearchCyan),
                        modifier = Modifier.testTag("particles_3d_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Primary creation buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onGenerateStoryboard,
                    enabled = !isGeneratingStoryboard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinemaAmber,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_storyboard_btn")
                ) {
                    if (isGeneratingStoryboard) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = ObsidianBg,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scripting...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (scenesList.isEmpty()) "AI Script 6 Scenes" else "AI Re-Script",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenAddCustomScene,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_custom_3d_scene_btn")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = ResearchCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("+ Custom 3D Scene", color = ResearchCyan, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            if (scenesList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onLaunchScreening,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("screen_film_btn")
                    ) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = VerifiedEmerald)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Screen 3D Film", color = VerifiedEmerald, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onExportMp4,
                        enabled = exportState !is ExportVideoState.Exporting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_mp4_btn")
                    ) {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = ResearchCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export 3D MP4", color = ResearchCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun AddCustom3dSceneDialog(
    nextSceneNumber: Long,
    onDismiss: () -> Unit,
    onCreateScene: (
        chapterTitle: String,
        narrationScript: String,
        factOverlay: String,
        durationSec: Long,
        motion3d: String,
        pickedImageUri: Uri?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var narration by remember { mutableStateOf("") }
    var fact by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("8") }
    var selectedMotion by remember { mutableStateOf(ThreeDMotionStyle.ORBIT_3D) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        title = { Text("Add Custom 3D Scene #$nextSceneNumber") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pick_custom_scene_photo_btn")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = CinemaAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (pickedUri == null) "Pick Photo from Device" else "Photo Selected (Tap to Change)",
                        color = if (pickedUri == null) CinemaAmber else VerifiedEmerald
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("3D Scene Title") },
                    placeholder = { Text("e.g. Ancient Citadel Reveal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it },
                    label = { Text("Voiceover / Subtitle Script") },
                    placeholder = { Text("Narrate what happens in this 3D scene...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fact,
                    onValueChange = { fact = it },
                    label = { Text("Fact Lower-Third (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Duration (sec, 3-180)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "3D Camera Animation Style",
                    style = MaterialTheme.typography.labelMedium,
                    color = ResearchCyan
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    val dur = (duration.toLongOrNull() ?: 8L).coerceIn(3L, 180L)
                    onCreateScene(
                        title.ifBlank { "3D Scene $nextSceneNumber" },
                        narration.ifBlank { title.ifBlank { "Cinematic 3D chapter reveal." } },
                        fact,
                        dur,
                        selectedMotion.wireValue,
                        pickedUri
                    )
                },
                modifier = Modifier.testTag("confirm_add_3d_scene_btn")
            ) {
                Text("Add to 3D Video", color = CinemaAmber, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
