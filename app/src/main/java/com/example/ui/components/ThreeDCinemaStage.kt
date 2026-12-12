package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.StoryboardScene
import com.example.model.ThreeDMotionStyle
import com.example.model.ThreeDTransitionStyle
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ResearchCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ParticleSeed(
    val xFrac: Float,
    val yFrac: Float,
    val speed: Float,
    val radius: Float,
    val isAmber: Boolean
)

@Composable
fun ThreeDCinemaStage(
    scene: StoryboardScene,
    isPlaying: Boolean,
    intensity: Float,
    showParticles: Boolean,
    transitionStyle: ThreeDTransitionStyle,
    transitionProgress: Float = 1f,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val motionStyle = ThreeDMotionStyle.fromWire(scene.motion3d)

    val bitmap: Bitmap? = remember(scene.localImagePath) {
        if (scene.localImagePath.isNotBlank() && File(scene.localImagePath).exists()) {
            BitmapFactory.decodeFile(scene.localImagePath)
        } else null
    }

    val particleSeeds = remember {
        List(24) { i ->
            ParticleSeed(
                xFrac = ((i * 37) % 100) / 100f,
                yFrac = ((i * 53 + 17) % 100) / 100f,
                speed = 0.5f + ((i * 19) % 10) * 0.12f,
                radius = 2f + (i % 4) * 1.4f,
                isAmber = i % 2 == 0
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "3d_stage")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "3d_phase"
    )

    val phase = if (isPlaying) animPhase else 0.25f
    val rad = phase * 2f * PI.toFloat()
    val amp = intensity.coerceIn(0.1f, 1.0f)

    // Compute per-preset 3D transform angles & depth offsets
    var rotX = 0f
    var rotY = 0f
    var rotZ = 0f
    var scale = 1f
    var transX = 0f
    var transY = 0f

    when (motionStyle) {
        ThreeDMotionStyle.DEPTH_PARALLAX -> {
            rotY = sin(rad) * 11f * amp
            rotX = cos(rad) * 6f * amp
            scale = 1.04f + 0.05f * sin(rad * 0.5f) * amp
            transX = -sin(rad) * 14f * amp
        }
        ThreeDMotionStyle.ORBIT_3D -> {
            rotY = sin(rad) * 18f * amp
            rotX = sin(rad * 2f) * 5f * amp
            rotZ = cos(rad) * 1.8f * amp
            scale = 1.06f + 0.04f * cos(rad) * amp
        }
        ThreeDMotionStyle.DOLLY_TILT -> {
            rotX = (8f - phase * 14f) * amp
            rotY = sin(rad * 0.5f) * 6f * amp
            scale = 1.0f + phase * 0.16f * amp
            transY = (0.5f - phase) * 16f * amp
        }
        ThreeDMotionStyle.CUBE_REVEAL -> {
            rotY = (-16f + phase * 32f) * amp
            rotX = sin(rad) * 7f * amp
            scale = 0.94f + 0.10f * sin(phase * PI.toFloat())
        }
        ThreeDMotionStyle.HOLOGRAM_FLOAT -> {
            rotX = (10f + sin(rad) * 5f) * amp
            rotY = cos(rad) * 12f * amp
            transY = sin(rad * 2f) * 10f * amp
            scale = 0.92f + 0.04f * sin(rad)
        }
    }

    // Apply 3D scene entry transition (transitionProgress: 0f -> 1f)
    val t = transitionProgress.coerceIn(0f, 1f)
    val enterAlpha = (t * 2.5f).coerceIn(0f, 1f)
    when (transitionStyle) {
        ThreeDTransitionStyle.CUBE_FLIP -> {
            rotY += (1f - t) * 75f
            scale *= (0.82f + 0.18f * t)
        }
        ThreeDTransitionStyle.DOOR_SWING -> {
            rotX += (1f - t) * 48f
            transY += (1f - t) * 40f
        }
        ThreeDTransitionStyle.DEPTH_ZOOM -> {
            scale *= (0.45f + 0.55f * t)
            rotZ += (1f - t) * 8f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianBg)
            .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
    ) {
        // Layer 1: 3D Perspective Horizon Grid & Floating Depth Particles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.54f

            // Ambient radial glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CinemaAmber.copy(alpha = 0.16f),
                        ResearchCyan.copy(alpha = 0.08f),
                        ObsidianBg
                    ),
                    center = Offset(w * (0.5f + 0.12f * sin(rad)), h * 0.45f),
                    radius = w * 0.8f
                )
            )

            // 3D perspective floor grid lines
            val vanishX = w * 0.5f - transX * 1.4f
            val numVLines = 12
            for (i in -numVLines..numVLines) {
                val bottomX = vanishX + i * (w * 0.14f)
                drawLine(
                    color = ResearchCyan.copy(alpha = 0.18f),
                    start = Offset(vanishX, horizonY),
                    end = Offset(bottomX, h),
                    strokeWidth = 1.2f
                )
            }
            val numHLines = 7
            for (j in 1..numHLines) {
                val depthFrac = ((j.toFloat() / numHLines) + phase * 0.2f) % 1f
                val y = horizonY + (h - horizonY) * (depthFrac * depthFrac)
                drawLine(
                    color = CinemaAmber.copy(alpha = 0.14f * depthFrac),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.2f
                )
            }

            // 3D Depth Particles
            if (showParticles) {
                particleSeeds.forEach { p ->
                    val px = ((p.xFrac + phase * 0.18f * p.speed) % 1f) * w
                    val py = ((p.yFrac - phase * 0.12f * p.speed + 1f) % 1f) * h
                    drawCircle(
                        color = (if (p.isAmber) CinemaAmber else ResearchCyan).copy(alpha = 0.45f),
                        radius = p.radius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // Layer 2: 3D Projected Cinema Frame Plane
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .graphicsLayer {
                    cameraDistance = 14f * density
                    rotationX = rotX
                    rotationY = rotY
                    rotationZ = rotZ
                    scaleX = scale
                    scaleY = scale
                    translationX = transX
                    translationY = transY
                    alpha = enterAlpha
                }
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(CinemaAmber.copy(alpha = 0.7f), ResearchCyan.copy(alpha = 0.5f))
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = scene.chapterTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(StudioSurfaceElevated, ObsidianBg)
                            )
                        )
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "SCENE ${scene.sceneNumber.toString().padStart(2, '0')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ResearchCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = scene.chapterTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = CinemaAmber,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Subtle cinema vignette
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
        }

        // Layer 3: Floating 3D Parallax Chapter & Fact Overlay (moves at counter-parallax depth)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
                .graphicsLayer {
                    cameraDistance = 16f * density
                    rotationY = rotY * 0.65f
                    rotationX = rotX * 0.65f
                    translationX = transX * 1.45f
                    translationY = transY * 1.25f
                    alpha = enterAlpha
                }
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ObsidianBg.copy(alpha = 0.75f),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text(
                    text = "${motionStyle.label.uppercase()} • ${scene.chapterTitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }

            if (scene.factOverlay.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CinemaAmber,
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = "FACT • ${scene.factOverlay}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ObsidianBg,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
