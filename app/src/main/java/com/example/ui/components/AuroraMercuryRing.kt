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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class OrbMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

private const val SPECTRUM_BANDS = 48
private const val ORGANIC_SEGMENTS = 128
private const val RIPPLE_SEGMENTS = 96
private const val BURST_POOL_SIZE = 5

private class BurstRipple {
    var active: Boolean = false
    var progress: Float = 0f
    var strength: Float = 0f
    var phaseSeed: Float = 0f
}

/**
 * Multi-layer liquid-mercury and warm amber-gold spatial aurora voice orb.
 * Features zero-allocation 60/120fps physics, feathered optical bloom, dual-harmonic
 * breathing pulse, a 48-band radial frequency-reactive halo, and burst ripples
 * driven by live microphone RMS (LISTENING) and TTS word boundaries (SPEAKING).
 */
@Composable
fun AuroraMercuryRing(
    mode: OrbMode,
    audioLevel: Float,
    speechBeat: Int = 0,
    modifier: Modifier = Modifier
) {
    val latestMode by rememberUpdatedState(mode)
    val latestAudioLevel by rememberUpdatedState(audioLevel)

    // Pre-allocated mutable simulation state (updated per Choreographer frame with zero allocations).
    val spectrumBands = remember { FloatArray(SPECTRUM_BANDS) }
    val burstPool = remember { Array(BURST_POOL_SIZE) { BurstRipple() } }
    val envState = remember {
        object {
            var smoothedAudio = 0f
            var bassEnergy = 0f
            var midEnergy = 0f
            var highEnergy = 0f
            var prevAudio = 0f
            var nextBurstSlot = 0
            var burstCooldown = 0f
        }
    }

    var timeSeconds by remember { mutableFloatStateOf(0f) }
    var lastSeenBeat by remember { mutableStateOf(speechBeat) }

    // Fire a crisp luminous burst ripple on each spoken word boundary.
    LaunchedEffect(speechBeat) {
        if (speechBeat != lastSeenBeat) {
            lastSeenBeat = speechBeat
            if (latestMode == OrbMode.SPEAKING) {
                val slot = burstPool[envState.nextBurstSlot]
                slot.active = true
                slot.progress = 0f
                slot.strength = (0.65f + latestAudioLevel * 0.45f).coerceIn(0.6f, 1.15f)
                slot.phaseSeed = timeSeconds * 3.1f + speechBeat * 1.37f
                envState.nextBurstSlot = (envState.nextBurstSlot + 1) % BURST_POOL_SIZE
                envState.smoothedAudio = max(envState.smoothedAudio, (0.55f + latestAudioLevel * 0.45f))
            }
        }
    }

    // Continuous Choreographer-synced physics loop (60/120fps).
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastFrameNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastFrameNanos = frameNanos
                val t = timeSeconds + dt
                timeSeconds = t

                val currentMode = latestMode
                val rawAudio = latestAudioLevel.coerceIn(0f, 1f)

                // Synthesize organic vocal cadence during SPEAKING to blend with TTS word pulses.
                val drivenLevel = when (currentMode) {
                    OrbMode.LISTENING -> max(rawAudio, 0.14f + abs(sin(t * 5.2f)) * 0.12f)
                    OrbMode.SPEAKING -> {
                        val cadence = (
                            0.28f +
                                abs(sin(t * 5.8f)) * 0.24f +
                                abs(sin(t * 9.2f + 1.1f)) * 0.14f +
                                sin(t * 2.4f) * 0.08f
                            ).coerceIn(0.18f, 0.78f)
                        max(rawAudio * 0.85f, cadence)
                    }
                    OrbMode.THINKING -> 0.18f + (sin(t * 3.1f) * 0.5f + 0.5f) * 0.16f
                    OrbMode.ERROR -> 0.10f + (sin(t * 3.6f) * 0.5f + 0.5f) * 0.08f
                    OrbMode.IDLE -> 0.03f
                }

                // Asymmetric envelope follower: snappy attack on voice peaks, silky exponential decay.
                val attackRate = 18f
                val releaseRate = if (currentMode == OrbMode.SPEAKING) 5.5f else 6.8f
                val rate = if (drivenLevel > envState.smoothedAudio) attackRate else releaseRate
                val blend = 1f - exp(-rate * dt)
                envState.smoothedAudio += (drivenLevel - envState.smoothedAudio) * blend

                // Detect sharp voice transients during LISTENING to spawn transient shockwave ripples.
                envState.burstCooldown = max(0f, envState.burstCooldown - dt)
                val rise = envState.smoothedAudio - envState.prevAudio
                if (currentMode == OrbMode.LISTENING && rise > 0.045f && envState.smoothedAudio > 0.24f && envState.burstCooldown <= 0f) {
                    val slot = burstPool[envState.nextBurstSlot]
                    slot.active = true
                    slot.progress = 0f
                    slot.strength = (0.55f + envState.smoothedAudio * 0.65f).coerceIn(0.55f, 1.2f)
                    slot.phaseSeed = t * 4.3f
                    envState.nextBurstSlot = (envState.nextBurstSlot + 1) % BURST_POOL_SIZE
                    envState.burstCooldown = 0.22f
                }
                envState.prevAudio = envState.smoothedAudio

                // Advance active burst ripples smoothly.
                val burstSpeed = if (currentMode == OrbMode.SPEAKING) 0.76f else 0.62f
                for (i in 0 until BURST_POOL_SIZE) {
                    val slot = burstPool[i]
                    if (slot.active) {
                        slot.progress += dt * burstSpeed
                        if (slot.progress >= 1f) {
                            slot.active = false
                            slot.progress = 0f
                        }
                    }
                }

                // Update 48 virtual audio frequency bands around the circumference (symmetric low→high→low).
                var bassSum = 0f
                var midSum = 0f
                var highSum = 0f
                val isReactive = currentMode == OrbMode.LISTENING || currentMode == OrbMode.SPEAKING
                val energyBase = envState.smoothedAudio
                val half = SPECTRUM_BANDS / 2

                for (i in 0 until SPECTRUM_BANDS) {
                    val mirrored = if (i < half) i else (SPECTRUM_BANDS - 1 - i)
                    val normFreq = mirrored.toFloat() / half.toFloat() // 0 = bass, 1 = air
                    val targetBand = if (isReactive) {
                        val harmonicA = sin(t * (3.8f + normFreq * 7.2f) + i * 0.58f) * 0.5f + 0.5f
                        val harmonicB = sin(t * (6.2f + normFreq * 9.5f) - i * 0.37f) * 0.5f + 0.5f
                        val weight = 1.0f - normFreq * 0.28f
                        (energyBase * weight * (0.28f + harmonicA * 0.44f + harmonicB * 0.28f))
                            .coerceIn(0f, 1.1f)
                    } else if (currentMode == OrbMode.THINKING) {
                        val sweep = sin((i.toFloat() / SPECTRUM_BANDS) * (2f * PI.toFloat()) - t * 3.4f) * 0.5f + 0.5f
                        sweep * 0.16f
                    } else {
                        0f
                    }
                    val bandLerp = 1f - exp(-(if (targetBand > spectrumBands[i]) 20f else 8f) * dt)
                    spectrumBands[i] += (targetBand - spectrumBands[i]) * bandLerp

                    when {
                        normFreq < 0.33f -> bassSum += spectrumBands[i]
                        normFreq < 0.66f -> midSum += spectrumBands[i]
                        else -> highSum += spectrumBands[i]
                    }
                }
                val third = SPECTRUM_BANDS / 3f
                envState.bassEnergy = bassSum / third
                envState.midEnergy = midSum / third
                envState.highEnergy = highSum / third
            }
        }
    }

    val targetEnergy = when (mode) {
        OrbMode.IDLE -> 0.24f
        OrbMode.LISTENING -> 0.84f
        OrbMode.THINKING -> 0.62f
        OrbMode.SPEAKING -> 0.72f
        OrbMode.ERROR -> 0.32f
    }
    val targetAmberBlend = when (mode) {
        OrbMode.IDLE -> 0.0f // Pure cyan/purple breathing glow matching Pangu identity
        OrbMode.LISTENING -> 0.88f
        OrbMode.THINKING -> 0.42f
        OrbMode.SPEAKING -> 0.78f
        OrbMode.ERROR -> 0.48f
    }
    val targetRipple = when (mode) {
        OrbMode.IDLE -> 0.03f
        OrbMode.LISTENING -> 1.0f
        OrbMode.THINKING -> 0.22f
        OrbMode.SPEAKING -> 0.72f
        OrbMode.ERROR -> 0.10f
    }
    val targetSpectrumAlpha = when (mode) {
        OrbMode.LISTENING -> 1.0f
        OrbMode.SPEAKING -> 0.82f
        OrbMode.THINKING -> 0.48f
        OrbMode.IDLE, OrbMode.ERROR -> 0f
    }
    val targetScale = when (mode) {
        OrbMode.IDLE -> 1.0f
        OrbMode.LISTENING -> 1.045f
        OrbMode.THINKING -> 0.985f
        OrbMode.SPEAKING -> 1.04f
        OrbMode.ERROR -> 0.97f
    }

    val energy by animateFloatAsState(
        targetValue = targetEnergy,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "orb_energy"
    )
    val amberBlend by animateFloatAsState(
        targetValue = targetAmberBlend,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 110f),
        label = "orb_amber_blend"
    )
    val rippleStrength by animateFloatAsState(
        targetValue = targetRipple,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 95f),
        label = "orb_ripple"
    )
    val spectrumVisibility by animateFloatAsState(
        targetValue = targetSpectrumAlpha,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 100f),
        label = "orb_spectrum_alpha"
    )
    val scaleFactor by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 160f),
        label = "orb_scale"
    )

    // Pre-allocated paths for zero GC pressure during animation.
    val outerPath = remember { Path() }
    val innerPath = remember { Path() }
    val filamentPath = remember { Path() }
    val ripplePath = remember { Path() }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val liveAudio = envState.smoothedAudio
            val bass = envState.bassEnergy
            val mid = envState.midEnergy
            val high = envState.highEnergy
            val dynamicEnergy = (energy + liveAudio * 0.55f).coerceIn(0.18f, 1.45f)

            // Dual-harmonic weightless floating and ultra-smooth bass-coupled breathing pulse.
            val floatY = (sin(timeSeconds * 0.82f) * 0.65f + sin(timeSeconds * 0.41f + 0.9f) * 0.35f) *
                (minDim * 0.013f)
            val panguCyan = Color(0xFF22D3EE)
            val panguPurple = Color(0xFFA855F7)
            val panguIndigo = Color(0xFF6366F1)
            val breathSpeed = when (mode) {
                OrbMode.IDLE -> 0.92f
                OrbMode.LISTENING -> 2.4f
                OrbMode.THINKING -> 1.6f
                OrbMode.SPEAKING -> 1.8f
                OrbMode.ERROR -> 1.4f
            }
            val breathAmp = when (mode) {
                OrbMode.IDLE -> 0.028f
                OrbMode.LISTENING -> 0.024f
                OrbMode.SPEAKING -> 0.032f
                else -> 0.016f
            }
            val breathScale = 1f +
                sin(timeSeconds * breathSpeed) * breathAmp +
                sin(timeSeconds * (breathSpeed * 0.48f) + 1.1f) * 0.008f +
                bass * 0.058f
            val center = Offset(size.width * 0.5f, size.height * 0.5f + floatY)
            val baseRadius = minDim * 0.285f * scaleFactor * breathScale

            val idleShimmer = (sin(timeSeconds * 0.65f) * 0.5f + 0.5f)
            val coolPrimary = lerp(panguCyan, panguPurple, idleShimmer)
            val coolSecondary = lerp(panguPurple, panguCyan, idleShimmer)
            val primaryWarm = if (mode == OrbMode.ERROR) SoftError else lerp(coolPrimary, AmberRadiance, amberBlend)
            val coreWarm = if (mode == OrbMode.ERROR) SoftError else lerp(coolSecondary, AmberCore, amberBlend)

            // 1. Wide feathered atmospheric cyan/purple (IDLE) → active glow halo
            val ambientRadius = baseRadius * (2.15f + dynamicEnergy * 0.28f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to primaryWarm.copy(
                            alpha = 0.14f + dynamicEnergy * 0.16f
                        ),
                        0.40f to lerp(coolSecondary, AmberEmber, amberBlend * 0.85f).copy(
                            alpha = 0.11f + dynamicEnergy * 0.11f
                        ),
                        0.72f to lerp(panguIndigo, AmberEmber, amberBlend).copy(alpha = 0.045f + bass * 0.06f),
                        1.00f to ObsidianVoid.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = ambientRadius
                ),
                radius = ambientRadius,
                center = center
            )

            // 2. Continuous organic frequency-deformed aurora ripples (fast waves in LISTENING, gentle in SPEAKING)
            if (rippleStrength > 0.08f) {
                val continuousCount = if (mode == OrbMode.LISTENING) 4 else 3
                val baseSpeed = when (mode) {
                    OrbMode.LISTENING -> 0.56f + bass * 0.34f
                    OrbMode.SPEAKING -> 0.34f + bass * 0.16f
                    else -> 0.26f
                }
                for (i in 0 until continuousCount) {
                    val progress = ((timeSeconds * baseSpeed) + (i / continuousCount.toFloat())) % 1f
                    val eased = 1f - (1f - progress) * (1f - progress)
                    val fadeCurve = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
                    val rippleRadius = baseRadius * (1.06f + eased * (0.72f + liveAudio * 0.20f))
                    val alpha = fadeCurve * rippleStrength * (0.14f + liveAudio * 0.18f)
                    if (alpha > 0.008f) {
                        val waveAmp = baseRadius * (0.012f + (mid * 0.038f + high * 0.022f)) * (1f - progress * 0.45f)
                        buildReactiveRipplePath(
                            path = ripplePath,
                            center = center,
                            radius = rippleRadius,
                            waveAmp = waveAmp,
                            t = timeSeconds * (1.5f + i * 0.45f),
                            phaseOffset = i * 2.15f,
                            spectrum = spectrumBands,
                            spectrumInfluence = 0.65f + liveAudio * 0.6f,
                            segments = RIPPLE_SEGMENTS
                        )
                        val rippleColor = lerp(MercurySilver, primaryWarm, amberBlend * (1f - progress * 0.32f))
                        drawPath(
                            path = ripplePath,
                            color = rippleColor.copy(alpha = alpha),
                            style = Stroke(
                                width = (0.9f + (1f - progress) * (1.6f + bass * 2.0f)).dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }

            // 3. Transient shockwave burst ripples triggered by spoken words / voice peaks
            for (i in 0 until BURST_POOL_SIZE) {
                val burst = burstPool[i]
                if (!burst.active) continue
                val p = burst.progress
                val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                val alpha = (1f - eased) * (1f - eased) * (0.38f * burst.strength)
                if (alpha > 0.006f) {
                    val burstRadius = baseRadius * (1.02f + eased * 0.88f)
                    val waveAmp = baseRadius * (0.020f + 0.035f * (1f - p)) * burst.strength
                    buildReactiveRipplePath(
                        path = ripplePath,
                        center = center,
                        radius = burstRadius,
                        waveAmp = waveAmp,
                        t = timeSeconds * 2.6f + burst.phaseSeed,
                        phaseOffset = burst.phaseSeed,
                        spectrum = spectrumBands,
                        spectrumInfluence = 0.85f,
                        segments = RIPPLE_SEGMENTS
                    )
                    val burstColor = lerp(AmberChampagne, primaryWarm, p * 0.65f)
                    // Soft halo under the burst crest
                    drawPath(
                        path = ripplePath,
                        color = burstColor.copy(alpha = alpha * 0.35f),
                        style = Stroke(
                            width = (6.5f - p * 4.0f).coerceAtLeast(1.5f).dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawPath(
                        path = ripplePath,
                        color = burstColor.copy(alpha = alpha),
                        style = Stroke(
                            width = (1.9f - p * 1.1f).coerceAtLeast(0.7f).dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            // 4. Delicate 48-node radial frequency-spectrum halo (Nothing OS precision × VisionOS light)
            if (spectrumVisibility > 0.02f) {
                val haloBaseRadius = baseRadius * (1.17f + bass * 0.06f)
                val twoPi = (2.0 * PI).toFloat()
                val rotOffset = timeSeconds * 0.22f
                val maxTickLen = baseRadius * 0.22f

                for (i in 0 until SPECTRUM_BANDS) {
                    val angle = (i.toFloat() / SPECTRUM_BANDS) * twoPi + rotOffset
                    val band = spectrumBands[i]
                    val tickLen = max(2.dp.toPx(), band * maxTickLen)
                    val innerR = haloBaseRadius - tickLen * 0.28f
                    val outerR = haloBaseRadius + tickLen * 0.72f
                    val cosA = cos(angle)
                    val sinA = sin(angle)
                    val start = Offset(center.x + cosA * innerR, center.y + sinA * innerR)
                    val end = Offset(center.x + cosA * outerR, center.y + sinA * outerR)
                    val alpha = spectrumVisibility * (0.14f + min(1f, band) * 0.62f)
                    val tickColor = lerp(MercuryPearl, AmberChampagne, (0.35f + band * 0.65f).coerceIn(0f, 1f))
                    drawLine(
                        color = tickColor.copy(alpha = alpha),
                        start = start,
                        end = end,
                        strokeWidth = (1.6f + band * 1.4f).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 5. Build ultra-smooth 128-segment multi-harmonic liquid-mercury paths
            val phaseSpeed = 0.62f + dynamicEnergy * 1.05f
            val wobbleScale = baseRadius * (0.018f + energy * 0.026f + mid * 0.056f + high * 0.024f)

            buildOrganicPath(
                path = outerPath,
                center = center,
                baseRadius = baseRadius,
                wobbleAmp = wobbleScale,
                t = timeSeconds * phaseSpeed,
                phaseOffset = 0f,
                spectrum = spectrumBands,
                spectrumWeight = if (mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING) 0.52f else 0.0f,
                segments = ORGANIC_SEGMENTS
            )
            buildOrganicPath(
                path = innerPath,
                center = center,
                baseRadius = baseRadius * (0.945f - bass * 0.018f),
                wobbleAmp = wobbleScale * 0.88f,
                t = timeSeconds * phaseSpeed * 0.86f,
                phaseOffset = 2.05f,
                spectrum = spectrumBands,
                spectrumWeight = if (mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING) 0.42f else 0.0f,
                segments = ORGANIC_SEGMENTS
            )
            buildOrganicPath(
                path = filamentPath,
                center = center,
                baseRadius = baseRadius * (1.045f + high * 0.04f),
                wobbleAmp = wobbleScale * 1.25f,
                t = timeSeconds * phaseSpeed * 1.15f,
                phaseOffset = 3.85f,
                spectrum = spectrumBands,
                spectrumWeight = if (mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING) 0.62f else 0.0f,
                segments = ORGANIC_SEGMENTS
            )

            val rotationRate = if (mode == OrbMode.THINKING) 58f else (10f + dynamicEnergy * 22f)
            val rotationDeg = (timeSeconds * rotationRate) % 360f
            val counterRotationDeg = (-timeSeconds * (if (mode == OrbMode.THINKING) 42f else 8f + dynamicEnergy * 17f)) % 360f

            // 6. Feathered multi-pass optical bloom (zero harsh banding on API 24+)
            rotate(degrees = rotationDeg, pivot = center) {
                val bloomBrush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to lerp(panguCyan, primaryWarm, amberBlend),
                        0.22f to lerp(MercuryPearl, AmberChampagne, amberBlend),
                        0.42f to lerp(panguPurple, AmberEmber, amberBlend),
                        0.62f to coreWarm,
                        0.82f to lerp(panguCyan, MercurySilver, amberBlend * 0.5f),
                        1.00f to lerp(panguCyan, primaryWarm, amberBlend)
                    ),
                    center = center
                )
                val bloomIntensity = 0.24f + dynamicEnergy * 0.16f + bass * 0.10f
                // 5 feathered layers from ultra-wide whisper to tight radiant core
                drawPath(
                    path = outerPath,
                    brush = bloomBrush,
                    alpha = bloomIntensity * 0.12f,
                    style = Stroke(width = 48.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = outerPath,
                    brush = bloomBrush,
                    alpha = bloomIntensity * 0.18f,
                    style = Stroke(width = 34.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = outerPath,
                    brush = bloomBrush,
                    alpha = bloomIntensity * 0.28f,
                    style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = outerPath,
                    brush = bloomBrush,
                    alpha = bloomIntensity * 0.42f,
                    style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 7. Deep obsidian inner void with breathing warm caustic rim reflection
            val coreVoidRadius = baseRadius * 0.90f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to ObsidianVoid,
                        0.74f to ObsidianVoid,
                        0.92f to lerp(MercuryDeep, AmberEmber, amberBlend * 0.72f).copy(
                            alpha = 0.14f + dynamicEnergy * 0.14f + bass * 0.10f
                        ),
                        1.00f to lerp(MercurySilver, primaryWarm, amberBlend).copy(
                            alpha = 0.10f + bass * 0.12f
                        )
                    ),
                    center = center,
                    radius = coreVoidRadius * 1.07f
                ),
                radius = coreVoidRadius * 1.06f,
                center = center
            )

            // 8. Inner counter-rotating warm amber aurora ribbon
            rotate(degrees = counterRotationDeg, pivot = center) {
                val innerRibbonBrush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to coreWarm.copy(alpha = 0.76f + amberBlend * 0.20f),
                        0.20f to AmberChampagne.copy(alpha = 0.68f + amberBlend * 0.24f),
                        0.40f to Color.Transparent,
                        0.62f to primaryWarm.copy(alpha = 0.58f + amberBlend * 0.34f),
                        0.82f to MercuryPearl.copy(alpha = 0.32f + (1f - amberBlend) * 0.32f),
                        1.00f to coreWarm.copy(alpha = 0.76f + amberBlend * 0.20f)
                    ),
                    center = center
                )
                drawPath(
                    path = innerPath,
                    brush = innerRibbonBrush,
                    style = Stroke(
                        width = (4.8f + dynamicEnergy * 2.8f + bass * 1.8f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 9. Primary sculpted liquid-mercury torus ring with specular caustic edge
            rotate(degrees = rotationDeg, pivot = center) {
                val mercuryBrush = Brush.sweepGradient(
                    0.00f to MercuryPearl.copy(alpha = 0.96f),
                    0.15f to MercurySilver.copy(alpha = 0.90f),
                    0.30f to lerp(MercuryShadow, AmberEmber, amberBlend * 0.62f).copy(alpha = 0.48f),
                    0.46f to lerp(MercuryMist, primaryWarm, amberBlend).copy(alpha = 0.96f),
                    0.58f to AmberChampagne.copy(alpha = 0.90f + amberBlend * 0.08f),
                    0.71f to lerp(MercuryDeep, coreWarm, amberBlend * 0.48f).copy(alpha = 0.46f),
                    0.86f to MercurySilver.copy(alpha = 0.92f),
                    1.00f to MercuryPearl.copy(alpha = 0.96f),
                    center = center
                )
                drawPath(
                    path = outerPath,
                    brush = mercuryBrush,
                    style = Stroke(
                        width = (6.0f + dynamicEnergy * 2.2f + bass * 1.6f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                val highlightBrush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to Color.White.copy(alpha = 0.90f),
                        0.18f to Color.Transparent,
                        0.45f to AmberChampagne.copy(alpha = 0.68f + amberBlend * 0.26f),
                        0.68f to Color.Transparent,
                        0.88f to MercuryPearl.copy(alpha = 0.58f),
                        1.00f to Color.White.copy(alpha = 0.90f)
                    ),
                    center = center
                )
                drawPath(
                    path = outerPath,
                    brush = highlightBrush,
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 10. Delicate high-frequency outer spatial filament
            rotate(degrees = counterRotationDeg * 1.38f, pivot = center) {
                val filamentBrush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.24f to lerp(MercuryPearl, AmberChampagne, amberBlend).copy(
                            alpha = 0.46f + dynamicEnergy * 0.22f
                        ),
                        0.48f to Color.Transparent,
                        0.74f to primaryWarm.copy(alpha = 0.36f + amberBlend * 0.38f),
                        1.00f to Color.Transparent
                    ),
                    center = center
                )
                drawPath(
                    path = filamentPath,
                    brush = filamentBrush,
                    style = Stroke(width = (1.0f + high * 0.8f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 11. Graceful rotating/shimmering ring & orbiting comet arc when AI is thinking
            if (mode == OrbMode.THINKING) {
                val shimmerAngle = (timeSeconds * 195f) % 360f
                val orbitRadius = baseRadius * 1.18f
                rotate(degrees = shimmerAngle, pivot = center) {
                    val shimmerRingBrush = Brush.sweepGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.35f to panguCyan.copy(alpha = 0.65f),
                            0.55f to panguPurple.copy(alpha = 0.72f),
                            0.75f to AmberChampagne.copy(alpha = 0.85f),
                            1.00f to Color.Transparent
                        ),
                        center = center
                    )
                    drawCircle(
                        brush = shimmerRingBrush,
                        radius = orbitRadius,
                        center = center,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                for (tail in 0 until 7) {
                    val deg = shimmerAngle - tail * 7.0f
                    val rad = deg * (PI / 180.0)
                    val pos = Offset(
                        center.x + (cos(rad) * orbitRadius).toFloat(),
                        center.y + (sin(rad) * orbitRadius).toFloat()
                    )
                    val falloff = 1f - (tail / 7f)
                    val r = (10f * falloff + 2.5f).dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                lerp(panguCyan, AmberChampagne, 1f - falloff).copy(alpha = 0.90f * falloff * falloff),
                                panguPurple.copy(alpha = 0.42f * falloff),
                                Color.Transparent
                            ),
                            center = pos,
                            radius = r
                        ),
                        radius = r,
                        center = pos
                    )
                }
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
    spectrum: FloatArray,
    spectrumWeight: Float,
    segments: Int
) {
    path.reset()
    val twoPi = (2.0 * PI).toFloat()
    val bandCount = spectrum.size
    var firstX = 0f
    var firstY = 0f
    var prevX = 0f
    var prevY = 0f

    for (i in 0 until segments) {
        val frac = i.toFloat() / segments.toFloat()
        val theta = frac * twoPi
        val wave = sin(theta * 2f + t * 1.05f + phaseOffset) * 0.48f +
            sin(theta * 3f - t * 1.42f + phaseOffset * 1.3f) * 0.34f +
            sin(theta * 5f + t * 1.92f - phaseOffset * 0.7f) * 0.18f

        val bandIdx = (frac * bandCount).toInt().coerceIn(0, bandCount - 1)
        val bandNext = (bandIdx + 1) % bandCount
        val bandFrac = (frac * bandCount) - bandIdx
        val bandValue = spectrum[bandIdx] * (1f - bandFrac) + spectrum[bandNext] * bandFrac

        val r = baseRadius + wave * wobbleAmp + bandValue * (wobbleAmp * spectrumWeight)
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

private fun buildReactiveRipplePath(
    path: Path,
    center: Offset,
    radius: Float,
    waveAmp: Float,
    t: Float,
    phaseOffset: Float,
    spectrum: FloatArray,
    spectrumInfluence: Float,
    segments: Int
) {
    path.reset()
    val twoPi = (2.0 * PI).toFloat()
    val bandCount = spectrum.size
    var firstX = 0f
    var firstY = 0f
    var prevX = 0f
    var prevY = 0f

    for (i in 0 until segments) {
        val frac = i.toFloat() / segments.toFloat()
        val theta = frac * twoPi
        val harmonic = sin(theta * 3f + t * 1.3f + phaseOffset) * 0.55f +
            sin(theta * 6f - t * 2.1f + phaseOffset * 0.6f) * 0.45f

        val bandIdx = (frac * bandCount).toInt().coerceIn(0, bandCount - 1)
        val bandNext = (bandIdx + 1) % bandCount
        val bandFrac = (frac * bandCount) - bandIdx
        val bandValue = spectrum[bandIdx] * (1f - bandFrac) + spectrum[bandNext] * bandFrac

        val r = radius + (harmonic * 0.6f + bandValue * spectrumInfluence) * waveAmp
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
