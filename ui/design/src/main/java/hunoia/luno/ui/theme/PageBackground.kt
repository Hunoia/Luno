package hunoia.luno.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.materialkolor.hct.Hct
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.GradientEasing
import hunoia.luno.config.model.alert.GradientGrainContrastDefault
import hunoia.luno.config.model.alert.GradientGrainSizeDefault
import hunoia.luno.config.model.alert.GradientMode
import hunoia.luno.config.model.alert.GradientShape
import hunoia.luno.config.model.alert.gradientStops
import hunoia.luno.config.model.appearance.PageBackgroundDefaultGradientAngle
import hunoia.luno.config.model.appearance.PageBackgroundMaxBlurDp
import hunoia.luno.config.model.appearance.PageBackgroundMaxStrength
import hunoia.luno.config.model.appearance.PageBackgroundMaxThemeAdapt
import hunoia.luno.config.model.appearance.PageBackgroundMinBlurDp
import hunoia.luno.config.model.appearance.PageBackgroundMinStrength
import hunoia.luno.config.model.appearance.PageBackgroundMinThemeAdapt
import hunoia.luno.config.model.appearance.PageBackgroundMode
import hunoia.luno.config.model.appearance.normalizeGradientAngle
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 全站页面背景（ui-guidelines §2.5「页面背景」）。
 *
 * 只换页面底：卡片 / 顶栏 / 底栏 / sheet / dialog 仍走各自的容器色，不跟着换。
 *
 * 所有模式共用一条管线：内容（纯色 / 渐变 / 图片）→ 主题适配 → 强度混合 → 模糊（仅图片）。
 * - 主题适配：纯色 / 渐变把明暗拉向页面 tone；图片叠一层页面色 tint（浅色提亮、深色压暗）。
 * - 强度：背景与页面底色按比例混合，0 = 页面底色、100 = 背景原样，文字对比度由页面色兜底。
 * 文件失效时回退页面纯色，不崩。
 */
@Composable
fun PageBackground(modifier: Modifier = Modifier) {
    val settings = UiAppearance.settings.background
    val page = pageSurfaceColor()
    val scheme = MaterialTheme.colorScheme
    // 明暗按实际页面底色判定，而非系统开关：用户可选自定义色板，主题明暗未必与系统一致。
    val dark = scheme.surface.luminance() < 0.5f
    val customPalettes = UiAppearance.customPalettes
    val palette = remember(settings.paletteId, customPalettes) {
        LunoPaletteScheme.paletteById(settings.paletteId, customPalettes)
    }
    val sourceColors = remember(palette, scheme) {
        if (palette != null) {
            palette.displayColors()
        } else {
            listOf(scheme.primary, scheme.tertiary, scheme.secondary).map { it.toArgb() }
        }
    }
    val themeAdapt = settings.themeAdapt.coerceIn(
        PageBackgroundMinThemeAdapt,
        PageBackgroundMaxThemeAdapt,
    )
    val adapted = remember(sourceColors, page, dark, themeAdapt) {
        adaptedPageBackgroundColors(sourceColors, page.toArgb(), dark, themeAdapt)
    }
    val angle = remember(settings.paletteId, UiAppearance.paletteGradientAngles) {
        settings.paletteId?.let { UiAppearance.paletteGradientAngles[it] }
            ?.let(::normalizeGradientAngle)
            ?: PageBackgroundDefaultGradientAngle
    }
    val shape = remember(settings.paletteId, UiAppearance.paletteGradientShapes) {
        settings.paletteId?.let { UiAppearance.paletteGradientShapes[it] }
            ?: GradientShape.Linear
    }
    val easing = remember(settings.paletteId, UiAppearance.paletteGradientEasings) {
        settings.paletteId?.let { UiAppearance.paletteGradientEasings[it] }
            ?: GradientEasing.Linear
    }
    val dither = remember(settings.paletteId, UiAppearance.paletteGradientDither) {
        settings.paletteId?.let { UiAppearance.paletteGradientDither[it] } ?: false
    }
    val grain = remember(settings.paletteId, UiAppearance.paletteGradientGrains) {
        settings.paletteId?.let { UiAppearance.paletteGradientGrains[it] } ?: 0
    }
    val grainSize = remember(settings.paletteId, UiAppearance.paletteGradientGrainSizes) {
        settings.paletteId?.let { UiAppearance.paletteGradientGrainSizes[it] } ?: GradientGrainSizeDefault
    }
    val grainContrast = remember(settings.paletteId, UiAppearance.paletteGradientGrainContrasts) {
        settings.paletteId?.let { UiAppearance.paletteGradientGrainContrasts[it] } ?: GradientGrainContrastDefault
    }
    val mode = palette?.gradientMode ?: GradientMode.Srgb

    val strength = settings.strength.coerceIn(PageBackgroundMinStrength, PageBackgroundMaxStrength)
    val scrimAlpha = backgroundScrimAlpha(strength)
    val tintAlpha = imageTintAlpha(themeAdapt)
    val blur = settings.blurDp.coerceIn(PageBackgroundMinBlurDp, PageBackgroundMaxBlurDp)
    val scrim: @Composable (Modifier) -> Modifier = { m ->
        m.background(page.copy(alpha = scrimAlpha))
    }

    when (settings.mode) {
        PageBackgroundMode.Solid -> {
            val color = if (palette == null) {
                page
            } else {
                adapted.getOrElse(settings.colorIndex.coerceIn(0, adapted.lastIndex)) { page }
            }
            Box(modifier = modifier.background(color).grainOverlay(grain, grainSize = grainSize, grainContrast = grainContrast).then(scrim(Modifier)))
        }

        PageBackgroundMode.Gradient -> {
            Box(
                modifier = modifier
                    .gradientBackground(adapted, angle, shape, mode, easing)
                    .grainOverlay(grain, dither, grainSize, grainContrast)
                    .then(scrim(Modifier)),
            )
        }

        PageBackgroundMode.Image -> {
            val image = remember(settings.imagePath) {
                settings.imagePath?.let { File(it) }?.takeIf { it.isFile }
            }
            if (image == null) {
                // 文件失效（清理数据 / 跨设备恢复）时回退页面纯色，设置仍保留，重新选图即可。
                Box(modifier = modifier.background(page).then(scrim(Modifier)))
            } else {
                Box(modifier = modifier.clipToBounds()) {
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(blur.dp),
                    )
                    // 主题适配：页面色 tint，把图片明暗拉向当前页面；浅色页提亮、深色页压暗。
                    if (tintAlpha > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(page.copy(alpha = tintAlpha)),
                        )
                    }
                    // 强度：与页面底色混合，决定背景最终露出多少。
                    Box(modifier = Modifier.fillMaxSize().then(scrim(Modifier)))
                }
            }
        }
    }
}

/** 调色板用于渲染的颜色表：按存色顺序。 */
internal fun AlertPalette.displayColors(): List<Int> = colors

/**
 * 把调色板颜色按 [themeAdapt] 拉向当前页面亮度：保留色相，色度封顶（固定可读性规则），
 * 多色时在页面 tone 上下做小幅分布给渐变一点层次。纯函数，供单测。
 *
 * - [themeAdapt] = 100：tone 完全落在页面 tone 附近（浅色向下、深色向上），文字对比度由页面色保证；
 * - [themeAdapt] = 0：保留来源色原来的明暗，不做干预。
 */
fun adaptedPageBackgroundColors(
    sourceArgb: List<Int>,
    pageArgb: Int,
    dark: Boolean,
    themeAdapt: Int,
): List<Color> {
    if (sourceArgb.isEmpty()) return listOf(Color(pageArgb))
    val page = Hct.fromInt(pageArgb)
    val adapt = themeAdapt.coerceIn(PageBackgroundMinThemeAdapt, PageBackgroundMaxThemeAdapt) / 100f
    // 浅色页面向下压（背景比页面略深），深色页面向上提（背景比页面略亮）；两端各留 3 tone。
    val spread = if (dark) 6.0 else -6.0
    return sourceArgb.mapIndexed { index, argb ->
        val src = Hct.fromInt(argb)
        val t = if (sourceArgb.size == 1) 0.5 else index.toDouble() / (sourceArgb.lastIndex)
        val target = (page.tone + (t - 0.5) * spread).coerceIn(0.0, 100.0)
        val tone = (src.tone + (target - src.tone) * adapt).coerceIn(0.0, 100.0)
        val chroma = minOf(src.chroma, MaxBackgroundChroma)
        Color(Hct.from(src.hue, chroma, tone).toInt())
    }
}

/**
 * 背景强度 → 页面色遮罩 alpha（0..1）。强度 0 = 完全页面底色，100 = 背景原样。
 * 纯色 / 渐变 / 图片共用同一条混合规则。纯函数，供单测。
 */
fun backgroundScrimAlpha(strength: Int): Float = 1f - strength.coerceIn(PageBackgroundMinStrength, PageBackgroundMaxStrength) / 100f

/**
 * 主题适配 → 图片 tint alpha（0..1）。图片没有可插值的 tone，改用页面色 tint 拉明暗；
 * 100 时封顶 [MaxImageTintAlpha]，避免适配把图片整张洗成页面色。纯函数，供单测。
 */
fun imageTintAlpha(themeAdapt: Int): Float = themeAdapt.coerceIn(PageBackgroundMinThemeAdapt, PageBackgroundMaxThemeAdapt) / 100f *
    MaxImageTintAlpha

/** 图片主题适配的 tint 上限：再高就等于把图片抹掉，而不是调明暗。 */
internal const val MaxImageTintAlpha = 0.30f

/** 页面背景饱和度上限：超过这个值即使是浅色底也会压住正文。 */
private const val MaxBackgroundChroma = 40.0

/**
 * 通用渐变底：按形状铺满整个矩形。
 * - [GradientShape.Linear]：0° = 左→右，90° = 上→下；调色板查看页与页面背景共用端点计算。
 * - [GradientShape.Mirror]：沿角度半跨度平铺并在两端镜像，形成对称渐变。
 * - [GradientShape.Radial]：从中心向外。
 * - [GradientShape.Sweep]：绕中心一圈（无视角度）。
 */
fun Modifier.gradientBackground(
    colors: List<Color>,
    angleDeg: Int,
    shape: GradientShape = GradientShape.Linear,
    mode: GradientMode = GradientMode.Srgb,
    easing: GradientEasing = GradientEasing.Linear,
): Modifier = drawWithCache {
    if (colors.isEmpty()) return@drawWithCache onDrawBehind { }
    if (colors.size == 1) {
        val only = colors.first()
        return@drawWithCache onDrawBehind { drawRect(only) }
    }
    // 64 次采样只在尺寸 / 参数变化时重算；滚动、动画重绘不重复做纯 CPU 的色标生成。
    val stops = gradientStops(
        colors = colors.map { it.toArgb() },
        mode = mode,
        easing = easing,
        samples = 64,
        ring = shape == GradientShape.Sweep,
    ).map { Color(it) }
    val center = Offset(size.width / 2f, size.height / 2f)
    val brush = when (shape) {
        GradientShape.Linear -> {
            val (start, end) = gradientEndpoints(angleDeg, size.width, size.height)
            Brush.linearGradient(colors = stops, start = start, end = end)
        }

        GradientShape.Mirror -> {
            val (start, end) = gradientEndpoints(angleDeg, size.width, size.height)
            // 半跨度 + Mirror 平铺：颜色在一张图内来回反射，形成对称渐变。
            val s = Offset(center.x + (start.x - center.x) * 0.5f, center.y + (start.y - center.y) * 0.5f)
            val e = Offset(center.x + (end.x - center.x) * 0.5f, center.y + (end.y - center.y) * 0.5f)
            Brush.linearGradient(colors = stops, start = s, end = e, tileMode = TileMode.Mirror)
        }

        GradientShape.Radial -> {
            Brush.radialGradient(
                colors = stops,
                center = center,
                radius = hypot(size.width / 2f, size.height / 2f),
            )
        }

        GradientShape.Sweep -> Brush.sweepGradient(colors = stops, center = center)
    }
    onDrawBehind { drawRect(brush) }
}

/** 渐变端点：沿角度方向覆盖整个矩形（投影半径 = 宽高在方向上的半投影和）。 */
fun gradientEndpoints(
    angleDeg: Int,
    width: Float,
    height: Float,
): Pair<Offset, Offset> {
    val radians = Math.toRadians(normalizeGradientAngle(angleDeg).toDouble())
    val dx = cos(radians).toFloat()
    val dy = sin(radians).toFloat()
    val cx = width / 2f
    val cy = height / 2f
    val radius = abs(dx) * width / 2f + abs(dy) * height / 2f
    return Offset(cx - dx * radius, cy - dy * radius) to Offset(cx + dx * radius, cy + dy * radius)
}
