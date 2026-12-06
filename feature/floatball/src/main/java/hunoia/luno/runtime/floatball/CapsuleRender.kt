package hunoia.luno.runtime.floatball

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import hunoia.luno.floatball.R
import hunoia.luno.runtime.floatball.alert.AlertPaletteColors
import hunoia.luno.runtime.floatball.inbox.NotificationItem
import hunoia.luno.runtime.floatball.inbox.ResultItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 胶囊行的**纯参数驱动**渲染部件：只依赖入参 / 资源，不读 `BallCapsuleWindow` 的任何状态，
 * 因此可从窗口整体拆出、独立复用与阅读。
 *
 * 深度耦合形变几何 / 手势 / 动画状态的主体（`CapsuleMorph` / `CapsuleStack` /
 * `CapsuleArrivalOverlay`）仍在窗口内，随状态持有者重构另行迁出。
 */

/** 正文 marquee 滚动速度（px/s）。 */
private const val MarqueePxPerSec = 40f

/** 正文 marquee 滚动速度换算成 px/ms（时长表达式里不出现单位换算字面量）。 */
internal const val MarqueePxPerMs = MarqueePxPerSec / 1000f

/** 跑马灯单圈最短时长（ms）。 */
internal const val MarqueeMinDurationMs = 600

/** 通知行的图标 + 标题 + 正文（正文超宽自动 marquee）。 */
@Composable
internal fun androidx.compose.foundation.layout.RowScope.NotificationContent(
    item: NotificationItem,
    contentColor: Color,
    iconSize: Dp,
    contentWidthDp: Dp,
) {
    val context = LocalContext.current
    AppIcon(context = context, packageName = item.packageName, tint = contentColor, size = iconSize)
    Column(
        // 文本列宽固定 = 内容自然宽×1/2（父级按内容算出）；正文超宽时自动滚动（marquee）。
        modifier = Modifier.width(contentWidthDp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = item.title.ifBlank { stringResource(R.string.smart_ball_notification) },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = contentColor.copy(alpha = 0.98f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.text.isNotBlank()) {
            MarqueeText(
                text = item.text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.86f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 自动横向滚动文本：正文完整宽 > 视口宽时单向滚动，尾部贴左缘后直接跳回开头（marquee），
 * 与手势无关；视口内能放下就不滚（短内容全显，不裁）。
 */
@Composable
internal fun MarqueeText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val layout = remember(text, style) { textMeasurer.measure(text, style, constraints = Constraints()) }
    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val viewport = constraints.maxWidth
        val textWidth = layout.size.width
        if (textWidth > viewport) {
            // 单副本：正文完整宽 > 视口时单向滚动，尾部贴左缘后直接跳回开头（不续接、
            // 无尾部提前出现）。单 Text 渲染宽 == 测量宽，无布局歧义。
            val distance = (textWidth - viewport).coerceAtLeast(1)
            val transition = rememberInfiniteTransition()
            val dx by transition.animateFloat(
                initialValue = 0f,
                targetValue = -distance.toFloat(),
                animationSpec = infiniteRepeatable(
                    tween(
                        durationMillis = (distance / MarqueePxPerMs)
                            .roundToInt().coerceAtLeast(MarqueeMinDurationMs),
                        easing = LinearEasing,
                    ),
                    // 单副本：滚到文本尾部贴左缘后直接跳回开头（不续接、无尾部提前出现）。
                    repeatMode = RepeatMode.Restart,
                ),
            )
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .requiredWidth(with(LocalDensity.current) { textWidth.toDp() })
                    .offset { IntOffset(dx.roundToInt(), 0) },
            )
        } else {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 结果行：图标 + 标题 + 正文，右侧贴一个动作胶囊（复制成功后换成对勾）。 */
@Composable
internal fun androidx.compose.foundation.layout.RowScope.ResultContent(
    item: ResultItem,
    contentColor: Color,
    iconSize: Dp,
    copied: Boolean,
) {
    val context = LocalContext.current
    ResultIcon(context = context, item = item, contentColor = contentColor, size = iconSize)
    Column(
        // fill=false：文字短时行贴内容收缩，文字长时吃满剩余空间并省略。
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = resultTitle(item),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = contentColor.copy(alpha = 0.98f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (copied) {
                stringResource(R.string.result_copied)
            } else {
                resultBody(item)
            },
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = if (copied) 1f else 0.86f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (copied) {
        Icon(
            imageVector = LunoIcons.Check.vector,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
    } else {
        Text(
            text = resultActionLabel(item),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.98f),
            maxLines = 1,
            modifier = Modifier
                .clip(CapsuleShape)
                .background(contentColor.copy(alpha = 0.18f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** 应用分组行：应用图标 + 「N 条」计数。 */
@Composable
internal fun androidx.compose.foundation.layout.RowScope.GroupContent(
    group: hunoia.luno.runtime.floatball.inbox.CapsuleRow.Group,
    contentColor: Color,
    iconSize: Dp,
) {
    val context = LocalContext.current
    AppIcon(context = context, packageName = group.packageName, tint = contentColor, size = iconSize)
    Text(
        text = pluralStringResource(R.plurals.notification_group_count, group.count, group.count),
        color = contentColor,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
        maxLines = 1,
    )
}

/**
 * 收起球「气泡堆叠」peek 层数：0 = 不画。
 *
 * 按**条目数**而非投影行数计：分组把同应用多条折叠成一行组头时，收起球仍要提示
 * 「队列里还有更多条目」。[itemCount] 是队列条目总数，[enabled] 是 bubblePile 开关。
 */
internal fun pilePeekLayerCount(itemCount: Int, enabled: Boolean): Int = when {
    !enabled -> 0
    itemCount <= 1 -> 0
    itemCount == 2 -> 1
    else -> PilePeekMaxLayers
}

/** peek 底片最多画几层（再多也只是同一张「堆」的暗示）。 */
internal const val PilePeekMaxLayers = 2

/**
 * 沿路径绘制一段「带峰值」的扫光：按 [slices] 取子路径，颜色按中点周长位置采样，
 * alpha 用三角包络（中心最亮、两端为 0）。
 *
 * 用 PathMeasure 子段而不是整行水平渐变：胶囊左右圆弧也吃光，与「边框流光」文案一致；
 * 多色调色板沿轮廓变化，而不是整行一个颜色。
 */
internal fun DrawScope.drawPerimeterBand(
    measure: PathMeasure,
    length: Float,
    centerDistance: Float,
    halfSpan: Float,
    palette: AlertPaletteColors,
    peakAlpha: Float,
    stroke: Stroke,
    scratch: Path,
    slices: Int,
) {
    if (halfSpan <= 0f || peakAlpha <= 0f || slices <= 0) return
    val start = (centerDistance - halfSpan).coerceAtLeast(0f)
    val end = (centerDistance + halfSpan).coerceAtMost(length)
    if (end - start < 1f) return
    val step = (end - start) / slices
    for (i in 0 until slices) {
        val a = start + step * i
        val b = (a + step).coerceAtMost(end)
        if (b - a < 0.5f) continue
        val mid = (a + b) / 2f
        val weight = 1f - (abs(mid - centerDistance) / halfSpan).coerceIn(0f, 1f)
        if (weight <= 0.05f) continue
        scratch.rewind()
        if (!measure.getSegment(a, b, scratch, true)) continue
        drawPath(
            path = scratch,
            color = palette.sample(mid / length).copy(alpha = peakAlpha * weight),
            style = stroke,
        )
    }
}

/**
 * 收起圆的堆叠底片：1–2 道沿屏心方向内移的圆描边，暗示「后面还压着几张」。
 *
 * 窗口就是圆本身，底片不越出圆缘——画成**圆内**的偏移同心描边（越靠屏心越淡）。
 * [layers] 由 [pilePeekLayerCount] 按队列条目数给出，[sideRight] 决定内移方向。
 */
@Composable
internal fun PilePeek(layers: Int, sideRight: Boolean, modifier: Modifier = Modifier) {
    if (layers <= 0) return
    val lineColor = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier.fillMaxSize().clip(CircleShape)) {
        val r = size.minDimension / 2f
        val dir = if (sideRight) -1f else 1f
        val stroke = PilePeekStrokeWidth.toPx()
        for (k in 1..layers) {
            val shift = dir * k * PilePeekLayerShift.toPx()
            drawCircle(
                color = lineColor.copy(alpha = PilePeekBaseAlpha - (k - 1) * PilePeekAlphaStep),
                radius = r - k * PilePeekLayerShift.toPx() - stroke,
                center = Offset(size.width / 2f + shift, size.height / 2f),
                style = Stroke(stroke),
            )
        }
    }
}

/** 收起球堆叠 peek：每层内移 / 描边宽、首层透明度与逐层衰减。 */
private val PilePeekLayerShift = 2.5.dp
private val PilePeekStrokeWidth = 1.dp
private const val PilePeekBaseAlpha = 0.26f
private const val PilePeekAlphaStep = 0.09f
