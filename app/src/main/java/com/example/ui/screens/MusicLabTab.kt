package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.AmbientMusicEngine
import com.example.model.DocumentaryProject
import com.example.model.MusicDesign
import com.example.model.MusicPreset
import com.example.model.UiState
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ResearchCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VerifiedEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicLabTab(
    project: DocumentaryProject,
    musicDesignState: UiState<MusicDesign?>,
    musicEngine: AmbientMusicEngine,
    isGeneratingMusic: Boolean,
    musicError: String?,
    onGenerateScore: () -> Unit,
    onSaveMusicMix: (MusicDesign) -> Unit
) {
    val cloudDesign = (musicDesignState as? UiState.Success)?.data
    val isPlaying by musicEngine.isPlaying.collectAsStateWithLifecycle()
    val waveformBars by musicEngine.waveformBars.collectAsStateWithLifecycle()

    var activePreset by remember(cloudDesign?.presetId, project.musicPreset) {
        mutableStateOf(
            MusicPreset.fromWire(cloudDesign?.presetId ?: project.musicPreset)
        )
    }
    var bpm by remember(cloudDesign?.bpm, project.musicBpm) {
        mutableIntStateOf((cloudDesign?.bpm ?: project.musicBpm).toInt().coerceIn(45, 180))
    }
    var padLevel by remember(cloudDesign?.padLevel) {
        mutableFloatStateOf((cloudDesign?.padLevel ?: 0.78).toFloat())
    }
    var pulseLevel by remember(cloudDesign?.pulseLevel) {
        mutableFloatStateOf((cloudDesign?.pulseLevel ?: 0.35).toFloat())
    }
    var arpLevel by remember(cloudDesign?.arpLevel) {
        mutableFloatStateOf((cloudDesign?.arpLevel ?: 0.42).toFloat())
    }
    var bassLevel by remember(cloudDesign?.bassLevel) {
        mutableFloatStateOf((cloudDesign?.bassLevel ?: 0.75).toFloat())
    }

    LaunchedEffect(activePreset, bpm, padLevel, pulseLevel, arpLevel, bassLevel) {
        musicEngine.updateParameters(
            preset = activePreset,
            bpm = bpm,
            pad = padLevel,
            pulse = pulseLevel,
            arp = arpLevel,
            bass = bassLevel
        )
    }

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
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioOutline, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = VerifiedEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "DOCUMENTARY MUSIC DESIGN LAB",
                                style = MaterialTheme.typography.labelMedium,
                                color = VerifiedEmerald
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cloudDesign?.scoreTitle ?: "${project.title} — Custom Score",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onGenerateScore,
                            enabled = !isGeneratingMusic,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VerifiedEmerald,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("generate_music_score_btn")
                        ) {
                            if (isGeneratingMusic) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = ObsidianBg,
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Composing AI Soundtrack...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (cloudDesign == null) "Design AI Music Score" else "Redesign Score with AI",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (musicError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = musicError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Live Interactive Synthesizer Deck
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioSurfaceElevated,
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
                            Column {
                                Text(
                                    text = "LIVE SOUNDSCAPE SYNTHESIZER",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CinemaAmber
                                )
                                Text(
                                    text = "${activePreset.displayName} • $bpm BPM • ${activePreset.defaultKey}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Button(
                                onClick = { musicEngine.togglePlay() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isPlaying) MaterialTheme.colorScheme.error else CinemaAmber,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("music_play_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Stop music" else "Play music"
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isPlaying) "Stop" else "Audition", fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Real-time audio visualizer bars
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianBg)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            waveformBars.forEach { amp ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((amp * 38f).dp.coerceAtLeast(4.dp))
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (isPlaying) CinemaAmber else StudioOutline)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("MOOD PRESET", style = MaterialTheme.typography.labelSmall, color = ResearchCyan)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MusicPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = activePreset == preset,
                                    onClick = {
                                        activePreset = preset
                                        bpm = preset.defaultBpm
                                        padLevel = preset.defaultPad.toFloat()
                                        pulseLevel = preset.defaultPulse.toFloat()
                                        arpLevel = preset.defaultArp.toFloat()
                                        bassLevel = preset.defaultBass.toFloat()
                                    },
                                    label = { Text(preset.displayName) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        LayerSlider("Tempo: $bpm BPM", (bpm - 45) / 135f, onValueChange = {
                            bpm = (45 + (it * 135f)).toInt().coerceIn(45, 180)
                        })
                        LayerSlider("Warm Ambient Pad", padLevel) { padLevel = it }
                        LayerSlider("Documentary Heartbeat Pulse", pulseLevel) { pulseLevel = it }
                        LayerSlider("Felt Piano / Arpeggio", arpLevel) { arpLevel = it }
                        LayerSlider("Sub-Bass Drone", bassLevel) { bassLevel = it }

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                val updated = (cloudDesign ?: MusicDesign(
                                    scoreTitle = "${project.title} — Custom Score",
                                    mood = activePreset.displayName,
                                    musicalKey = activePreset.defaultKey,
                                    chordProgression = "Dm - Bb - F - C",
                                    instruments = listOf("Warm Pad", "Pulse", "Felt Piano", "Sub Bass"),
                                    cueNotes = "Custom live mix saved from Music Lab."
                                )).copy(
                                    presetId = activePreset.wireValue,
                                    bpm = bpm.toLong(),
                                    musicalKey = activePreset.defaultKey,
                                    padLevel = padLevel.toDouble(),
                                    pulseLevel = pulseLevel.toDouble(),
                                    arpLevel = arpLevel.toDouble(),
                                    bassLevel = bassLevel.toDouble()
                                )
                                onSaveMusicMix(updated)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_music_button")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = VerifiedEmerald)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Mix to Cloud Score", color = VerifiedEmerald, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (cloudDesign != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = StudioSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = CinemaAmber)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("AI SCORE BLUEPRINT", style = MaterialTheme.typography.labelMedium, color = CinemaAmber)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Mood: ${cloudDesign.mood}", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Key: ${cloudDesign.musicalKey}  •  Chords: ${cloudDesign.chordProgression}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ResearchCyan
                            )
                            if (cloudDesign.instruments.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    cloudDesign.instruments.forEach { inst ->
                                        AssistChip(
                                            onClick = {},
                                            label = { Text(inst) }
                                        )
                                    }
                                }
                            }
                            if (cloudDesign.cueNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = cloudDesign.cueNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun LayerSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = CinemaAmber,
                activeTrackColor = CinemaAmber,
                inactiveTrackColor = StudioOutline
            )
        )
    }
}
