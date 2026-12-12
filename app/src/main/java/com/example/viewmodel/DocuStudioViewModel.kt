package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.DocuAiEngine
import com.example.audio.AmbientMusicEngine
import com.example.data.DocuRepository
import com.example.model.DocumentaryProject
import com.example.model.MusicDesign
import com.example.model.MusicPreset
import com.example.model.ResearchFact
import com.example.model.StoryboardScene
import com.example.model.ThreeDTransitionStyle
import com.example.model.UiState
import com.example.video.DocumentaryVideoExporter
import com.example.video.ExportedVideoResult
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val TAG = "DocuStudioVM"
private const val STOP_TIMEOUT_MS = 5000L

data class ResearchChatMessage(
    val isUser: Boolean,
    val text: String
)

sealed interface ExportVideoState {
    data object Idle : ExportVideoState
    data class Exporting(val progress: Float) : ExportVideoState
    data class Success(val result: ExportedVideoResult) : ExportVideoState
    data class Error(val message: String) : ExportVideoState
}

@OptIn(ExperimentalCoroutinesApi::class)
class DocuStudioViewModel(
    private val repository: DocuRepository,
    private val aiEngine: DocuAiEngine,
    val musicEngine: AmbientMusicEngine,
    private val filesDir: File,
    private val currentUserId: String
) : ViewModel() {

    private fun <T> unwrapFirestoreFlowErrors(
        flow: kotlinx.coroutines.flow.Flow<T>,
        fallbackMsg: String
    ): StateFlow<UiState<T>> =
        flow
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMsg, rootError)
                emit(UiState.Error(rootError.message ?: fallbackMsg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val projectsState: StateFlow<UiState<List<DocumentaryProject>>> =
        unwrapFirestoreFlowErrors(
            repository.observeProjects(currentUserId),
            "Failed to sync cloud projects."
        )

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    val activeProjectState: StateFlow<UiState<DocumentaryProject?>> =
        unwrapFirestoreFlowErrors(
            _selectedProjectId.flatMapLatest { pid ->
                if (pid.isNullOrBlank()) flowOf(null)
                else repository.observeProject(currentUserId, pid)
            },
            "Failed to observe project."
        )

    val factsState: StateFlow<UiState<List<ResearchFact>>> =
        unwrapFirestoreFlowErrors(
            _selectedProjectId.flatMapLatest { pid ->
                if (pid.isNullOrBlank()) flowOf(emptyList())
                else repository.observeFacts(currentUserId, pid)
            },
            "Failed to load research facts."
        )

    val scenesState: StateFlow<UiState<List<StoryboardScene>>> =
        unwrapFirestoreFlowErrors(
            _selectedProjectId.flatMapLatest { pid ->
                if (pid.isNullOrBlank()) flowOf(emptyList())
                else repository.observeScenes(currentUserId, pid)
            },
            "Failed to load storyboard scenes."
        )

    val musicDesignState: StateFlow<UiState<MusicDesign?>> =
        unwrapFirestoreFlowErrors(
            _selectedProjectId.flatMapLatest { pid ->
                if (pid.isNullOrBlank()) flowOf(null)
                else repository.observeMusicDesign(currentUserId, pid)
            },
            "Failed to load music design."
        )

    // AI / Studio operational states
    private val _researchLoading = MutableStateFlow(false)
    val researchLoading: StateFlow<Boolean> = _researchLoading.asStateFlow()

    private val _researchError = MutableStateFlow<String?>(null)
    val researchError: StateFlow<String?> = _researchError.asStateFlow()

    private val _storyboardLoading = MutableStateFlow(false)
    val storyboardLoading: StateFlow<Boolean> = _storyboardLoading.asStateFlow()

    private val _storyboardError = MutableStateFlow<String?>(null)
    val storyboardError: StateFlow<String?> = _storyboardError.asStateFlow()

    private val _generatingSceneIds = MutableStateFlow<Set<String>>(emptySet())
    val generatingSceneIds: StateFlow<Set<String>> = _generatingSceneIds.asStateFlow()

    private val _sceneImageErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val sceneImageErrors: StateFlow<Map<String, String>> = _sceneImageErrors.asStateFlow()

    private val _musicLoading = MutableStateFlow(false)
    val musicLoading: StateFlow<Boolean> = _musicLoading.asStateFlow()

    private val _musicError = MutableStateFlow<String?>(null)
    val musicError: StateFlow<String?> = _musicError.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ResearchChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ResearchChatMessage>> = _chatMessages.asStateFlow()

    private val _chatLoading = MutableStateFlow(false)
    val chatLoading: StateFlow<Boolean> = _chatLoading.asStateFlow()

    private val _exportState = MutableStateFlow<ExportVideoState>(ExportVideoState.Idle)
    val exportState: StateFlow<ExportVideoState> = _exportState.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

    fun clearBanner() {
        _actionBanner.value = null
    }

    fun selectProject(projectId: String?) {
        if (_selectedProjectId.value != projectId) {
            _selectedProjectId.value = projectId
            _researchError.value = null
            _storyboardError.value = null
            _musicError.value = null
            _sceneImageErrors.value = emptyMap()
            _chatMessages.value = emptyList()
            chatHistory.clear()
            _exportState.value = ExportVideoState.Idle
            musicEngine.stop()
        }
    }

    fun createProject(
        title: String,
        topic: String,
        angle: String,
        language: String,
        tone: String,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.createProject(title, topic, angle, language, tone)
            result.onSuccess { pid ->
                _selectedProjectId.value = pid
                onCreated(pid)
            }.onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to create project."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to delete project."
            }
            if (_selectedProjectId.value == projectId) {
                selectProject(null)
            }
        }
    }

    fun runDeepResearch(project: DocumentaryProject) {
        if (_researchLoading.value) return
        viewModelScope.launch {
            _researchLoading.value = true
            _researchError.value = null
            try {
                val output = aiEngine.runDeepResearch(
                    topic = project.topic,
                    angle = project.angle,
                    language = project.language,
                    tone = project.tone
                )
                val saveRes = repository.saveResearchResult(
                    projectId = project.id,
                    title = output.suggestedTitle,
                    researchSummary = output.researchSummary,
                    narrativeArc = output.narrativeArc,
                    facts = output.facts
                )
                saveRes.onFailure { err ->
                    _researchError.value = err.localizedMessage ?: "Failed to save research to cloud."
                }
            } catch (e: TimeoutCancellationException) {
                _researchError.value = "Deep research timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep research failed", e)
                _researchError.value = e.localizedMessage ?: "Deep research failed."
            } finally {
                _researchLoading.value = false
            }
        }
    }

    fun askFollowUpResearch(project: DocumentaryProject, question: String) {
        val cleanQ = question.trim()
        if (cleanQ.isBlank() || _chatLoading.value) return
        viewModelScope.launch {
            _chatLoading.value = true
            _chatMessages.value = _chatMessages.value + ResearchChatMessage(isUser = true, text = cleanQ)
            try {
                val replyBuilder = StringBuilder()
                aiEngine.askFollowUpResearchStream(
                    topic = project.topic,
                    researchSummary = project.researchSummary,
                    history = chatHistory.toList(),
                    question = cleanQ,
                    language = project.language
                ).collect { text ->
                    replyBuilder.append(text)
                }
                val reply = replyBuilder.toString().ifBlank { "No additional findings returned." }
                chatHistory.add(content("user") { text(cleanQ) })
                chatHistory.add(content("model") { text(reply) })
                _chatMessages.value = _chatMessages.value + ResearchChatMessage(isUser = false, text = reply)
            } catch (e: TimeoutCancellationException) {
                _chatMessages.value = _chatMessages.value + ResearchChatMessage(
                    isUser = false,
                    text = "Error: Request timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up research failed", e)
                _chatMessages.value = _chatMessages.value + ResearchChatMessage(
                    isUser = false,
                    text = "Error: ${e.localizedMessage ?: "Research query failed."}"
                )
            } finally {
                _chatLoading.value = false
            }
        }
    }

    fun generateStoryboard(project: DocumentaryProject, facts: List<ResearchFact>) {
        if (_storyboardLoading.value) return
        viewModelScope.launch {
            _storyboardLoading.value = true
            _storyboardError.value = null
            try {
                val scenes = aiEngine.generateDocumentaryStoryboard(
                    title = project.title,
                    topic = project.topic,
                    researchSummary = project.researchSummary,
                    narrativeArc = project.narrativeArc,
                    facts = facts,
                    language = project.language,
                    tone = project.tone
                )
                repository.saveStoryboardScenes(project.id, scenes).onFailure { err ->
                    _storyboardError.value = err.localizedMessage ?: "Failed to save storyboard to cloud."
                }
            } catch (e: TimeoutCancellationException) {
                _storyboardError.value = "Storyboard generation timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Storyboard generation failed", e)
                _storyboardError.value = e.localizedMessage ?: "Failed to generate storyboard."
            } finally {
                _storyboardLoading.value = false
            }
        }
    }

    fun generateSceneFrame(projectId: String, scene: StoryboardScene) {
        if (scene.id in _generatingSceneIds.value) return
        viewModelScope.launch {
            _generatingSceneIds.value = _generatingSceneIds.value + scene.id
            _sceneImageErrors.value = _sceneImageErrors.value - scene.id
            try {
                val bitmap = aiEngine.generateSceneFrame(scene.imagePrompt)
                val savedPath = withContext(Dispatchers.IO) {
                    val dir = File(filesDir, "frames").apply { mkdirs() }
                    val file = File(dir, "${projectId}_${scene.id}.png")
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
                    }
                    file.absolutePath
                }
                repository.updateSceneImagePath(projectId, scene.id, savedPath).onFailure { err ->
                    _sceneImageErrors.value = _sceneImageErrors.value +
                        (scene.id to (err.localizedMessage ?: "Failed to save frame reference."))
                }
            } catch (e: TimeoutCancellationException) {
                _sceneImageErrors.value = _sceneImageErrors.value +
                    (scene.id to "Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scene frame generation failed", e)
                _sceneImageErrors.value = _sceneImageErrors.value +
                    (scene.id to (e.localizedMessage ?: "Image generation failed."))
            } finally {
                _generatingSceneIds.value = _generatingSceneIds.value - scene.id
            }
        }
    }

    fun addCustom3dScene(
        context: Context,
        projectId: String,
        nextSceneNumber: Long,
        chapterTitle: String,
        narrationScript: String,
        factOverlay: String,
        durationSec: Long,
        motion3d: String,
        pickedImageUri: Uri?
    ) {
        viewModelScope.launch {
            val savedPath = if (pickedImageUri != null) {
                copyPickedUriToFrameFile(context.applicationContext, projectId, "custom_${System.currentTimeMillis()}", pickedImageUri)
            } else ""
            repository.addCustomScene(
                projectId = projectId,
                nextSceneNumber = nextSceneNumber,
                chapterTitle = chapterTitle,
                narrationScript = narrationScript,
                factOverlay = factOverlay,
                durationSec = durationSec,
                motion3d = motion3d,
                localImagePath = savedPath
            ).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to add custom 3D scene."
            }
        }
    }

    fun attachPhotoToScene(
        context: Context,
        projectId: String,
        sceneId: String,
        pickedImageUri: Uri
    ) {
        viewModelScope.launch {
            val savedPath = copyPickedUriToFrameFile(
                context.applicationContext,
                projectId,
                "${sceneId}_${System.currentTimeMillis()}",
                pickedImageUri
            )
            if (savedPath.isBlank()) {
                _actionBanner.value = "Could not read selected photo."
                return@launch
            }
            repository.updateSceneImagePath(projectId, sceneId, savedPath).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to save scene photo."
            }
        }
    }

    private suspend fun copyPickedUriToFrameFile(
        appContext: Context,
        projectId: String,
        suffix: String,
        uri: Uri
    ): String = withContext(Dispatchers.IO) {
        try {
            val dir = File(filesDir, "frames").apply { mkdirs() }
            val file = File(dir, "${projectId}_${suffix}.jpg")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext ""
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed copying picked photo", e)
            ""
        }
    }

    fun updateSceneMotion3d(
        projectId: String,
        sceneId: String,
        motion3d: String
    ) {
        viewModelScope.launch {
            repository.updateSceneMotion3d(projectId, sceneId, motion3d).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to update 3D camera effect."
            }
        }
    }

    fun updateProject3dSettings(
        projectId: String,
        transition3d: String,
        particles: Boolean,
        intensity: Double
    ) {
        viewModelScope.launch {
            repository.updateProject3dSettings(
                projectId = projectId,
                transition3d = transition3d,
                particles = particles,
                intensity = intensity
            ).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to save 3D video settings."
            }
        }
    }

    fun updateSceneContent(
        projectId: String,
        sceneId: String,
        chapterTitle: String,
        narrationScript: String,
        factOverlay: String,
        durationSec: Long,
        motion3d: String
    ) {
        viewModelScope.launch {
            repository.updateSceneContent(
                projectId = projectId,
                sceneId = sceneId,
                chapterTitle = chapterTitle,
                narrationScript = narrationScript,
                factOverlay = factOverlay,
                durationSec = durationSec,
                motion3d = motion3d
            ).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to update scene."
            }
        }
    }

    fun generateMusicBlueprint(project: DocumentaryProject) {
        if (_musicLoading.value) return
        viewModelScope.launch {
            _musicLoading.value = true
            _musicError.value = null
            try {
                val design = aiEngine.generateMusicScoreBlueprint(
                    title = project.title,
                    topic = project.topic,
                    tone = project.tone,
                    narrativeArc = project.narrativeArc,
                    language = project.language
                )
                applyDesignToEngine(design)
                repository.saveMusicDesign(project.id, design).onFailure { err ->
                    _musicError.value = err.localizedMessage ?: "Failed to save score to cloud."
                }
            } catch (e: TimeoutCancellationException) {
                _musicError.value = "Music design timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Music blueprint failed", e)
                _musicError.value = e.localizedMessage ?: "Failed to generate music design."
            } finally {
                _musicLoading.value = false
            }
        }
    }

    fun applyDesignToEngine(design: MusicDesign) {
        musicEngine.updateParameters(
            preset = MusicPreset.fromWire(design.presetId),
            bpm = design.bpm.toInt(),
            pad = design.padLevel.toFloat(),
            pulse = design.pulseLevel.toFloat(),
            arp = design.arpLevel.toFloat(),
            bass = design.bassLevel.toFloat()
        )
    }

    fun saveMusicDesignChanges(projectId: String, design: MusicDesign) {
        applyDesignToEngine(design)
        viewModelScope.launch {
            repository.saveMusicDesign(projectId, design).onFailure { err ->
                _actionBanner.value = err.localizedMessage ?: "Failed to sync music mix."
            }
        }
    }

    fun exportDocumentaryMp4(
        context: Context,
        project: DocumentaryProject,
        scenes: List<StoryboardScene>
    ) {
        if (scenes.isEmpty() || _exportState.value is ExportVideoState.Exporting) return
        viewModelScope.launch {
            _exportState.value = ExportVideoState.Exporting(0.02f)
            try {
                val result = DocumentaryVideoExporter.exportMp4(
                    context = context.applicationContext,
                    projectTitle = project.title,
                    scenes = scenes,
                    transitionStyle = ThreeDTransitionStyle.fromWire(project.video3dTransition),
                    intensity = project.video3dIntensity.toFloat(),
                    showParticles = project.video3dParticles,
                    onProgress = { progress ->
                        _exportState.value = ExportVideoState.Exporting(progress)
                    }
                )
                _exportState.value = ExportVideoState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 export failed", e)
                _exportState.value = ExportVideoState.Error(
                    e.localizedMessage ?: "Video export failed on this device."
                )
            }
        }
    }

    fun resetExportState() {
        _exportState.value = ExportVideoState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        musicEngine.release()
    }

    companion object {
        fun provideFactory(
            context: Context,
            currentUserId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                DocuStudioViewModel(
                    repository = DocuRepository(appContext),
                    aiEngine = DocuAiEngine(),
                    musicEngine = AmbientMusicEngine(),
                    filesDir = appContext.filesDir,
                    currentUserId = currentUserId
                )
            }
        }
    }
}
