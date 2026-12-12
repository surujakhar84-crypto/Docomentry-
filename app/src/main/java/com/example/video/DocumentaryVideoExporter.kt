package com.example.video

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.StoryboardScene
import com.example.model.ThreeDMotionStyle
import com.example.model.ThreeDTransitionStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ExportedVideoResult(
    val shareUri: Uri,
    val fileName: String,
    val savedToGallery: Boolean
)

object DocumentaryVideoExporter {

    private const val WIDTH = 1280
    private const val HEIGHT = 720
    private const val FPS = 16
    private const val BIT_RATE = 4_200_000

    suspend fun exportMp4(
        context: Context,
        projectTitle: String,
        scenes: List<StoryboardScene>,
        transitionStyle: ThreeDTransitionStyle = ThreeDTransitionStyle.CUBE_FLIP,
        intensity: Float = 0.75f,
        showParticles: Boolean = true,
        onProgress: (Float) -> Unit
    ): ExportedVideoResult = withContext(Dispatchers.Default) {
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = projectTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "docu3d" }
        val fileName = "${safeName}_3D_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.6f }
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val frameBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(180, 245, 166, 35)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F1EA")
            textSize = 42f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F1EA")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val factPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B0D12")
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5A623")
        }
        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 11, 13, 18)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 20f
            typeface = Typeface.MONOSPACE
        }

        val camera3d = Camera()
        val matrix3d = Matrix()

        val totalFrames = scenes.sumOf { (it.durationSec.coerceIn(3L, 20L).toInt()) * FPS }.coerceAtLeast(1)
        var frameCounter = 0

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) break
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) throw RuntimeException("Format changed twice")
                    trackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIndex >= 0) {
                    val encodedData = encoder.getOutputBuffer(outIndex)
                        ?: throw RuntimeException("encoderOutputBuffer $outIndex was null")
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size != 0 && muxerStarted) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                    }
                    encoder.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }

        try {
            scenes.forEach { scene ->
                val rawBitmap: Bitmap? = if (scene.localImagePath.isNotBlank() && File(scene.localImagePath).exists()) {
                    BitmapFactory.decodeFile(scene.localImagePath)
                } else null
                val sceneCardBitmap = buildSceneCardBitmap(scene, rawBitmap)
                rawBitmap?.recycle()

                val sceneFrames = (scene.durationSec.coerceIn(3L, 20L).toInt()) * FPS
                for (f in 0 until sceneFrames) {
                    val progress = f.toFloat() / sceneFrames.coerceAtLeast(1).toFloat()
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        draw3DDocumentaryFrame(
                            canvas = canvas,
                            scene = scene,
                            projectTitle = projectTitle,
                            sceneCardBitmap = sceneCardBitmap,
                            progress = progress,
                            transitionStyle = transitionStyle,
                            intensity = intensity,
                            showParticles = showParticles,
                            camera3d = camera3d,
                            matrix3d = matrix3d,
                            bgPaint = bgPaint,
                            gridPaint = gridPaint,
                            particlePaint = particlePaint,
                            frameBorderPaint = frameBorderPaint,
                            titlePaint = titlePaint,
                            subtitlePaint = subtitlePaint,
                            factPaint = factPaint,
                            badgePaint = badgePaint,
                            overlayPaint = overlayPaint,
                            monoPaint = monoPaint
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drainEncoder(false)
                    frameCounter++
                    onProgress((frameCounter.toFloat() / totalFrames.toFloat()).coerceIn(0f, 0.98f))
                }
                sceneCardBitmap.recycle()
            }
            drainEncoder(true)
        } finally {
            try {
                encoder.stop()
                encoder.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {
            }
            inputSurface.release()
        }

        var savedToGallery = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/DocuForge")
                }
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        outFile.inputStream().use { input -> input.copyTo(out) }
                    }
                    savedToGallery = true
                }
            } catch (_: Exception) {
                savedToGallery = false
            }
        }

        onProgress(1f)
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        ExportedVideoResult(shareUri = shareUri, fileName = fileName, savedToGallery = savedToGallery)
    }

    private fun buildSceneCardBitmap(scene: StoryboardScene, source: Bitmap?): Bitmap {
        val cardW = 1080
        val cardH = 560
        val bmp = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (source != null) {
            c.drawBitmap(source, Rect(0, 0, source.width, source.height), Rect(0, 0, cardW, cardH), p)
        } else {
            p.shader = LinearGradient(
                0f, 0f, cardW.toFloat(), cardH.toFloat(),
                Color.parseColor("#1D2330"),
                Color.parseColor("#0B0D12"),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, cardW.toFloat(), cardH.toFloat(), p)
            p.shader = null
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F5A623")
                textSize = 48f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            c.drawText(scene.chapterTitle.take(36), 60f, cardH * 0.5f, tp)
        }
        return bmp
    }

    private fun draw3DDocumentaryFrame(
        canvas: Canvas,
        scene: StoryboardScene,
        projectTitle: String,
        sceneCardBitmap: Bitmap,
        progress: Float,
        transitionStyle: ThreeDTransitionStyle,
        intensity: Float,
        showParticles: Boolean,
        camera3d: Camera,
        matrix3d: Matrix,
        bgPaint: Paint,
        gridPaint: Paint,
        particlePaint: Paint,
        frameBorderPaint: Paint,
        titlePaint: TextPaint,
        subtitlePaint: TextPaint,
        factPaint: TextPaint,
        badgePaint: Paint,
        overlayPaint: Paint,
        monoPaint: Paint
    ) {
        val rad = progress * 2f * PI.toFloat()
        val amp = intensity.coerceIn(0.1f, 1.0f)

        // 1. Deep Obsidian + Radial Amber/Cyan Backdrop
        bgPaint.color = Color.parseColor("#0B0D12")
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)
        bgPaint.shader = RadialGradient(
            WIDTH * (0.5f + 0.1f * sin(rad)),
            HEIGHT * 0.42f,
            WIDTH * 0.65f,
            intArrayOf(Color.argb(65, 245, 166, 35), Color.argb(35, 56, 189, 248), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)
        bgPaint.shader = null

        // 2. 3D Perspective Horizon Floor Grid
        val horizonY = HEIGHT * 0.52f
        val vanishX = WIDTH * 0.5f - sin(rad) * 38f * amp
        gridPaint.color = Color.argb(46, 56, 189, 248)
        for (i in -10..10) {
            canvas.drawLine(vanishX, horizonY, vanishX + i * 160f, HEIGHT.toFloat(), gridPaint)
        }
        gridPaint.color = Color.argb(38, 245, 166, 35)
        for (j in 1..6) {
            val df = ((j / 6f) + progress * 0.3f) % 1f
            val y = horizonY + (HEIGHT - horizonY) * (df * df)
            canvas.drawLine(0f, y, WIDTH.toFloat(), y, gridPaint)
        }

        // 3. Drifting 3D Depth Particles
        if (showParticles) {
            for (i in 0 until 24) {
                val px = (((i * 37) % 100) / 100f + progress * (0.14f + (i % 4) * 0.04f)) % 1f * WIDTH
                val py = (((i * 53 + 17) % 100) / 100f - progress * 0.12f + 1f) % 1f * HEIGHT
                particlePaint.color = if (i % 2 == 0) Color.argb(120, 245, 166, 35) else Color.argb(120, 56, 189, 248)
                canvas.drawCircle(px, py, 2.5f + (i % 4) * 1.5f, particlePaint)
            }
        }

        // 4. Compute 3D Camera Motion + Entry Transition
        val motion = ThreeDMotionStyle.fromWire(scene.motion3d)
        var rotX = 0f
        var rotY = 0f
        var rotZ = 0f
        var zOffset = 0f

        when (motion) {
            ThreeDMotionStyle.DEPTH_PARALLAX -> {
                rotY = sin(rad) * 12f * amp
                rotX = cos(rad) * 6f * amp
                zOffset = -40f * sin(rad * 0.5f) * amp
            }
            ThreeDMotionStyle.ORBIT_3D -> {
                rotY = sin(rad) * 18f * amp
                rotX = sin(rad * 2f) * 5f * amp
                rotZ = cos(rad) * 2f * amp
                zOffset = -30f * amp
            }
            ThreeDMotionStyle.DOLLY_TILT -> {
                rotX = (8f - progress * 14f) * amp
                rotY = sin(rad * 0.5f) * 6f * amp
                zOffset = -progress * 110f * amp
            }
            ThreeDMotionStyle.CUBE_REVEAL -> {
                rotY = (-16f + progress * 32f) * amp
                rotX = sin(rad) * 7f * amp
                zOffset = -40f * sin(progress * PI.toFloat())
            }
            ThreeDMotionStyle.HOLOGRAM_FLOAT -> {
                rotX = (11f + sin(rad) * 5f) * amp
                rotY = cos(rad) * 12f * amp
                zOffset = 45f - 25f * sin(rad)
            }
        }

        // Entry transition during first 15% of scene
        val entryT = (progress / 0.15f).coerceIn(0f, 1f)
        if (entryT < 1f) {
            when (transitionStyle) {
                ThreeDTransitionStyle.CUBE_FLIP -> {
                    rotY += (1f - entryT) * 72f
                    zOffset += (1f - entryT) * 120f
                }
                ThreeDTransitionStyle.DOOR_SWING -> {
                    rotX += (1f - entryT) * 45f
                }
                ThreeDTransitionStyle.DEPTH_ZOOM -> {
                    zOffset += (1f - entryT) * 320f
                    rotZ += (1f - entryT) * 8f
                }
            }
        }

        // Apply 3D projection matrix using android.graphics.Camera
        val cardW = sceneCardBitmap.width.toFloat()
        val cardH = sceneCardBitmap.height.toFloat()
        val centerX = WIDTH * 0.5f
        val centerY = HEIGHT * 0.44f

        camera3d.save()
        camera3d.setLocation(0f, 0f, -18f)
        camera3d.translate(0f, 0f, zOffset)
        camera3d.rotateX(rotX)
        camera3d.rotateY(rotY)
        camera3d.rotateZ(rotZ)
        camera3d.getMatrix(matrix3d)
        camera3d.restore()

        matrix3d.preTranslate(-cardW * 0.5f, -cardH * 0.5f)
        matrix3d.postTranslate(centerX, centerY)

        canvas.save()
        canvas.concat(matrix3d)
        canvas.drawBitmap(sceneCardBitmap, 0f, 0f, null)
        canvas.drawRect(0f, 0f, cardW, cardH, frameBorderPaint)
        canvas.restore()

        // 5. Floating Parallax Header, Fact Lower-Third & Narration Subtitles
        val parallaxX = -sin(rad) * 12f * amp
        canvas.drawText(
            "CH ${scene.sceneNumber.toString().padStart(2, '0')} • ${motion.label.uppercase()} • $projectTitle",
            56f + parallaxX * 0.5f, 54f, monoPaint
        )
        canvas.drawText(scene.chapterTitle, 56f + parallaxX * 0.5f, 102f, titlePaint)

        if (scene.factOverlay.isNotBlank()) {
            val badgeRect = RectF(56f + parallaxX, HEIGHT - 226f, WIDTH - 56f + parallaxX, HEIGHT - 174f)
            canvas.drawRoundRect(badgeRect, 10f, 10f, badgePaint)
            canvas.drawText("FACT • ${scene.factOverlay.take(78)}", 76f + parallaxX, HEIGHT - 192f, factPaint)
        }

        val subRect = RectF(56f, HEIGHT - 158f, WIDTH - 56f, HEIGHT - 36f)
        canvas.drawRoundRect(subRect, 14f, 14f, overlayPaint)
        val narration = scene.narrationScript.take(200)
        val layout = StaticLayout.Builder.obtain(
            narration, 0, narration.length, subtitlePaint, WIDTH - 152
        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .build()
        canvas.save()
        canvas.translate(76f, HEIGHT - 144f)
        layout.draw(canvas)
        canvas.restore()
    }
}
