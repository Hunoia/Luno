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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.materialkolor.hct.Hct
import hunoia.luno.config.model.AlertPalette
import hunoia.luno.config.model.PageBackgroundDefaultGradientAngle
import hunoia.luno.config.model.PageBackgroundMaxBlurDp
import hunoia.luno.config.model.PageBackgroundMaxMaskPercent
import hunoia.luno.config.model.PageBackgroundMaxStrength
import hunoia.luno.config.model.PageBackgroundMinBlurDp
import hunoia.luno.config.model.PageBackgroundMinMaskPercent
import hunoia.luno.config.model.PageBackgroundMinStrength
import hunoia.luno.config.model.PageBackgroundMode
import hunoia.luno.config.model.normalizeGradientAngle
import hunoia.luno.config.model.rainbowRing
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 全站页面背景（ui-guidelines §2.5「页面背景」）。
 *
 * 只换页面底：卡片 / 顶栏 / 底栏 / sheet / dialog 仍走各自的容器色，不跟着换。
 * 纯色与渐变会把来源色压到当前页面亮度附近（保证 onSurface 文字可读），强度只缩放饱和度；
 * 背景用可调遮罩（所有模式）+ 模糊（仅图片可见）兜底可读性。文件失效时回退页面纯色，不崩。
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
    val strength = settings.strength.coerceIn(PageBackgroundMinStrength, PageBackgroundMaxStrength)
    val adapted = remember(sourceColors, page, dark, strength) {
        adaptedPageBackgroundColors(sourceColors, page.toArgb(), dark, strength)
    }
    val angle = remember(settings.paletteId, UiAppearance.paletteGradientAngles) {
        settings.paletteId?.let { UiAppearance.paletteGradientAngles[it] }
            ?.let(::normalizeGradientAngle)
            ?: PageBackgroundDefaultGradientAngle
    }

    val mask = settings.maskPercent.coerceIn(PageBackgroundMinMaskPercent, PageBackgroundMaxMaskPercent) / 100f
    val blur = settings.blurDp.coerceIn(PageBackgroundMinBlurDp, PageBackgroundMaxBlurDp)
    val scrim: @Composable (Modifier) -> Modifier = { m ->
        m.background(page.copy(alpha = mask))
    }

    when (settings.mode) {
        PageBackgroundMode.Solid -> {
            val color = if (palette == null) {
                page
            } else {
                adapted.getOrElse(settings.colorIndex.coerceIn(0, adapted.lastIndex)) { page }
            }
            Box(modifier = modifier.background(color).then(scrim(Modifier)))
        }

        PageBackgroundMode.Gradient -> {
            Box(modifier = modifier.gradientBackground(adapted, angle).then(scrim(Modifier)))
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(page.copy(alpha = mask)),
                    )
                }
            }
        }
    }
}

/** 调色板用于渲染的颜色表：彩虹取色相环，普通色板按存色顺序。 */
internal fun AlertPalette.displayColors(): List<Int> = if (rainbow) rainbowRing() else colors

/**
 * 把调色板颜色压到当前页面亮度附近：保留色相，色度按 [strength] 缩放并封顶，
 * 多色时在页面 tone 上下做小幅分布给渐变一点层次。纯函数，供单测。
 *
 * 结果 tone 始终落在页面 tone 附近（浅色向下、深色向上），文字对比度由页面色保证。
 */
fun adaptedPageBackgroundColors(
    sourceArgb: List<Int>,
    pageArgb: Int,
    dark: Boolean,
    strength: Int,
): List<Color> {
    if (sourceArgb.isEmpty()) return listOf(Color(pageArgb))
    val page = Hct.fromInt(pageArgb)
    val scale = strength.coerceIn(PageBackgroundMinStrength, PageBackgroundMaxStrength) / 100f
    // 浅色页面向下压（背景比页面略深），深色页面向上提（背景比页面略亮）；两端各留 3 tone。
    val spread = if (dark) 6.0 else -6.0
    return sourceArgb.mapIndexed { index, argb ->
        val src = Hct.fromInt(argb)
        val t = if (sourceArgb.size == 1) 0.5 else index.toDouble() / (sourceArgb.lastIndex)
        val tone = (page.tone + (t - 0.5) * spread).coerceIn(0.0, 100.0)
        val chroma = minOf(src.chroma, MaxBackgroundChroma) * scale
        Color(Hct.from(src.hue, chroma, tone).toInt())
    }
}

/** 页面背景饱和度上限：超过这个值即使是浅色底也会压住正文。 */
private const val MaxBackgroundChroma = 40.0

/**
 * 通用渐变底：按角度从一边铺到另一边。0° = 左→右，90° = 上→下。
 * 调色板查看页与页面背景共用同一套端点计算，预览与真实背景不会因角度定义分叉。
 */
fun Modifier.gradientBackground(
    colors: List<Color>,
    angleDeg: Int,
): Modifier = drawBehind {
    if (colors.isEmpty()) return@drawBehind
    if (colors.size == 1) {
        drawRect(colors.first())
        return@drawBehind
    }
    val angle = normalizeGradientAngle(angleDeg)
    val (start, end) = gradientEndpoints(angle, size.width, size.height)
    drawRect(Brush.linearGradient(colors = colors, start = start, end = end))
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
