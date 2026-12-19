@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package hunoia.luno.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MotionFamily
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.floatingSpec
import hunoia.luno.ui.theme.tween

/**
 * 状态卡用的 M3 Expressive 形态预设。
 *
 * 形状库类型（`RoundedPolygon` / `Morph`）只在本文件出现，页面 / feature 只传语义预设，
 * 不接触形状对象（ui-guidelines §2.1.4）。三种预设都是**凸的圆角多边形**，只用于**方形
 * 状态徽章**（近方形不拉伸）；卡片本体仍是 squircle，不用这些形状。
 */
enum class ExpressiveShapePreset {
    /** 运行正常：最圆润的一档。 */
    Calm,

    /** 需要处理：中档扇贝。 */
    Attention,

    /** 暂不可用：边数最少、最「硬」的一档。 */
    Critical,
}

private fun polygonOf(preset: ExpressiveShapePreset): RoundedPolygon = when (preset) {
    ExpressiveShapePreset.Calm -> MaterialShapes.Cookie12Sided
    ExpressiveShapePreset.Attention -> MaterialShapes.Cookie9Sided
    ExpressiveShapePreset.Critical -> MaterialShapes.Cookie6Sided
}

/**
 * 按 [preset] 返回一个会**在预设切换时 morph** 的形状。
 *
 * 只做状态切换的一次性 morph，不做常驻循环变形：整卡面积大，常驻 morph 会逐帧重建
 * Path 裁切层，违背 §2.1.4 的性能约束。时长走 [MotionFamily.FloatingMorph] 家族档位。
 */
@Composable
fun rememberStatusMorphShape(preset: ExpressiveShapePreset): Shape {
    val spec = floatingSpec(MotionFamily.FloatingMorph)
    val target = polygonOf(preset)
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(preset) {
        val next = polygonOf(preset)
        if (next !== to) {
            from = to
            to = next
            progress.snapTo(0f)
            progress.animateTo(1f, spec.tween<Float>())
        }
    }

    val morph = remember(from, to) { Morph(from, to) }
    return remember(morph, progress.value) { MorphPolygonShape(morph, progress.value) }
}

/**
 * 状态卡外壳：M3 Expressive 变体形状 + 卡片基色 + 状态色描边 + 整卡可点（按压回弹、无 ripple）。
 *
 * 仅供状态类卡片复用（运行状态 / 权限状态）；内容与文字由调用方提供。整卡命中（`onClick`
 * 非空）时给按压回弹、无 ripple 的整卡点击语义；也可以不传 `onClick`，由内容自己划分命中区
 * （如运行状态卡：徽标=总闸开关、卡体=主行动）。长按可给次级入口（如「查看详情」）。
 */
@Composable
fun ExpressiveStatusCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    contentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    val clickable =
        if (onClick != null) {
            Modifier.pressCombinedClickable(
                onClickLabel = onClickLabel,
                role = androidx.compose.ui.semantics.Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
        } else {
            Modifier
        }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickable)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
        shape = LargeShape,
        color = cardSurfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        content = content,
    )
}

/**
 * 方形状态徽章：M3 Expressive 多变形状只落在近方形徽章上（不拉伸整卡），状态色只在这里。
 *
 * 形状按 [preset] 在切换时 morph 一次；[accent] 作淡底与图标色。
 */
@Composable
fun ExpressiveStatusBadge(
    preset: ExpressiveShapePreset,
    accent: Color,
    icon: LunoIcon,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val shape = rememberStatusMorphShape(preset)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(accent.copy(alpha = 0.16f), shape),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/**
 * 用 `Morph.asCubics` 把一条 morph 曲线铺满目标矩形（非等比，宽卡才会铺满宽度）。
 *
 * `Morph` 只构造一次（`remember(from, to)`），这里只按 [progress] 取当前 cubics；重绘发生在
 * 状态切换的那 180ms 内，之后形状静止。
 */
private class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val rect = Rect(0f, 0f, size.width, size.height)
        if (size.width <= 0f || size.height <= 0f) return Outline.Rectangle(rect)

        val cubics = morph.asCubics(progress.coerceIn(0f, 1f))
        if (cubics.isEmpty()) return Outline.Rectangle(rect)

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        cubics.forEach { c ->
            listOf(
                c.anchor0X to c.anchor0Y,
                c.control0X to c.control0Y,
                c.control1X to c.control1Y,
                c.anchor1X to c.anchor1Y,
            ).forEach { (x, y) ->
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        val width = (maxX - minX).takeIf { it > 1e-4f } ?: 1f
        val height = (maxY - minY).takeIf { it > 1e-4f } ?: 1f
        val scaleX = size.width / width
        val scaleY = size.height / height
        fun x(value: Float): Float = (value - minX) * scaleX
        fun y(value: Float): Float = (value - minY) * scaleY

        val path = Path()
        cubics.forEachIndexed { index, c ->
            if (index == 0) path.moveTo(x(c.anchor0X), y(c.anchor0Y))
            path.cubicTo(
                x(c.control0X),
                y(c.control0Y),
                x(c.control1X),
                y(c.control1Y),
                x(c.anchor1X),
                y(c.anchor1Y),
            )
        }
        path.close()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean = other is MorphPolygonShape && other.morph === morph && other.progress == progress

    override fun hashCode(): Int = 31 * System.identityHashCode(morph) + progress.hashCode()
}
