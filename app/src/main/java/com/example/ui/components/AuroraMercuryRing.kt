package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberChampagne
import com.example.ui.theme.AmberCore
import com.example.ui.theme.AmberEmber
import com.example.ui.theme.AmberRadiance
import com.example.ui.theme.MercuryDeep
import com.example.ui.theme.MercuryMist
import com.example.ui.theme.MercuryPearl
import com.example.ui.theme.MercuryShadow
import com.example.ui.theme.MercurySilver
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftError
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class OrbMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

@Composable
fun AuroraMercuryRing(
    mode: OrbMode,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    // Smooth continuous clock driven by Choreographer frames (60/120fps fluid motion).
    var timeSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val delta = (frameNanos - lastFrameNanos) / 1_000_000_000f
                    timeSeconds += delta.coerceAtMost(0.05f)
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val targetEnergy = when (mode) {
        OrbMode.IDLE -> 0.25f
        OrbMode.LISTENING -> 0.78f + (audioLevel * 0.42f)
        OrbMode.THINKING -> 0.62f
        OrbMode.SPEAKING -> 0.90f
        OrbMode.ERROR -> 0.35f
    }
    val targetAmberBlend = when (mode) {
        OrbMode.IDLE -> 0.28f
        OrbMode.LISTENING -> 0.96f
        OrbMode.THINKING -> 0.72f
        OrbMode.SPEAKING -> 0.68f
        OrbMode.ERROR -> 0.50f
    }
    val targetRipple = when (mode) {
        OrbMode.IDLE -> 0.08f
        OrbMode.LISTENING -> 0.45f + (audioLevel * 0.35f)
        OrbMode.THINKING -> 0.30f
        OrbMode.SPEAKING -> 1.0f
        OrbMode.ERROR -> 0.10f
    }
    val targetScale = when (mode) {
        OrbMode.IDLE -> 1.0f
        OrbMode.LISTENING -> 1.055f + (audioLevel * 0.055f)
        OrbMode.THINKING -> 0.985f
        OrbMode.SPEAKING -> 1.045f
        OrbMode.ERROR -> 0.97f
    }

    val energy by animateFloatAsState(
        targetValue = targetEnergy,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "orb_energy"
    )
    val amberBlend by animateFloatAsState(
        targetValue = targetAmberBlend,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 120f),
        label = "orb_amber_blend"
    )
    val rippleStrength by animateFloatAsState(
        targetValue = targetRipple,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 100f),
        label = "orb_ripple"
    )
    val scaleFactor by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 180f),
        label = "orb_scale"
    )

    val outerPath = remember { Path() }
    val innerPath = remember { Path() }
    val filamentPath = remember { Path() }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val floatY = sin(timeSeconds * 0.85f) * (minDim * 0.014f)
            val breathScale = 1f + sin(timeSeconds * 1.15f) * 0.018f
            val center = Offset(size.width * 0.5f, size.height * 0.5f + floatY)
            val baseRadius = minDim * 0.30f * scaleFactor * breathScale

            val primaryWarm = if (mode == OrbMode.ERROR) SoftError else AmberRadiance
            val coreWarm = if (mode == OrbMode.ERROR) SoftError else AmberCore

            // 1. Deep atmospheric obsidian-to-amber/mercury radial aura
            val ambientRadius = baseRadius * (2.05f + energy * 0.25f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lerp(MercurySilver, primaryWarm, amberBlend).copy(
                            alpha = 0.12f + energy * 0.16f
                        ),
                        lerp(MercuryShadow, AmberEmber, amberBlend).copy(
                            alpha = 0.08f + energy * 0.10f
                        ),
                        ObsidianVoid.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = ambientRadius
                ),
                radius = ambientRadius,
                center = center
            )

            // 2. Smooth outward aurora ripples when speaking / actively listening
            if (rippleStrength > 0.12f) {
                for (i in 0 until 3) {
                    val speed = if (mode == OrbMode.SPEAKING) 0.52f else 0.30f
                    val progress = ((timeSeconds * speed) + (i / 3f)) % 1f
                    val easedProgress = 1f - (1f - progress) * (1f - progress)
                    val rippleRadius = baseRadius * (1.03f + easedProgress * 0.72f)
                    val alpha = (1f - easedProgress) * (0.26f * rippleStrength)
                    if (alpha > 0.005f) {
                        val rippleColor = lerp(MercurySilver, primaryWarm, amberBlend * (1f - progress * 0.4f))
                        drawCircle(
                            color = rippleColor.copy(alpha = alpha),
                            radius = rippleRadius,
                            center = center,
                            style = Stroke(width = (1.5f + (1f - progress) * 2.5f).dp.toPx())
                        )
                    }
                }
            }

            // 3. Build organic multi-harmonic liquid paths
            val phaseSpeed = 0.7f + energy * 1.15f
            val wobbleScale = baseRadius * (0.022f + energy * 0.055f)
            val segments = 96

            buildOrganicPath(
                path = outerPath,
                center = center,
                baseRadius = baseRadius,
                wobbleAmp = wobbleScale,
                t = timeSeconds * phaseSpeed,
                phaseOffset = 0f,
                segments = segments
            )
            buildOrganicPath(
                path = innerPath,
                center = center,
                baseRadius = baseRadius * 0.945f,
                wobbleAmp = wobbleScale * 0.85f,
                t = timeSeconds * phaseSpeed * 0.88f,
                phaseOffset = 1.9f,
                segments = segments
            )
            buildOrganicPath(
                path = filamentPath,
                center = center,
                baseRadius = baseRadius * 1.035f,
                wobbleAmp = wobbleScale * 1.18f,
                t = timeSeconds * phaseSpeed * 1.12f,
                phaseOffset = 3.7f,
                segments = segments
            )

            val rotationDeg = (timeSeconds * (12f + energy * 24f)) % 360f
            val counterRotationDeg = (-timeSeconds * (9f + energy * 16f)) % 360f

            // 4. Layered soft outer halo strokes (API 24+ safe bloom)
            rotate(degrees = rotationDeg, pivot = center) {
                val glowBrush = Brush.sweepGradient(
                    colors = listOf(
                        lerp(MercurySilver, primaryWarm, amberBlend).copy(alpha = 0.22f + energy * 0.16f),
                        lerp(MercuryPearl, AmberChampagne, amberBlend).copy(alpha = 0.18f + energy * 0.14f),
                        lerp(MercuryShadow, AmberEmber, amberBlend).copy(alpha = 0.06f),
                        coreWarm.copy(alpha = 0.20f + amberBlend * 0.20f),
                        MercurySilver.copy(alpha = 0.14f),
                        lerp(MercurySilver, primaryWarm, amberBlend).copy(alpha = 0.22f + energy * 0.16f)
                    ),
                    center = center
                )
                drawPath(
                    path = outerPath,
                    brush = glowBrush,
                    style = Stroke(width = 34.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = outerPath,
                    brush = glowBrush,
                    style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 5. Inner obsidian void with subtle warm reflected rim light
            val coreVoidRadius = baseRadius * 0.90f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ObsidianVoid,
                        ObsidianVoid,
                        lerp(MercuryDeep, AmberEmber, amberBlend * 0.65f).copy(
                            alpha = 0.18f + energy * 0.16f
                        )
                    ),
                    center = center,
                    radius = coreVoidRadius * 1.06f
                ),
                radius = coreVoidRadius * 1.04f,
                center = center
            )

            // 6. Inner warm amber aurora ribbon (counter-rotating)
            rotate(degrees = counterRotationDeg, pivot = center) {
                val innerRibbonBrush = Brush.sweepGradient(
                    colors = listOf(
                        coreWarm.copy(alpha = 0.72f + amberBlend * 0.24f),
                        AmberChampagne.copy(alpha = 0.65f + amberBlend * 0.25f),
                        Color.Transparent,
                        primaryWarm.copy(alpha = 0.55f + amberBlend * 0.35f),
                        MercuryPearl.copy(alpha = 0.30f + (1f - amberBlend) * 0.35f),
                        coreWarm.copy(alpha = 0.72f + amberBlend * 0.24f)
                    ),
                    center = center
                )
                drawPath(
                    path = innerPath,
                    brush = innerRibbonBrush,
                    style = Stroke(
                        width = (5.5f + energy * 3.5f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 7. Primary sculpted liquid-mercury torus ring
            rotate(degrees = rotationDeg, pivot = center) {
                val mercuryBrush = Brush.sweepGradient(
                    0.00f to MercuryPearl.copy(alpha = 0.95f),
                    0.14f to MercurySilver.copy(alpha = 0.88f),
                    0.28f to lerp(MercuryShadow, AmberEmber, amberBlend * 0.6f).copy(alpha = 0.52f),
                    0.44f to lerp(MercuryMist, primaryWarm, amberBlend).copy(alpha = 0.94f),
                    0.56f to AmberChampagne.copy(alpha = 0.88f + amberBlend * 0.10f),
                    0.69f to lerp(MercuryDeep, coreWarm, amberBlend * 0.45f).copy(alpha = 0.48f),
                    0.85f to MercurySilver.copy(alpha = 0.90f),
                    1.00f to MercuryPearl.copy(alpha = 0.95f),
                    center = center
                )
                drawPath(
                    path = outerPath,
                    brush = mercuryBrush,
                    style = Stroke(
                        width = (7.2f + energy * 2.8f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Crisp specular metallic edge highlight
                val highlightBrush = Brush.sweepGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.Transparent,
                        AmberChampagne.copy(alpha = 0.62f + amberBlend * 0.30f),
                        Color.Transparent,
                        MercuryPearl.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.85f)
                    ),
                    center = center
                )
                drawPath(
                    path = outerPath,
                    brush = highlightBrush,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 8. Delicate floating spatial filament weaving around the outer edge
            rotate(degrees = counterRotationDeg * 1.4f, pivot = center) {
                val filamentBrush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        lerp(MercuryPearl, AmberChampagne, amberBlend).copy(alpha = 0.52f + energy * 0.25f),
                        Color.Transparent,
                        primaryWarm.copy(alpha = 0.38f + amberBlend * 0.40f),
                        Color.Transparent
                    ),
                    center = center
                )
                drawPath(
                    path = filamentPath,
                    brush = filamentBrush,
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 9. Focused orbiting shimmer arc when AI is thinking
            if (mode == OrbMode.THINKING) {
                val orbitAngle = (timeSeconds * 140f) % 360f
                val orbitRadius = baseRadius * 1.18f
                val rad = orbitAngle * (PI / 180.0)
                val dotPos = Offset(
                    center.x + (cos(rad) * orbitRadius).toFloat(),
                    center.y + (sin(rad) * orbitRadius).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AmberChampagne.copy(alpha = 0.95f),
                            AmberRadiance.copy(alpha = 0.45f),
                            Color.Transparent
                        ),
                        center = dotPos,
                        radius = 12.dp.toPx()
                    ),
                    radius = 12.dp.toPx(),
                    center = dotPos
                )
            }
        }
    }
}

private fun buildOrganicPath(
    path: Path,
    center: Offset,
    baseRadius: Float,
    wobbleAmp: Float,
    t: Float,
    phaseOffset: Float,
    segments: Int
) {
    path.reset()
    val twoPi = (2.0 * PI).toFloat()
    var firstX = 0f
    var firstY = 0f
    var prevX = 0f
    var prevY = 0f

    for (i in 0 until segments) {
        val theta = (i.toFloat() / segments.toFloat()) * twoPi
        val wave = sin(theta * 2f + t * 1.05f + phaseOffset) * 0.50f +
            sin(theta * 3f - t * 1.45f + phaseOffset * 1.3f) * 0.34f +
            sin(theta * 5f + t * 1.90f - phaseOffset * 0.7f) * 0.16f
        val r = baseRadius + wave * wobbleAmp
        val x = center.x + cos(theta) * r
        val y = center.y + sin(theta) * r

        if (i == 0) {
            firstX = x
            firstY = y
            path.moveTo(x, y)
        } else {
            val midX = (prevX + x) * 0.5f
            val midY = (prevY + y) * 0.5f
            path.quadraticTo(prevX, prevY, midX, midY)
        }
        prevX = x
        prevY = y
    }
    val endMidX = (prevX + firstX) * 0.5f
    val endMidY = (prevY + firstY) * 0.5f
    path.quadraticTo(prevX, prevY, endMidX, endMidY)
    path.close()
}
