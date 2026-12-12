package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.DocumentaryProject
import com.example.model.MusicDesign
import com.example.model.MusicPreset
import com.example.model.ResearchFact
import com.example.model.StoryboardScene
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class DocuRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud projects.")

    private fun projectsRef(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun projectDoc(uid: String, projectId: String) =
        projectsRef(uid).document(projectId)

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        op: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    fun observeProjects(userId: String): Flow<List<DocumentaryProject>> = flow {
        val path = "users/$userId/projects"
        emitAll(
            projectsRef(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DocumentaryProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeProject(userId: String, projectId: String): Flow<DocumentaryProject?> = flow {
        val path = "users/$userId/projects/$projectId"
        emitAll(
            projectDoc(userId, projectId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        DocumentaryProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeFacts(userId: String, projectId: String): Flow<List<ResearchFact>> = flow {
        val path = "users/$userId/projects/$projectId/facts"
        emitAll(
            projectDoc(userId, projectId).collection("facts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ResearchFact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sortOrder }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeScenes(userId: String, projectId: String): Flow<List<StoryboardScene>> = flow {
        val path = "users/$userId/projects/$projectId/scenes"
        emitAll(
            projectDoc(userId, projectId).collection("scenes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoryboardScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sceneNumber }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeMusicDesign(userId: String, projectId: String): Flow<MusicDesign?> = flow {
        val path = "users/$userId/projects/$projectId/musicDesigns"
        emitAll(
            projectDoc(userId, projectId).collection("musicDesigns")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MusicDesign::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).firstOrNull()
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun createProject(
        title: String,
        topic: String,
        angle: String,
        language: String,
        tone: String
    ): Result<String> {
        val cleanTitle = title.trim().take(160)
        val cleanTopic = topic.trim().take(600)
        val cleanAngle = angle.trim().take(500)
        val cleanLang = if (language in listOf("Hindi", "English", "Hinglish")) language else "Hindi"
        val cleanTone = if (tone in listOf("Investigative", "Historical", "Cosmos & Science", "Mystery", "Biography")) tone else "Investigative"

        var docPath = "users/unauthenticated/projects"
        return try {
            val uid = requireUserId()
            require(cleanTitle.isNotBlank()) { "Documentary title cannot be blank." }
            require(cleanTopic.isNotBlank()) { "Topic cannot be blank." }
            val docRef = projectsRef(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "topic" to cleanTopic,
                "angle" to cleanAngle,
                "language" to cleanLang,
                "tone" to cleanTone,
                "status" to "draft",
                "researchSummary" to "",
                "narrativeArc" to "",
                "sceneCount" to 0L,
                "totalDurationSec" to 0L,
                "musicPreset" to MusicPreset.MYSTERY.wireValue,
                "musicBpm" to MusicPreset.MYSTERY.defaultBpm.toLong(),
                "musicKey" to MusicPreset.MYSTERY.defaultKey,
                "musicMood" to "Atmospheric & Investigative",
                "video3dTransition" to "CUBE_FLIP",
                "video3dParticles" to true,
                "video3dIntensity" to 0.75,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveResearchResult(
        projectId: String,
        title: String?,
        researchSummary: String,
        narrativeArc: String,
        facts: List<ResearchFact>
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val pRef = projectDoc(uid, projectId)
            opPath = pRef.path

            val updates = mutableMapOf<String, Any>(
                "researchSummary" to researchSummary.trim().take(6000),
                "narrativeArc" to narrativeArc.trim().take(4000),
                "status" to "researched",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!title.isNullOrBlank()) {
                updates["title"] = title.trim().take(160)
            }
            pRef.update(updates).await()

            val factsCol = pRef.collection("facts")
            val existingFacts = factsCol.get().await()
            val batch = db.batch()
            for (doc in existingFacts.documents) {
                batch.delete(doc.reference)
            }
            facts.take(40).forEachIndexed { index, fact ->
                val fId = "fact_${index}_${UUID.randomUUID().toString().take(8)}"
                val fRef = factsCol.document(fId)
                val cat = if (fact.category in listOf("FACT", "TIMELINE", "INSIGHT", "SOURCE")) fact.category else "FACT"
                val conf = if (fact.confidence in listOf("HIGH", "MEDIUM", "ARCHIVAL")) fact.confidence else "HIGH"
                batch.set(
                    fRef,
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "headline" to fact.headline.ifBlank { "Key Finding" }.take(240),
                        "detail" to fact.detail.ifBlank { "Verified documentary note." }.take(2500),
                        "eraOrDate" to fact.eraOrDate.take(100),
                        "category" to cat,
                        "verificationNote" to fact.verificationNote.take(800),
                        "sourceSuggestion" to fact.sourceSuggestion.take(400),
                        "confidence" to conf,
                        "sortOrder" to index.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            opPath = "$opPath/facts"
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, opPath)
            Result.failure(e)
        }
    }

    suspend fun saveStoryboardScenes(
        projectId: String,
        scenes: List<StoryboardScene>
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val pRef = projectDoc(uid, projectId)
            val scenesCol = pRef.collection("scenes")
            opPath = scenesCol.path

            val existing = scenesCol.get().await()
            val batch = db.batch()
            for (doc in existing.documents) {
                batch.delete(doc.reference)
            }
            val boundedScenes = scenes.take(25)
            val allowedMotions = listOf("ORBIT_3D", "DEPTH_PARALLAX", "DOLLY_TILT", "CUBE_REVEAL", "HOLOGRAM_FLOAT")
            boundedScenes.forEachIndexed { idx, scene ->
                val sId = "scene_${idx + 1}_${UUID.randomUUID().toString().take(8)}"
                val sRef = scenesCol.document(sId)
                val num = (idx + 1).toLong()
                val dur = scene.durationSec.coerceIn(3L, 180L)
                val motion = if (scene.motion3d in allowedMotions) scene.motion3d else allowedMotions[idx % allowedMotions.size]
                batch.set(
                    sRef,
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "sceneNumber" to num,
                        "chapterTitle" to scene.chapterTitle.ifBlank { "Chapter $num" }.take(160),
                        "durationSec" to dur,
                        "visualDirection" to scene.visualDirection.ifBlank { "Cinematic wide shot" }.take(1000),
                        "imagePrompt" to scene.imagePrompt.ifBlank { scene.visualDirection.ifBlank { "Documentary film still" } }.take(1000),
                        "narrationScript" to scene.narrationScript.ifBlank { "..." }.take(3000),
                        "factOverlay" to scene.factOverlay.take(280),
                        "musicCue" to scene.musicCue.take(240),
                        "localImagePath" to scene.localImagePath.take(600),
                        "motion3d" to motion,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val totalDur = boundedScenes.sumOf { it.durationSec.coerceIn(3L, 180L) }.coerceAtMost(7200L)
            batch.update(
                pRef,
                mapOf(
                    "sceneCount" to boundedScenes.size.toLong(),
                    "totalDurationSec" to totalDur,
                    "status" to "storyboarded",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, opPath)
            Result.failure(e)
        }
    }

    suspend fun addCustomScene(
        projectId: String,
        nextSceneNumber: Long,
        chapterTitle: String,
        narrationScript: String,
        factOverlay: String,
        durationSec: Long,
        motion3d: String,
        localImagePath: String
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val pRef = projectDoc(uid, projectId)
            val sId = "scene_custom_${UUID.randomUUID().toString().take(8)}"
            val sRef = pRef.collection("scenes").document(sId)
            opPath = sRef.path
            val allowedMotions = listOf("ORBIT_3D", "DEPTH_PARALLAX", "DOLLY_TILT", "CUBE_REVEAL", "HOLOGRAM_FLOAT")
            val validMotion = if (motion3d in allowedMotions) motion3d else "DEPTH_PARALLAX"
            val dur = durationSec.coerceIn(3L, 180L)
            val num = nextSceneNumber.coerceIn(1L, 50L)

            val batch = db.batch()
            batch.set(
                sRef,
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "sceneNumber" to num,
                    "chapterTitle" to chapterTitle.trim().ifBlank { "3D Scene $num" }.take(160),
                    "durationSec" to dur,
                    "visualDirection" to "3D Animated Camera ($validMotion)",
                    "imagePrompt" to chapterTitle.trim().ifBlank { "Cinematic documentary still" }.take(1000),
                    "narrationScript" to narrationScript.trim().ifBlank { chapterTitle.trim().ifBlank { "..." } }.take(3000),
                    "factOverlay" to factOverlay.trim().take(280),
                    "musicCue" to "3D Motion Score Cue",
                    "localImagePath" to localImagePath.take(600),
                    "motion3d" to validMotion,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                pRef,
                mapOf(
                    "sceneCount" to num,
                    "status" to "storyboarded",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun updateSceneImagePath(
        projectId: String,
        sceneId: String,
        localImagePath: String
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank() && sceneId.isNotBlank())
            val sRef = projectDoc(uid, projectId).collection("scenes").document(sceneId)
            opPath = sRef.path
            sRef.update(
                mapOf(
                    "localImagePath" to localImagePath.take(600),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun updateSceneMotion3d(
        projectId: String,
        sceneId: String,
        motion3d: String
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank() && sceneId.isNotBlank())
            val allowedMotions = listOf("ORBIT_3D", "DEPTH_PARALLAX", "DOLLY_TILT", "CUBE_REVEAL", "HOLOGRAM_FLOAT")
            val validMotion = if (motion3d in allowedMotions) motion3d else "DEPTH_PARALLAX"
            val sRef = projectDoc(uid, projectId).collection("scenes").document(sceneId)
            opPath = sRef.path
            sRef.update(
                mapOf(
                    "motion3d" to validMotion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject3dSettings(
        projectId: String,
        transition3d: String,
        particles: Boolean,
        intensity: Double
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val validTrans = if (transition3d in listOf("CUBE_FLIP", "DOOR_SWING", "DEPTH_ZOOM")) transition3d else "CUBE_FLIP"
            val pRef = projectDoc(uid, projectId)
            opPath = pRef.path
            pRef.update(
                mapOf(
                    "video3dTransition" to validTrans,
                    "video3dParticles" to particles,
                    "video3dIntensity" to intensity.coerceIn(0.0, 1.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun updateSceneContent(
        projectId: String,
        sceneId: String,
        chapterTitle: String,
        narrationScript: String,
        factOverlay: String,
        durationSec: Long,
        motion3d: String
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank() && sceneId.isNotBlank())
            val allowedMotions = listOf("ORBIT_3D", "DEPTH_PARALLAX", "DOLLY_TILT", "CUBE_REVEAL", "HOLOGRAM_FLOAT")
            val validMotion = if (motion3d in allowedMotions) motion3d else "DEPTH_PARALLAX"
            val sRef = projectDoc(uid, projectId).collection("scenes").document(sceneId)
            opPath = sRef.path
            sRef.update(
                mapOf(
                    "chapterTitle" to chapterTitle.trim().ifBlank { "Untitled Chapter" }.take(160),
                    "narrationScript" to narrationScript.trim().ifBlank { "..." }.take(3000),
                    "factOverlay" to factOverlay.trim().take(280),
                    "durationSec" to durationSec.coerceIn(3L, 180L),
                    "motion3d" to validMotion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun saveMusicDesign(
        projectId: String,
        design: MusicDesign
    ): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId/musicDesigns/primary"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val pRef = projectDoc(uid, projectId)
            val mRef = pRef.collection("musicDesigns").document("primary")
            opPath = mRef.path

            val preset = if (design.presetId in listOf("MYSTERY", "WONDER", "TENSION", "HOPE", "EPIC")) {
                design.presetId
            } else "MYSTERY"
            val bpm = design.bpm.coerceIn(40L, 220L)
            val instruments = design.instruments.map { it.take(60) }.filter { it.isNotBlank() }.take(15)
            val pad = design.padLevel.coerceIn(0.0, 1.0)
            val pulse = design.pulseLevel.coerceIn(0.0, 1.0)
            val arp = design.arpLevel.coerceIn(0.0, 1.0)
            val bass = design.bassLevel.coerceIn(0.0, 1.0)

            val existing = mRef.get().await()
            if (existing.exists()) {
                mRef.update(
                    mapOf(
                        "scoreTitle" to design.scoreTitle.ifBlank { "Documentary Score" }.take(160),
                        "mood" to design.mood.ifBlank { "Cinematic Atmospheric" }.take(120),
                        "bpm" to bpm,
                        "musicalKey" to design.musicalKey.ifBlank { "D Minor" }.take(50),
                        "chordProgression" to design.chordProgression.ifBlank { "Dm - Bb - F - C" }.take(300),
                        "instruments" to instruments,
                        "cueNotes" to design.cueNotes.take(3000),
                        "presetId" to preset,
                        "padLevel" to pad,
                        "pulseLevel" to pulse,
                        "arpLevel" to arp,
                        "bassLevel" to bass,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                mRef.set(
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "scoreTitle" to design.scoreTitle.ifBlank { "Documentary Score" }.take(160),
                        "mood" to design.mood.ifBlank { "Cinematic Atmospheric" }.take(120),
                        "bpm" to bpm,
                        "musicalKey" to design.musicalKey.ifBlank { "D Minor" }.take(50),
                        "chordProgression" to design.chordProgression.ifBlank { "Dm - Bb - F - C" }.take(300),
                        "instruments" to instruments,
                        "cueNotes" to design.cueNotes.take(3000),
                        "presetId" to preset,
                        "padLevel" to pad,
                        "pulseLevel" to pulse,
                        "arpLevel" to arp,
                        "bassLevel" to bass,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            pRef.update(
                mapOf(
                    "musicPreset" to preset.take(60),
                    "musicBpm" to bpm,
                    "musicKey" to design.musicalKey.ifBlank { "D Minor" }.take(50),
                    "musicMood" to design.mood.ifBlank { "Cinematic Atmospheric" }.take(160),
                    "status" to "scored",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, opPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var opPath = "users/unauthenticated/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val pRef = projectDoc(uid, projectId)
            opPath = pRef.path

            val facts = pRef.collection("facts").get().await()
            val scenes = pRef.collection("scenes").get().await()
            val music = pRef.collection("musicDesigns").get().await()

            val batch = db.batch()
            facts.documents.forEach { batch.delete(it.reference) }
            scenes.documents.forEach { batch.delete(it.reference) }
            music.documents.forEach { batch.delete(it.reference) }
            batch.delete(pRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, opPath)
            Result.failure(e)
        }
    }
}
