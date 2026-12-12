package com.example.ui.screens

import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VoiceOverOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.AmbientMusicEngine
import com.example.model.DocumentaryProject
import com.example.model.StoryboardScene
import com.example.model.ThreeDTransitionStyle
import com.example.ui.components.ThreeDCinemaStage
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ResearchCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ScreeningPlayerDialog(
    project: DocumentaryProject,
    scenes: List<StoryboardScene>,
    musicEngine: AmbientMusicEngine,
    onDismiss: () -> Unit
) {
    if (scenes.isEmpty()) {
        onDismiss()
        return
    }

    val context = LocalContext.current
    var currentIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var musicEnabled by remember { mutableStateOf(true) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var ttsReady by remember { mutableStateOf(false) }

    val tts = remember(context) {
        var engineRef: TextToSpeech? = null
        engineRef = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val locale = if (project.language.equals("English", ignoreCase = true)) {
                    Locale.US
                } else {
                    Locale("hi", "IN")
                }
                engineRef?.language = locale
                engineRef?.setSpeechRate(0.95f)
                ttsReady = true
            }
        }
        engineRef
    }

    DisposableEffect(Unit) {
        musicEngine.setMasterDucking(true)
        if (musicEnabled) musicEngine.start()
        onDispose {
            musicEngine.setMasterDucking(false)
            musicEngine.stop()
            tts.stop()
            tts.shutdown()
        }
    }

    LaunchedEffect(musicEnabled, isPlaying) {
        if (isPlaying && musicEnabled) {
            musicEngine.setMasterDucking(voiceEnabled)
            musicEngine.start()
        } else {
            musicEngine.stop()
        }
    }

    val activeScene = scenes[currentIndex.coerceIn(0, scenes.lastIndex)]
    val transitionAnim = remember { Animatable(0f) }

    LaunchedEffect(currentIndex) {
        transitionAnim.snapTo(0f)
        transitionAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(currentIndex, isPlaying, voiceEnabled, ttsReady) {
        if (!isPlaying) {
            tts.stop()
            return@LaunchedEffect
        }
        if (voiceEnabled && ttsReady) {
            tts.speak(
                activeScene.narrationScript,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "scene_${activeScene.id}"
            )
        } else {
            tts.stop()
        }
        val durationMs = (activeScene.durationSec.coerceIn(4L, 45L)) * 1000L
        delay(durationMs)
        if (isPlaying) {
            if (currentIndex < scenes.lastIndex) {
                currentIndex++
            } else {
                isPlaying = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "3D SCREENING ROOM  •  SCENE ${currentIndex + 1}/${scenes.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CinemaAmber
                        )
                        Text(
                            text = project.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_screening_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close screening room")
                    }
                }

                // 3D Animated Cinema Stage
                Column(modifier = Modifier.fillMaxWidth()) {
                    ThreeDCinemaStage(
                        scene = activeScene,
                        isPlaying = isPlaying,
                        intensity = project.video3dIntensity.toFloat(),
                        showParticles = project.video3dParticles,
                        transitionStyle = ThreeDTransitionStyle.fromWire(project.video3dTransition),
                        transitionProgress = transitionAnim.value
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { (currentIndex + 1).toFloat() / scenes.size.toFloat() },
                        color = CinemaAmber,
                        trackColor = StudioOutline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Subtitles / Narration card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "VOICEOVER SUBTITLES",
                                style = MaterialTheme.typography.labelSmall,
                                color = ResearchCyan
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = activeScene.narrationScript,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                // Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { voiceEnabled = !voiceEnabled },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (voiceEnabled) Icons.Rounded.RecordVoiceOver else Icons.Rounded.VoiceOverOff,
                            contentDescription = "Toggle voiceover",
                            tint = if (voiceEnabled) ResearchCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { if (currentIndex > 0) currentIndex-- },
                        enabled = currentIndex > 0,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous scene", modifier = Modifier.size(32.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CinemaAmber,
                        modifier = Modifier.size(62.dp)
                    ) {
                        IconButton(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = ObsidianBg,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { if (currentIndex < scenes.lastIndex) currentIndex++ },
                        enabled = currentIndex < scenes.lastIndex,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next scene", modifier = Modifier.size(32.dp))
                    }

                    IconButton(
                        onClick = { musicEnabled = !musicEnabled },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (musicEnabled) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                            contentDescription = "Toggle background score",
                            tint = if (musicEnabled) CinemaAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
