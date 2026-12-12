package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.MusicDesign
import com.example.model.MusicPreset
import com.example.model.ResearchFact
import com.example.model.StoryboardScene
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "DocuAiEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class DeepResearchOutput(
    val suggestedTitle: String,
    val researchSummary: String,
    val narrativeArc: String,
    val facts: List<ResearchFact>
)

class DocuAiEngine {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. Deep Research Schema & Models ---
    private val researchSchema = Schema.obj(
        properties = mapOf(
            "suggestedTitle" to Schema.string(description = "Compelling documentary film title"),
            "researchSummary" to Schema.string(description = "Comprehensive deep research executive summary covering context, discoveries, and significance"),
            "narrativeArc" to Schema.string(description = "Four-act documentary narrative arc: Hook, Investigation, Climax, Resolution"),
            "facts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "headline" to Schema.string(description = "Concise fact or timeline headline"),
                        "detail" to Schema.string(description = "Deep, factual explanation with concrete specifics, numbers, or dates"),
                        "eraOrDate" to Schema.string(description = "Year, date, or historical era"),
                        "category" to Schema.enumeration(listOf("FACT", "TIMELINE", "INSIGHT", "SOURCE")),
                        "verificationNote" to Schema.string(description = "How this fact is established or cross-checked"),
                        "sourceSuggestion" to Schema.string(description = "Archival, scientific, or institutional reference source"),
                        "confidence" to Schema.enumeration(listOf("HIGH", "MEDIUM", "ARCHIVAL"))
                    )
                ),
                description = "8 to 10 verified facts, timeline milestones, and deep insights"
            )
        )
    )

    private fun researchConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = researchSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryResearchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = researchConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackResearchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = researchConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 2. Storyboard Schema & Models ---
    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(),
                        "chapterTitle" to Schema.string(description = "Cinematic chapter or scene title"),
                        "durationSec" to Schema.integer(description = "Duration in seconds between 6 and 18"),
                        "visualDirection" to Schema.string(description = "Camera angle, movement, lighting, and atmosphere"),
                        "imagePrompt" to Schema.string(description = "Detailed photorealistic 16:9 documentary still prompt in English for image generation, no text in image"),
                        "narrationScript" to Schema.string(description = "Spoken voiceover script for this scene in the requested documentary language"),
                        "factOverlay" to Schema.string(description = "Short punchy on-screen lower-third fact banner"),
                        "musicCue" to Schema.string(description = "Musical intensity and instrument cue for this scene")
                    )
                ),
                description = "6 cinematic documentary scenes forming a complete narrative arc"
            )
        )
    )

    private fun storyboardConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storyboardSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = storyboardConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = storyboardConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 3. Music Design Schema & Models ---
    private val musicSchema = Schema.obj(
        properties = mapOf(
            "scoreTitle" to Schema.string(description = "Name of the documentary original score suite"),
            "mood" to Schema.string(description = "Emotional character of the music"),
            "bpm" to Schema.integer(description = "Tempo in beats per minute between 56 and 130"),
            "musicalKey" to Schema.string(description = "Musical key and mode, e.g. D Minor or C Lydian"),
            "chordProgression" to Schema.string(description = "4-chord harmonic progression, e.g. Dm - Bb - F - C"),
            "instruments" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 cinematic instruments or synth textures"
            ),
            "cueNotes" to Schema.string(description = "Detailed act-by-act sound design and music transition guide"),
            "presetId" to Schema.enumeration(listOf("MYSTERY", "WONDER", "TENSION", "HOPE", "EPIC")),
            "padLevel" to Schema.double(description = "0.0 to 1.0 ambient pad level"),
            "pulseLevel" to Schema.double(description = "0.0 to 1.0 rhythmic pulse level"),
            "arpLevel" to Schema.double(description = "0.0 to 1.0 melodic arpeggio level"),
            "bassLevel" to Schema.double(description = "0.0 to 1.0 sub-bass drone level")
        )
    )

    private fun musicConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = musicSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryMusicModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = musicConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackMusicModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = musicConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 4. Multi-turn Research Chat Models ---
    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = chatConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = chatConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 5. Image Generation Model (Nano Banana 2.1) ---
    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    suspend fun runDeepResearch(
        topic: String,
        angle: String,
        language: String,
        tone: String
    ): DeepResearchOutput {
        val prompt = """
            You are an elite documentary investigative researcher and historian.
            Perform deep, rigorous research on this documentary subject:
            - Topic: $topic
            - Editorial Angle: ${angle.ifBlank { "Uncover hidden truths, turning points, and surprising verified facts" }}
            - Tone: $tone
            - Output Language for text fields (title, summary, narrativeArc, headlines, details, verificationNote): $language

            Provide 8 to 10 concrete, high-signal facts, timeline milestones, hidden insights, and primary source leads.
            Be accurate, avoid vague filler, and clearly note verification context in verificationNote.
        """.trimIndent()

        val jsonStr = runWithFallback(primaryResearchModel, fallbackResearchModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Deep research returned an empty response.")

        val root = JSONObject(jsonStr)
        val factsArray = root.optJSONArray("facts")
        val facts = buildList {
            if (factsArray != null) {
                for (i in 0 until factsArray.length()) {
                    val obj = factsArray.getJSONObject(i)
                    add(
                        ResearchFact(
                            headline = obj.optString("headline", "Key Finding"),
                            detail = obj.optString("detail", ""),
                            eraOrDate = obj.optString("eraOrDate", ""),
                            category = obj.optString("category", "FACT"),
                            verificationNote = obj.optString("verificationNote", ""),
                            sourceSuggestion = obj.optString("sourceSuggestion", ""),
                            confidence = obj.optString("confidence", "HIGH"),
                            sortOrder = i.toLong()
                        )
                    )
                }
            }
        }
        return DeepResearchOutput(
            suggestedTitle = root.optString("suggestedTitle", topic.take(80)),
            researchSummary = root.optString("researchSummary", ""),
            narrativeArc = root.optString("narrativeArc", ""),
            facts = facts
        )
    }

    suspend fun generateDocumentaryStoryboard(
        title: String,
        topic: String,
        researchSummary: String,
        narrativeArc: String,
        facts: List<ResearchFact>,
        language: String,
        tone: String
    ): List<StoryboardScene> {
        val factDigest = facts.take(10).joinToString("\n") {
            "- [${it.eraOrDate}] ${it.headline}: ${it.detail}"
        }
        val prompt = """
            You are an award-winning documentary director and screenwriter.
            Build a 6-scene documentary film storyboard and narration script.
            - Documentary Title: $title
            - Topic: $topic
            - Tone: $tone
            - Narration & Overlay Language: $language
            - Executive Summary: $researchSummary
            - Narrative Arc: $narrativeArc
            - Key Verified Facts:
            $factDigest

            Rules:
            - Make 6 cohesive scenes (sceneNumber 1 to 6), each 8 to 14 seconds.
            - Write vivid narrationScript in $language suitable for documentary voiceover.
            - Write factOverlay as a short, punchy on-screen lower-third in $language (under 140 chars).
            - Write imagePrompt in English describing a cinematic 16:9 photorealistic documentary still (no text/words inside the image).
        """.trimIndent()

        val jsonStr = runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Storyboard generation returned an empty response.")

        val root = JSONObject(jsonStr)
        val arr = root.optJSONArray("scenes")
        return buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        StoryboardScene(
                            sceneNumber = (i + 1).toLong(),
                            chapterTitle = obj.optString("chapterTitle", "Chapter ${i + 1}"),
                            durationSec = obj.optLong("durationSec", 10L).coerceIn(5L, 30L),
                            visualDirection = obj.optString("visualDirection", ""),
                            imagePrompt = obj.optString("imagePrompt", ""),
                            narrationScript = obj.optString("narrationScript", ""),
                            factOverlay = obj.optString("factOverlay", ""),
                            musicCue = obj.optString("musicCue", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun generateMusicScoreBlueprint(
        title: String,
        topic: String,
        tone: String,
        narrativeArc: String,
        language: String
    ): MusicDesign {
        val prompt = """
            You are a film composer designing an original documentary soundtrack.
            Design a custom musical score for:
            - Title: $title
            - Topic: $topic
            - Tone: $tone
            - Narrative Arc: $narrativeArc
            - Language for scoreTitle, mood, and cueNotes: $language

            Choose the closest presetId from [MYSTERY, WONDER, TENSION, HOPE, EPIC],
            an appropriate bpm (56..130), musicalKey, chordProgression, 4-6 instruments,
            and balanced synth mix levels (padLevel, pulseLevel, arpLevel, bassLevel between 0.0 and 1.0).
        """.trimIndent()

        val jsonStr = runWithFallback(primaryMusicModel, fallbackMusicModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Music design returned an empty response.")

        val obj = JSONObject(jsonStr)
        val instArr = obj.optJSONArray("instruments")
        val instruments = buildList {
            if (instArr != null) {
                for (i in 0 until instArr.length()) {
                    add(instArr.optString(i))
                }
            }
        }.filter { it.isNotBlank() }

        val preset = MusicPreset.fromWire(obj.optString("presetId", "MYSTERY"))
        return MusicDesign(
            scoreTitle = obj.optString("scoreTitle", "$title — Original Score"),
            mood = obj.optString("mood", "Atmospheric Documentary"),
            bpm = obj.optLong("bpm", preset.defaultBpm.toLong()).coerceIn(45L, 180L),
            musicalKey = obj.optString("musicalKey", preset.defaultKey),
            chordProgression = obj.optString("chordProgression", "Dm - Bb - F - C"),
            instruments = instruments.ifEmpty { listOf("Analog Warm Pad", "Felt Piano", "Cello Drone", "Sub Pulse") },
            cueNotes = obj.optString("cueNotes", ""),
            presetId = preset.wireValue,
            padLevel = obj.optDouble("padLevel", preset.defaultPad).coerceIn(0.0, 1.0),
            pulseLevel = obj.optDouble("pulseLevel", preset.defaultPulse).coerceIn(0.0, 1.0),
            arpLevel = obj.optDouble("arpLevel", preset.defaultArp).coerceIn(0.0, 1.0),
            bassLevel = obj.optDouble("bassLevel", preset.defaultBass).coerceIn(0.0, 1.0)
        )
    }

    fun askFollowUpResearchStream(
        topic: String,
        researchSummary: String,
        history: List<Content>,
        question: String,
        language: String
    ): Flow<String> = flow {
        val systemPrimer = """
            Context: Documentary topic "$topic".
            Existing research summary: $researchSummary
            Answer the user's deep-research follow-up question accurately in $language,
            with concrete facts, dates, and source suggestions.
        """.trimIndent()
        val seededHistory = buildList {
            add(content("user") { text(systemPrimer) })
            add(content("model") { text("Understood. I am ready to provide deep verified documentary research.") })
            addAll(history)
        }
        val responseText = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = seededHistory)
            val sb = StringBuilder()
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString()
        }
        emit(responseText)
    }

    suspend fun generateSceneFrame(imagePrompt: String): Bitmap {
        val fullPrompt = "$imagePrompt. Cinematic documentary 16:9 film frame, dramatic natural lighting, 35mm film texture, high detail, no text or watermarks."
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            imageModel.generateContent(fullPrompt)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("No image was returned by the image generation model.")
    }
}
