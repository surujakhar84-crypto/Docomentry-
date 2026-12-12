package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class DocuLanguage(val wireValue: String, val label: String) {
    HINDI("Hindi", "हिंदी (Hindi)"),
    ENGLISH("English", "English"),
    HINGLISH("Hinglish", "Hinglish");

    companion object {
        fun fromWire(raw: String): DocuLanguage =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: HINDI
    }
}

enum class DocuTone(val wireValue: String, val label: String) {
    INVESTIGATIVE("Investigative", "Investigative"),
    HISTORICAL("Historical", "Historical"),
    COSMOS("Cosmos & Science", "Cosmos & Science"),
    MYSTERY("Mystery", "Mystery"),
    BIOGRAPHY("Biography", "Biography");

    companion object {
        fun fromWire(raw: String): DocuTone =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: INVESTIGATIVE
    }
}

enum class ThreeDMotionStyle(
    val wireValue: String,
    val label: String,
    val subtitle: String
) {
    DEPTH_PARALLAX("DEPTH_PARALLAX", "3D Parallax", "Multi-plane tilt + floating depth"),
    ORBIT_3D("ORBIT_3D", "3D Orbit", "Sweeping 3D Y/X camera arc"),
    DOLLY_TILT("DOLLY_TILT", "3D Dolly Push", "Forward 3D zoom & pitched horizon"),
    CUBE_REVEAL("CUBE_REVEAL", "3D Cube Stage", "Rotating 3D showcase perspective"),
    HOLOGRAM_FLOAT("HOLOGRAM_FLOAT", "3D Hologram", "Hovering 3D card over depth grid");

    companion object {
        fun fromWire(raw: String): ThreeDMotionStyle =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: DEPTH_PARALLAX
    }
}

enum class ThreeDTransitionStyle(
    val wireValue: String,
    val label: String
) {
    CUBE_FLIP("CUBE_FLIP", "3D Cube Spin"),
    DOOR_SWING("DOOR_SWING", "3D Portal Swing"),
    DEPTH_ZOOM("DEPTH_ZOOM", "3D Warp Zoom");

    companion object {
        fun fromWire(raw: String): ThreeDTransitionStyle =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: CUBE_FLIP
    }
}

enum class MusicPreset(
    val wireValue: String,
    val displayName: String,
    val defaultBpm: Int,
    val defaultKey: String,
    val defaultPad: Double,
    val defaultPulse: Double,
    val defaultArp: Double,
    val defaultBass: Double
) {
    MYSTERY("MYSTERY", "Deep Mystery", 76, "D Minor", 0.78, 0.35, 0.42, 0.75),
    WONDER("WONDER", "Cosmic Wonder", 84, "C Lydian", 0.88, 0.25, 0.72, 0.55),
    TENSION("TENSION", "Investigative Tension", 104, "F# Phrygian", 0.55, 0.85, 0.48, 0.82),
    HOPE("HOPE", "Human Dawn", 72, "G Major", 0.82, 0.20, 0.65, 0.50),
    EPIC("EPIC", "Cinematic Horizon", 96, "A Minor", 0.85, 0.78, 0.68, 0.90);

    companion object {
        fun fromWire(raw: String): MusicPreset =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: MYSTERY
    }
}

@Keep
@IgnoreExtraProperties
data class DocumentaryProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = "",
    val angle: String = "",
    val language: String = "Hindi",
    val tone: String = "Investigative",
    val status: String = "draft",
    val researchSummary: String = "",
    val narrativeArc: String = "",
    val sceneCount: Long = 0L,
    val totalDurationSec: Long = 0L,
    val musicPreset: String = "MYSTERY",
    val musicBpm: Long = 76L,
    val musicKey: String = "D Minor",
    val musicMood: String = "Atmospheric & Investigative",
    val video3dTransition: String = "CUBE_FLIP",
    val video3dParticles: Boolean = true,
    val video3dIntensity: Double = 0.75,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ResearchFact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val headline: String = "",
    val detail: String = "",
    val eraOrDate: String = "",
    val category: String = "FACT",
    val verificationNote: String = "",
    val sourceSuggestion: String = "",
    val confidence: String = "HIGH",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryboardScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val sceneNumber: Long = 1L,
    val chapterTitle: String = "",
    val durationSec: Long = 10L,
    val visualDirection: String = "",
    val imagePrompt: String = "",
    val narrationScript: String = "",
    val factOverlay: String = "",
    val musicCue: String = "",
    val localImagePath: String = "",
    val motion3d: String = "DEPTH_PARALLAX",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MusicDesign(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val scoreTitle: String = "",
    val mood: String = "",
    val bpm: Long = 76L,
    val musicalKey: String = "D Minor",
    val chordProgression: String = "",
    val instruments: List<String> = emptyList(),
    val cueNotes: String = "",
    val presetId: String = "MYSTERY",
    val padLevel: Double = 0.78,
    val pulseLevel: Double = 0.35,
    val arpLevel: Double = 0.42,
    val bassLevel: Double = 0.75,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
