package hunoia.luno.gridpanel.internal

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import hunoia.luno.bridge.system.AppIcons
import hunoia.luno.ui.icon.rememberAppDrawable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * 耗电部件用的小图表原语。
 *
 * 全部是自绘基础布局（`Box` + 比例宽度），不引第三方图表库：
 *  - [PowerComponentChart]：整机组件横向条（屏幕 / CPU / 音频 …）。
 *  - [PowerSplitBar]：前台 / 前台服务 / 后台 / 缓存四段堆叠条。
 *  - [PowerRowBar]：列表行内的一条占比细条（应用排行就是它，不另起一张重复图）。
 *
 * 曲线本身复用趋势部件的 `TrendMiniChart`，这里不重复实现折线。
 */

/** 组件条形图的一行。 */
internal data class PowerComponentBar(
    val label: String,
    /** 0..1，相对最大项（让短条也看得见）。 */
    val fraction: Float,
    val valueText: String,
    val color: Color,
)

/** 整机组件横向条形图。 */
@Composable
internal fun PowerComponentChart(
    rows: List<PowerComponentBar>,
    onCard: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.label,
                    modifier = Modifier.width(58.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(onCard.copy(alpha = 0.10f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(row.fraction.coerceIn(0f, 1f))
                            .background(row.color),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = row.valueText,
                    modifier = Modifier.width(58.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 一次放电的前后台四段拆分（mAh）。 */
internal data class PowerSplit(
    val fgMah: Float = 0f,
    val fgsMah: Float = 0f,
    val bgMah: Float = 0f,
    val cachedMah: Float = 0f,
) {
    val total: Float get() = fgMah + fgsMah + bgMah + cachedMah
    val isEmpty: Boolean get() = total <= 0f
}

/** 四段堆叠条；[colors] 顺序与 fg / fgs / bg / cached 一致。 */
@Composable
internal fun PowerSplitBar(
    split: PowerSplit,
    colors: List<Color>,
    onCard: Color,
    modifier: Modifier = Modifier,
) {
    val values = listOf(split.fgMah, split.fgsMah, split.bgMah, split.cachedMah)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(onCard.copy(alpha = 0.08f)),
    ) {
        if (!split.isEmpty) {
            values.forEachIndexed { index, value ->
                if (value > 0f) {
                    Box(
                        Modifier
                            .weight(value)
                            .fillMaxHeight()
                            .background(colors.getOrElse(index) { onCard }),
                    )
                }
            }
        }
    }
}

/** 列表行内的一条占比细条（0..1）。 */
@Composable
internal fun PowerRowBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f)),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(color),
        )
    }
}

/** 曲线上的一个采样：电量 + 当时是否在充电（充电段换色）。 */
internal data class PowerTimelinePoint(
    val atMillis: Long,
    val levelPct: Int,
    val charging: Boolean,
)

/**
 * 耗电时间轴：设备电量曲线 + 每个时段列的高耗电应用图标。
 *
 * 图层（从下到上）：面积填充 → 参考横线 → 充电区间淡带 → 应用图标 → 电量描边 → 末端点。
 * 描边在图标之上，曲线永远连续；填充在图标之下，图标不会发灰。
 *
 * 图标只表示「这些候选应用在该时段前台 / 前台服务活跃」，不是该时段 mAh；
 * 候选集由调用方按整段耗电筛好。时段列、每列图标数与截断都由调用方算好，图表不推断。
 *
 * 采样点很密（24h 可到数百个），默认只画末端一点；点少时全画，避免短曲线读成断线。
 */
@Composable
internal fun PowerTimelineChart(
    points: List<PowerTimelinePoint>,
    buckets: List<PowerTimelineBucket>,
    rangeStart: Long,
    rangeEnd: Long,
    iconSize: Dp,
    lineWidth: Dp,
    showAxisLabels: Boolean,
    showGridLines: Boolean,
    onCard: Color,
    accent: Color,
    chargingColor: Color,
    emptyText: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (points.size < 2) {
        EmptyTimeline(
            text = emptyText,
            onCard = onCard,
            modifier = modifier.semantics { this.contentDescription = contentDescription },
        )
        return
    }

    val start = rangeStart
    val end = rangeEnd.coerceAtLeast(start + 1L)
    val span = end - start
    val runs = remember(points) { segmentRuns(points) }
    val chargeSpans = remember(points) { chargingSpans(points) }
    val last = points.last()

    Column(modifier = modifier.semantics { this.contentDescription = contentDescription }) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val chartW = maxWidth
            val chartH = maxHeight
            val iconBoxSize = iconSize + 4.dp
            val iconStep = iconSize + 2.dp
            val iconBottom = chartH - 2.dp

            fun xFraction(atMillis: Long): Float = ((atMillis - start).toFloat() / span.toFloat()).coerceIn(0f, 1f)

            fun xPx(atMillis: Long, width: Float): Float = xFraction(atMillis) * width

            // 底图：面积填充 + 参考横线 + 充电淡带。
            Canvas(Modifier.fillMaxSize()) {
                val pad = 2.dp.toPx()
                val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                fun point(p: PowerTimelinePoint) = Offset(
                    x = xPx(p.atMillis, size.width),
                    y = pad + usable * (1f - p.levelPct.coerceIn(0, 100) / 100f),
                )

                // 面积填充：纯色，不做渐变——小高度上渐变只剩一条脏边。
                val first = point(points.first())
                val lastPoint = point(last)
                val area = Path().apply {
                    moveTo(first.x, size.height)
                    lineTo(first.x, first.y)
                    points.forEach { p ->
                        val o = point(p)
                        lineTo(o.x, o.y)
                    }
                    lineTo(lastPoint.x, size.height)
                    close()
                }
                drawPath(area, accent.copy(alpha = 0.10f))

                if (showGridLines) {
                    listOf(25, 50, 75).forEach { level ->
                        val y = pad + usable * (1f - level / 100f)
                        drawLine(
                            color = onCard.copy(alpha = 0.07f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                // 充电区间：竖直淡带，压在填充之上才看得见。
                chargeSpans.forEach { charge ->
                    val from = point(points[charge.first]).x
                    val to = point(points[charge.last]).x
                    drawRect(
                        color = chargingColor.copy(alpha = 0.08f),
                        topLeft = Offset(from, 0f),
                        size = Size((to - from).coerceAtLeast(1.dp.toPx()), size.height),
                    )
                }
            }

            // 图标：填充之上、描边之下。
            buckets.forEach { bucket ->
                if (bucket.apps.isEmpty()) return@forEach
                val centerMs = bucket.startMillis + (bucket.endMillis - bucket.startMillis) / 2
                val centerX = chartW * xFraction(centerMs)
                bucket.apps.forEachIndexed { index, app ->
                    val y = iconBottom - iconBoxSize - iconStep * index
                    if (y < 0.dp) return@forEachIndexed
                    val x = (centerX - iconBoxSize / 2f).coerceIn(0.dp, (chartW - iconBoxSize).coerceAtLeast(0.dp))
                    key(bucket.startMillis, app.stableKey) {
                        TimelineAppIcon(
                            packageName = app.packageName,
                            userId = app.userId,
                            iconSize = iconSize,
                            onCard = onCard,
                            modifier = Modifier
                                .offset(x = x, y = y)
                                .size(iconBoxSize),
                        )
                    }
                }
            }

            // 描边：按颜色分段 Path，一次 stroke 一整段；画在图标之上，曲线不被图标割断。
            Canvas(Modifier.fillMaxSize()) {
                val pad = 2.dp.toPx()
                val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                fun point(p: PowerTimelinePoint) = Offset(
                    x = xPx(p.atMillis, size.width),
                    y = pad + usable * (1f - p.levelPct.coerceIn(0, 100) / 100f),
                )

                // 只有两端都在充电的线段才换色：拔电后的第一段仍按放电画。
                runs.forEach { run ->
                    val path = Path().apply {
                        val head = point(points[run.first])
                        moveTo(head.x, head.y)
                        for (index in run.first + 1..run.last) {
                            val o = point(points[index])
                            lineTo(o.x, o.y)
                        }
                    }
                    val charging = points[run.first].charging && points[run.first + 1].charging
                    drawPath(
                        path = path,
                        color = if (charging) chargingColor else accent,
                        style = Stroke(
                            width = lineWidth.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                if (points.size <= SparseDotThreshold) {
                    points.forEach { p ->
                        drawCircle(
                            color = if (p.charging) chargingColor else accent,
                            radius = 1.5.dp.toPx(),
                            center = point(p),
                        )
                    }
                } else {
                    val center = point(last)
                    val color = if (last.charging) chargingColor else accent
                    drawCircle(color = color.copy(alpha = 0.25f), radius = 4.dp.toPx(), center = center)
                    drawCircle(color = color, radius = 2.dp.toPx(), center = center)
                }
            }
        }

        if (showAxisLabels) {
            val startLabel = remember(context, start, span) {
                if (span > DayMillis) dateMinuteLabel(context, start) else clockLabel(context, start)
            }
            val endLabel = remember(context, end) { clockLabel(context, end) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = startLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard.copy(alpha = 0.4f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = endLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard.copy(alpha = 0.4f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 空态：一句提示 + 一条虚线基线，避免整块区域看起来像没画完。 */
@Composable
private fun EmptyTimeline(
    text: String,
    onCard: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier
                .width(48.dp)
                .height(1.dp),
        ) {
            drawLine(
                color = onCard.copy(alpha = 0.12f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                ),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = onCard.copy(alpha = 0.4f),
            maxLines = 1,
        )
    }
}

/** 时间轴上的一个应用图标：半透明圆底 + 细描边，压在曲线上也立得住。 */
@Composable
private fun TimelineAppIcon(
    packageName: String,
    userId: Int,
    iconSize: Dp,
    onCard: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val icon = rememberAppDrawable("app/$userId/$packageName") {
        AppIcons.drawable(context, packageName, userId = userId)
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(onCard.copy(alpha = 0.26f))
            .border(1.dp, onCard.copy(alpha = 0.10f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            AsyncImage(
                model = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                imageLoader = context.imageLoader,
            )
        } else {
            Box(
                Modifier
                    .size(iconSize * 0.6f)
                    .clip(CircleShape)
                    .background(onCard.copy(alpha = 0.4f)),
            )
        }
    }
}

/** 少于该点数时全画采样点；否则只画末端，密集点连起来就是一条珠链。 */
private const val SparseDotThreshold = 8

private const val DayMillis = 24L * 60 * 60 * 1000

/**
 * 同色线段的连续段，返回点下标区间（相邻段共用边界点，描边衔接不断线）。
 *
 * 分段判据是**线段两端都在充电**：只按单端判断会把拔电后的第一段也染成充电色。
 */
internal fun segmentRuns(points: List<PowerTimelinePoint>): List<IntRange> {
    if (points.size < 2) return emptyList()
    fun segmentCharging(index: Int): Boolean = points[index].charging && points[index + 1].charging

    val runs = ArrayList<IntRange>()
    var runStart = 0
    var current = segmentCharging(0)
    for (index in 1 until points.size - 1) {
        val next = segmentCharging(index)
        if (next != current) {
            runs.add(runStart..index)
            runStart = index
            current = next
        }
    }
    runs.add(runStart..points.lastIndex)
    return runs
}

/** 连续充电采样的点区间，用来画区间淡带。 */
internal fun chargingSpans(points: List<PowerTimelinePoint>): List<IntRange> {
    val spans = ArrayList<IntRange>()
    var start = -1
    points.forEachIndexed { index, point ->
        if (point.charging) {
            if (start < 0) start = index
        } else if (start >= 0) {
            spans.add(start..index - 1)
            start = -1
        }
    }
    if (start >= 0) spans.add(start..points.lastIndex)
    return spans
}

private fun clockLabel(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

/** 跨天范围（自上次充电）用「日期 + 时间」，避免首尾都只剩一个看不出哪天的 `HH:mm`。 */
private fun dateMinuteLabel(context: Context, millis: Long): String {
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, "MdHm")
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(pattern, locale))
}
