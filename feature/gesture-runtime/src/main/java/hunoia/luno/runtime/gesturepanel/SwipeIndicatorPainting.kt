package hunoia.luno.runtime.gesturepanel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import hunoia.luno.config.model.CometIndicator
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.GlowIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import hunoia.luno.config.model.RippleIndicator
import hunoia.luno.config.model.WaveIndicator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal data class FluidGeometry(
    val preset: IndicatorPreset,
    val frame: EdgeFrame,
    val span: DragSpan,
    val originTangent: Float,
    val fingerTangent: Float,
    val radius: Float,
    val peek: Float,
    val alpha: Float,
    val color: Color,
    val secondary: Color,
    val strokeColor: Color,
    val strokeWidthPx: Float,
    val phase: Float,
    /** 预设级调色板解析出的颜色；空 = 使用 [color] / [secondary] 快照。 */
    val paletteColors: List<Color> = emptyList(),
    /** 彗尾方向：+1 = 切向正向，-1 = 切向负向。 */
    val cometDirection: Float = 1f,
    /** 果冻挤压量（-0.35–0.35）：速度越快肩部越被拉宽 / 压窄。 */
    val jellyStretch: Float = 0f,
)

private const val TwoPi = (PI * 2).toFloat()

private fun Path.lineTo(point: Offset) = lineTo(point.x, point.y)

private fun Path.moveTo(point: Offset) = moveTo(point.x, point.y)

private fun Path.cubicTo(control1: Offset, control2: Offset, end: Offset) = cubicTo(control1.x, control1.y, control2.x, control2.y, end.x, end.y)

/** 通用流体剖面：tip=0 是平顶胶囊，tip=1 收成水滴尖。 */
private fun fluidBody(g: FluidGeometry, peek: Float = g.peek): Path {
    val params = g.preset.fluid ?: FluidIndicator()
    val tip = params.tipPercent.coerceIn(0f, 1f)
    // 果冻挤压：速度越快肩部沿切向被拉宽（正）/ 压窄（负），高度由弹簧峰值补偿，
    // 保住「体积感」——拉宽时略压扁，压窄时略拔高。
    val stretch = if (g.preset.family == IndicatorFamily.Fluid) g.jellyStretch.coerceIn(-0.35f, 0.35f) else 0f
    val shoulder = (
        g.radius * params.shoulderPercent.coerceIn(0.1f, 1f) * (1f + stretch)
        ).coerceAtLeast(1f)
    val squash = 1f - stretch * 0.55f
    val bodyPeek = peek * squash
    val corner = (bodyPeek * params.cornerPercent.coerceIn(0f, 1f)).coerceAtLeast(1f)
    val finger = g.fingerTangent
    val start = g.span.start
    val end = g.span.end
    val p = bodyPeek
    return Path().apply {
        moveTo(g.frame.point(start, 0f))
        if (corner > 0.5f && tip < 0.95f) {
            lineTo(g.frame.point(start, p - corner))
            quadraticBezierTo(
                g.frame.point(start, p).x,
                g.frame.point(start, p).y,
                g.frame.point(start + corner, p).x,
                g.frame.point(start + corner, p).y,
            )
        } else {
            lineTo(g.frame.point(start, p))
        }
        val spread = shoulder * (1f - tip * 0.4f)
        val leftShoulder = (finger - spread).coerceAtLeast(start)
        val rightShoulder = (finger + spread).coerceAtMost(end)
        lineTo(g.frame.point(leftShoulder, p))
        if (tip > 0.05f) {
            // 真水滴：肩部保持 p，指尖抬到 peak，用两段 quadratic 形成尖端。
            val peak = p * (1f + tip * 0.55f)
            quadraticBezierTo(
                g.frame.point(finger - shoulder * 0.34f, p * 0.92f).x,
                g.frame.point(finger - shoulder * 0.34f, p * 0.92f).y,
                g.frame.point(finger, peak).x,
                g.frame.point(finger, peak).y,
            )
            quadraticBezierTo(
                g.frame.point(finger + shoulder * 0.34f, p * 0.92f).x,
                g.frame.point(finger + shoulder * 0.34f, p * 0.92f).y,
                g.frame.point(rightShoulder, p).x,
                g.frame.point(rightShoulder, p).y,
            )
        } else {
            cubicTo(
                g.frame.point(finger - shoulder * 0.25f, p * (0.9f + 0.1f * tip)),
                g.frame.point(finger - shoulder * 0.05f, p),
                g.frame.point(finger, p),
            )
            cubicTo(
                g.frame.point(finger + shoulder * 0.05f, p),
                g.frame.point(finger + shoulder * 0.25f, p * (0.9f + 0.1f * tip)),
                g.frame.point(rightShoulder, p),
            )
        }
        lineTo(g.frame.point(end - corner, p))
        if (corner > 0.5f && tip < 0.95f) {
            quadraticBezierTo(
                g.frame.point(end, p).x,
                g.frame.point(end, p).y,
                g.frame.point(end, p - corner).x,
                g.frame.point(end, p - corner).y,
            )
        }
        lineTo(g.frame.point(end, 0f))
        close()
    }
}

/** 贴边的一条窄带：Glow / Neon 的实体。 */
private fun edgeBandPath(g: FluidGeometry, height: Float): Path {
    val inset = (g.radius * 0.15f).coerceAtLeast(1f)
    val start = (g.span.start + inset).coerceAtMost(g.fingerTangent)
    val end = (g.span.end - inset).coerceAtLeast(g.fingerTangent)
    val h = height.coerceAtLeast(1f)
    return Path().apply {
        moveTo(g.frame.point(start, 0f))
        lineTo(g.frame.point(start, h * 0.5f))
        quadraticBezierTo(
            g.frame.point(start, h).x,
            g.frame.point(start, h).y,
            g.frame.point(start + inset * 0.5f, h).x,
            g.frame.point(start + inset * 0.5f, h).y,
        )
        lineTo(g.frame.point(end - inset * 0.5f, h))
        quadraticBezierTo(
            g.frame.point(end, h).x,
            g.frame.point(end, h).y,
            g.frame.point(end, h * 0.5f).x,
            g.frame.point(end, h * 0.5f).y,
        )
        lineTo(g.frame.point(end, 0f))
        close()
    }
}

/**
 * 光刃：`taperPercent` 是真刀形——指尖侧收出锐尖（刃尖），反向渐细成刃尾；
 * `height` 是刃根厚度。刃尖 / 刃尾深度都收敛到 0，永远贴回屏幕边。
 */
private fun bladePath(g: FluidGeometry, height: Float, taper: Float): Path {
    val tip = taper.coerceIn(0f, 1f)
    val h = height.coerceAtLeast(1f)
    val head = g.fingerTangent
    // 刃长 = 光刃配方下的有效跨度（从 DOWN 点到指尖，已经夹进安全区）。
    val tailStart = g.span.start
    val tailLen = (head - tailStart).coerceAtLeast(1f)
    // 刃尖在指尖前方再伸出一小段（拉长 12%），只到安全区为止。
    val tipPoint = (head + tailLen * 0.12f * tip).coerceAtMost(g.span.end)
    // 刃根在指尖稍后方，厚度最大；向两头线性收薄。
    val root = (head - tailLen * 0.18f).coerceAtLeast(tailStart)
    val rootH = h
    val steps = ((tailLen / 4f).toInt()).coerceIn(10, 48)
    return Path().apply {
        // 上刃线：尾（深度 0）→ 刃根（最厚）→ 刃尖（0）
        moveTo(g.frame.point(tailStart, 0f))
        for (index in 1..steps) {
            val fraction = index.toFloat() / steps
            val tangent = tailStart + (root - tailStart) * fraction
            // 尾段：深度按幂函数从 0 长到刃根厚（尾部渐细）
            val depth = rootH * fraction.pow(1f + tip * 1.2f)
            lineTo(g.frame.point(tangent, depth))
        }
        lineTo(g.frame.point(root, rootH))
        for (index in 1..steps) {
            val fraction = index.toFloat() / steps
            val tangent = root + (tipPoint - root) * fraction
            // 刃前段：从刃根厚线性收薄到刃尖 0（锐尖）
            val depth = rootH * (1f - fraction).pow(0.8f + tip * 0.9f)
            lineTo(g.frame.point(tangent, depth))
        }
        // 沿屏幕边折回，闭合成刀形
        lineTo(g.frame.point(tipPoint, 0f))
        lineTo(g.frame.point(tailStart, 0f))
        close()
    }
}

internal fun DrawScope.drawFluid(g: FluidGeometry) {
    when (g.preset.family) {
        IndicatorFamily.Fluid -> drawFluidFamily(g)
        IndicatorFamily.Wave -> drawWaveFamily(g)
        IndicatorFamily.Glow -> drawGlowFamily(g)
        IndicatorFamily.Ripple -> drawRippleFamily(g)
        IndicatorFamily.Comet -> drawCometFamily(g)
    }
}

private fun DrawScope.drawFluidFamily(g: FluidGeometry) {
    val params = g.preset.fluid ?: FluidIndicator()
    val pulse = if (params.pulsePercent <= 0.01f) {
        1f
    } else {
        1f + (sin(g.phase * params.pulseSpeed * TwoPi) * params.pulsePercent).coerceIn(-0.5f, 0.5f)
    }
    val peek = (g.peek * pulse).coerceAtLeast(1f)
    val path = fluidBody(g, peek)
    drawBody(g, path, g.color, g.alpha)
}

private fun DrawScope.drawBody(
    g: FluidGeometry,
    path: Path,
    color: Color,
    alpha: Float,
    stroke: Boolean = true,
) {
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(
                color.copy(alpha = alpha),
                color.copy(alpha = alpha * 0.45f),
            ),
            start = g.frame.point(g.fingerTangent, 0f),
            end = g.frame.point(g.fingerTangent, g.peek),
        ),
    )
    if (stroke && g.strokeWidthPx > 0f) {
        drawPath(
            path = path,
            color = g.strokeColor.copy(alpha = alpha),
            style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 波浪族：Wave 是贴边液面，Aurora 是竖向光帘。
 *
 * 光帘：沿切向按光柱间距分布竖直光柱（噪声调 alpha、相位流动），每根光柱
 * 从边向屏内延伸一段渐隐——纵向亮→暗渐变模拟帘坠。参数映射（不新增字段）：
 * `layers` = 帘层数、`wavelengthPercent` = 光柱间距、`verticalDrift` = 向屏内渗透、
 * `secondaryMix` = 层间混色、`amplitudePercent` = 光柱亮度摆动、`flowSpeed` = 流速。
 */
private fun DrawScope.drawWaveFamily(g: FluidGeometry) {
    val params = g.preset.wave ?: WaveIndicator()
    val layers = params.layers.coerceIn(1, 4)
    val isAurora = params.verticalDrift.coerceIn(0f, 1f) > 0.25f
    if (isAurora) {
        drawAuroraCurtain(g, params, layers)
        return
    }
    for (index in 0 until layers) {
        val amplitude = waveAmplitude(
            radius = g.radius,
            amplitudePercent = params.amplitudePercent,
            peek = g.peek,
            drift = params.verticalDrift,
        ) * (1f - index * 0.12f)
        val wavelength = (g.radius * params.wavelengthPercent.coerceIn(0.5f, 4f)).coerceAtLeast(1f)
        val phase = g.phase * params.flowSpeed.coerceIn(0f, 3f) + index * params.phaseSpread
        val path = waveBody(
            g = g,
            amplitude = amplitude,
            wavelength = wavelength,
            phase = phase,
            drift = params.verticalDrift,
            crest = params.crestPercent,
            slant = params.slantPercent,
        )
        val mix = params.secondaryMix.coerceIn(0f, 1f) * (index + 1) / layers
        val paletteBody = g.paletteColors.getOrNull(index)
        val paletteNext = if (g.paletteColors.size > 1) {
            g.paletteColors[(index + 1) % g.paletteColors.size]
        } else {
            null
        }
        val color = if (paletteBody != null) {
            lerp(paletteBody, paletteNext ?: g.secondary, mix)
        } else {
            lerp(g.color, g.secondary, mix)
        }
        val alpha = g.alpha * (1f - index * params.alphaFalloff.coerceIn(0f, 1f))
            .coerceIn(0.1f, 1f)
        drawPath(path = path, color = color.copy(alpha = alpha))
        if (index == 0 && g.strokeWidthPx > 0f) {
            drawPath(
                path = path,
                color = g.strokeColor.copy(alpha = g.alpha),
                style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** 极光光帘：竖直光柱 + 纵向渐隐，层间错相位流动。 */
private fun DrawScope.drawAuroraCurtain(g: FluidGeometry, params: WaveIndicator, layers: Int) {
    val span = g.span
    if (span.length <= 1f) return
    val spacing = (g.radius * params.wavelengthPercent.coerceIn(0.5f, 4f)).coerceAtLeast(6f)
    val count = (span.length / spacing).toInt().coerceIn(4, 90)
    val penetration = (g.radius * (0.5f + params.verticalDrift.coerceIn(0.25f, 1f))).coerceIn(8f, g.peek * 2.4f + 24f)
    val steps = 12
    for (layer in 0 until layers) {
        val phase = g.phase * params.flowSpeed.coerceIn(0f, 3f) + layer * params.phaseSpread
        val mix = (params.secondaryMix.coerceIn(0f, 1f) * (layer + 1) / layers)
        val paletteBody = g.paletteColors.getOrNull(layer)
        val paletteNext = if (g.paletteColors.size > 1) {
            g.paletteColors[(layer + 1) % g.paletteColors.size]
        } else {
            null
        }
        val color = if (paletteBody != null) {
            lerp(paletteBody, paletteNext ?: g.secondary, mix)
        } else {
            lerp(g.color, g.secondary, mix)
        }
        val alpha = g.alpha * (1f - layer * params.alphaFalloff.coerceIn(0f, 1f) * 0.5f)
            .coerceIn(0.08f, 1f)
        val layerDepth = penetration * (1f - layer * 0.18f)
        for (index in 0 until count) {
            val tangent = span.start + span.length * (index + 0.5f) / count
            // 光柱亮度：噪声 × 手指附近的钟形包络 × 幅度摆动（相位流动）。
            val noise = hashNoise01(index * 7.31f + layer * 37.3f)
            val bell = bell01(tangent, g.fingerTangent, span)
            val sway = 0.55f + 0.45f * sin(tangent / spacing * 1.7f + phase * 2.4f)
            val strength = (noise * 0.65f + 0.35f) * bell * sway *
                params.amplitudePercent.coerceIn(0f, 0.5f).let { 0.7f + it * 1.2f }
            if (strength <= 0.02f) continue
            val columnAlpha = (alpha * strength).coerceIn(0f, 1f)
            // 每根光柱是一条纵向渐隐的细梯形：起点在边，终点向屏内渐到 0。
            val halfWidth = spacing * 0.42f
            val path = Path().apply {
                moveTo(g.frame.point(tangent - halfWidth, 0f))
                lineTo(g.frame.point(tangent + halfWidth, 0f))
                for (step in steps downTo 1) {
                    val fraction = step.toFloat() / steps
                    val depth = layerDepth * fraction
                    val width = halfWidth * (0.35f + 0.65f * fraction)
                    lineTo(g.frame.point(tangent + width, depth))
                }
                for (step in 1..steps) {
                    val fraction = step.toFloat() / steps
                    val depth = layerDepth * fraction
                    val width = halfWidth * (0.35f + 0.65f * fraction)
                    lineTo(g.frame.point(tangent - width, depth))
                }
                close()
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    colors = listOf(
                        color.copy(alpha = columnAlpha),
                        color.copy(alpha = columnAlpha * 0.5f),
                        color.copy(alpha = 0f),
                    ),
                    start = g.frame.point(tangent, 0f),
                    end = g.frame.point(tangent, layerDepth),
                ),
            )
        }
    }
}

/** 手指附近的钟形包络：在 [span] 两端与远处都收敛到 0。 */
private fun bell01(tangent: Float, fingerTangent: Float, span: DragSpan): Float {
    val halfLeft = (fingerTangent - span.start).coerceAtLeast(1f)
    val halfRight = (span.end - fingerTangent).coerceAtLeast(1f)
    val k = if (tangent <= fingerTangent) {
        (tangent - fingerTangent) / halfLeft
    } else {
        (tangent - fingerTangent) / halfRight
    }
    val bell = cos(k * PI.toFloat() / 2f).coerceIn(0f, 1f)
    return bell * bell
}

/**
 * 哈希噪声（本地版）：同一输入恒返回同一 0..1 值，不推进随机状态。
 * 与 ParticleEngine 的 `noise01` 同口径，但这里只需要一维散列。
 */
private fun hashNoise01(x: Float): Float {
    val a = sin(x * 12.9898f) * 43758.5453f
    return a - kotlin.math.floor(a)
}

private fun waveBody(
    g: FluidGeometry,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
    drift: Float,
    crest: Float,
    slant: Float,
): Path {
    val steps = ((g.span.length / 3f).toInt()).coerceIn(16, 120)
    val driftAmount = drift.coerceIn(0f, 1f)
    return Path().apply {
        moveTo(g.frame.point(g.span.start, 0f))
        for (index in 1..steps) {
            val tangent = g.span.start + g.span.length * (index.toFloat() / steps)
            val base = waveDepth(
                tangent = tangent,
                fingerTangent = g.fingerTangent,
                spanStart = g.span.start,
                spanEnd = g.span.end,
                peek = g.peek,
                amplitude = amplitude,
                wavelength = wavelength,
                phase = phase,
                crest = crest,
                slant = slant,
            )
            // 纵向漂移：中段额外凸起，两端仍贴回边，不做整条平移。
            val hump = sin(index.toFloat() / steps * PI.toFloat())
            val depth = (
                base + driftAmount * g.peek * SwipeIndicatorDefaults.WaveDriftHump * hump
                ).coerceAtLeast(0f)
            lineTo(g.frame.point(tangent, depth))
        }
        lineTo(g.frame.point(g.span.end, 0f))
        close()
    }
}

private fun DrawScope.drawGlowFamily(g: FluidGeometry) {
    val params = g.preset.glow ?: GlowIndicator()
    val pulse = if (params.pulsePercent <= 0.01f) {
        1f
    } else {
        1f + sin(g.phase * params.pulseSpeed.coerceIn(0f, 3f) * TwoPi) *
            params.pulsePercent.coerceIn(0f, 0.5f)
    }
    val haloRadius = (g.radius * params.haloRadiusPercent.coerceIn(0.5f, 3f) * pulse)
        .coerceAtLeast(0.5f)
    val glowAlpha = (params.glowAlpha.coerceIn(0f, 1f) * (0.85f + 0.15f * pulse))
        .coerceIn(0f, 1f)
    val center = g.frame.point(g.fingerTangent, -(haloRadius - g.peek))
    val edgePoint = g.frame.point(g.fingerTangent, 0f)
    val soft = params.haloSoftness.coerceIn(0f, 1f)
    val midStop = (0.35f + soft * 0.4f).coerceIn(0.1f, 0.9f)
    val mixColor = lerp(g.color, g.secondary, params.secondaryMix.coerceIn(0f, 1f))
    val beam = params.beamPercent.coerceIn(0f, 1f)
    // 光束：细亮线 + 很小的高光晕，不再走厚带。Laser 用它。
    if (beam > 0.05f) {
        val beamHalo = (haloRadius * 0.5f).coerceAtLeast(0.5f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to g.color.copy(alpha = g.alpha * glowAlpha * 0.5f),
                    1f to g.color.copy(alpha = 0f),
                ),
                center = edgePoint,
                radius = beamHalo,
            ),
            radius = beamHalo,
            center = center,
        )
        val beamHeight = (g.peek * (0.05f + 0.15f * beam)).coerceAtLeast(1f)
        val path = edgeBandPath(g, beamHeight)
        drawPath(path = path, color = mixColor.copy(alpha = g.alpha))
        if (g.strokeWidthPx > 0f) {
            drawPath(
                path = path,
                color = Color.White.copy(alpha = g.alpha * (0.2f + 0.45f * beam)),
                style = Stroke(
                    width = (g.strokeWidthPx * 0.6f).coerceAtLeast(1f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
        return
    }
    // 光刃（taper > 0.05）：光晕收短变淡，让刀形本体当主角。
    val isBlade = params.taperPercent.coerceIn(0f, 1f) > 0.05f
    if (!isBlade) {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to g.color.copy(alpha = g.alpha * glowAlpha),
                    midStop to g.color.copy(alpha = g.alpha * glowAlpha * 0.5f),
                    1f to g.color.copy(alpha = 0f),
                ),
                center = edgePoint,
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = center,
        )
    } else {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to g.color.copy(alpha = g.alpha * glowAlpha * 0.5f),
                    1f to g.color.copy(alpha = 0f),
                ),
                center = edgePoint,
                radius = haloRadius * 0.55f,
            ),
            radius = haloRadius * 0.55f,
            center = center,
        )
    }
    val core = params.coreWidthPercent.coerceIn(0f, 1f)
    if (isBlade) {
        // 光刃本体：真刀形（刃尖 + 渐细刃尾）。
        val blade = bladePath(g, g.peek * (0.55f + core * 0.45f).coerceAtLeast(0.55f), params.taperPercent)
        drawPath(
            path = blade,
            brush = Brush.linearGradient(
                colors = listOf(
                    mixColor.copy(alpha = 0f),
                    mixColor.copy(alpha = g.alpha * (0.8f + params.coreSharpness.coerceIn(0f, 1f) * 0.2f)),
                    mixColor.copy(alpha = g.alpha),
                ),
                start = g.frame.point(g.span.start, 0f),
                end = g.frame.point(g.fingerTangent, g.peek),
            ),
        )
        // 刃口高光：沿刃背上缘的一条细亮线。
        if (g.strokeWidthPx > 0f) {
            drawPath(
                path = blade,
                color = Color.White.copy(alpha = g.alpha * 0.35f * params.coreSharpness.coerceIn(0f, 1f).let { 0.4f + it * 0.6f }),
                style = Stroke(
                    width = g.strokeWidthPx * 0.6f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    } else {
        if (core > 0.01f) {
            val sharpness = params.coreSharpness.coerceIn(0f, 1f)
            val coreHeight = g.peek * (0.15f + core * 0.6f) * (0.6f + sharpness * 0.4f)
            val path = edgeBandPath(g, coreHeight)
            drawPath(
                path = path,
                color = mixColor.copy(alpha = g.alpha * (0.65f + sharpness * 0.35f)),
            )
        }
        val layers = params.strokeLayers.coerceIn(0, 3)
        if (layers > 0) {
            val path = edgeBandPath(g, g.peek * 0.7f)
            for (index in 0 until layers) {
                val alpha = g.alpha * (0.8f - index * 0.22f)
                drawPath(
                    path = path,
                    color = mixColor.copy(alpha = alpha.coerceAtLeast(0.08f)),
                    style = Stroke(
                        width = (g.strokeWidthPx.coerceAtLeast(1f) * (1f + index * 0.8f)),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
        if (g.strokeWidthPx > 0f) {
            val path = edgeBandPath(g, g.peek * 0.7f)
            drawPath(
                path = path,
                color = g.strokeColor.copy(alpha = g.alpha),
                style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun DrawScope.drawRippleFamily(g: FluidGeometry) {
    val params = g.preset.ripple ?: RippleIndicator()
    val body = fluidBody(g)
    if (params.bodyAlpha > 0.01f) {
        drawPath(body, g.color.copy(alpha = g.alpha * params.bodyAlpha.coerceIn(0f, 1f)))
    }
    clipPath(body) {
        val ringCenter = g.frame.point(
            if (params.originAtDown) g.originTangent else g.fingerTangent,
            0f,
        )
        val baseRingWidth = (g.radius * params.ringWidthPercent.coerceIn(0f, 0.3f)).coerceAtLeast(1.5f)
        val count = params.ringCount.coerceIn(1, 5)
        val taper = params.ringTaperPercent.coerceIn(0f, 1f)
        for (index in 0 until count) {
            val local = (
                g.phase * params.ringSpeed.coerceIn(0f, 3f) +
                    index * params.ringSpacing.coerceIn(0.2f, 1f)
                ) % 1f
            val ringAlpha = g.alpha * (1f - local) * params.ringFade.coerceIn(0f, 1f)
            if (ringAlpha <= 0.01f) continue
            val ringColor = g.paletteColors.getOrNull(index) ?: g.color
            val ringWidth = (baseRingWidth * (1f - taper * local * 0.8f)).coerceAtLeast(1f)
            drawCircle(
                color = ringColor.copy(alpha = ringAlpha),
                radius = g.radius * (0.25f + local * 1.05f),
                center = ringCenter,
                style = Stroke(width = ringWidth),
            )
        }
    }
    if (g.strokeWidthPx > 0f) {
        drawPath(
            path = body,
            color = g.strokeColor.copy(alpha = g.alpha),
            style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 彗星族：头在指尖，尾巴拖在头的运动反方向——尾巴跟随手指沿边的运动方向
 * （带迟滞），向左滑尾在右，向右滑尾在左；静止时保持上次方向。
 */
private fun DrawScope.drawCometFamily(g: FluidGeometry) {
    val params = g.preset.comet ?: CometIndicator()
    val head = g.fingerTangent
    val direction = g.cometDirection.coerceIn(-1f, 1f)
    val tailLength = (g.radius * params.tailPercent.coerceIn(0.5f, 4f)).coerceAtLeast(1f)
    val tailHeight = (g.peek * params.tailHeightPercent.coerceIn(0.2f, 1.2f)).coerceAtLeast(1f)
    // 尾根在头的运动反方向上；两个方向都要夹进跨度安全区。
    val tailStart = when (direction) {
        -1f -> (head + tailLength).coerceAtMost(g.span.end)
        else -> (head - tailLength).coerceAtLeast(g.span.start)
    }
    val tailSteps = ((tailLength / 4f).toInt()).coerceIn(8, 60)
    val path = Path().apply {
        moveTo(g.frame.point(tailStart, 0f))
        for (index in 0..tailSteps) {
            val fraction = index.toFloat() / tailSteps
            val tangent = tailStart + (head - tailStart) * fraction
            val depth = tailHeight * (1f - fraction).pow(1f + params.tailFade.coerceIn(0f, 1f))
            lineTo(g.frame.point(tangent, depth))
        }
        lineTo(g.frame.point(head, 0f))
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(
                g.color.copy(alpha = 0f),
                g.color.copy(alpha = g.alpha * 0.75f),
            ),
            start = g.frame.point(tailStart, tailHeight * 0.5f),
            end = g.frame.point(head, tailHeight * 0.5f),
        ),
    )
    val headPulse = if (params.headPulsePercent <= 0.01f) {
        1f
    } else {
        1f + sin(g.phase * params.flowSpeed.coerceIn(0f, 3f) * TwoPi) *
            params.headPulsePercent.coerceIn(0f, 0.5f)
    }
    val headRadius = (g.radius * params.headSizePercent.coerceIn(0.2f, 2f) * headPulse)
        .coerceAtLeast(2f)
    val headCenter = g.frame.point(head, g.peek * 0.45f)
    val soft = params.headSoftness.coerceIn(0f, 1f)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to g.color.copy(alpha = g.alpha),
                (0.35f + soft * 0.35f) to g.color.copy(alpha = g.alpha * 0.65f),
                1f to g.color.copy(alpha = 0f),
            ),
            center = headCenter,
            radius = headRadius,
        ),
        radius = headRadius,
        center = headCenter,
    )
    if (g.strokeWidthPx > 0f) {
        drawPath(
            path = path,
            color = g.strokeColor.copy(alpha = g.alpha * 0.8f),
            style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    val sparkles = params.sparkleCount.coerceIn(0, 30)
    if (sparkles > 0) {
        val life = params.sparkleLife.coerceIn(0f, 1f)
        val sparkleSize = (g.radius * params.sparkleSizePercent.coerceIn(0f, 1f)).coerceAtLeast(1f)
        for (index in 0 until sparkles) {
            val local = (g.phase * params.flowSpeed.coerceIn(0f, 3f) + index.toFloat() / sparkles) % 1f
            // 火花从头向尾根方向飞散（local 越大离头越远）。
            val tangent = head + (tailStart - head) * local
            val depth = tailHeight * (1f - local) * 0.8f
            val alpha = g.alpha * (1f - local).coerceIn(0f, 1f) * (1f - life * 0.5f)
            val sparkleColor = g.paletteColors.getOrNull(index) ?: g.secondary
            drawCircle(
                color = sparkleColor.copy(alpha = alpha),
                radius = sparkleSize * (0.5f + (1f - local) * 0.5f),
                center = g.frame.point(tangent, depth),
            )
        }
    }
}
