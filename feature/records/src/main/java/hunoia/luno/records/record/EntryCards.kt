package hunoia.luno.records.record

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.habit.HabitProgressArc
import hunoia.luno.records.trend.trendTimeText
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompletionBurstSpec
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.toColor
import hunoia.luno.ui.theme.tween
import java.time.LocalDate
import java.time.ZoneId

/** 方形卡名称与打卡圆之间的呼吸位；比行内间距大一点。 */
private val EntryTileNameGap = 10.dp

/** 打卡主视觉圆直径：卡片里的绝对主角。 */
private val EntryCheckDialSize = 64.dp

/**
 * 记录中心的打卡方卡（完成型）：名称 / 连击 + **大号打卡圆（主视觉）** + 状态副行。
 *
 * 打卡圆占主要视觉，点圆 = 打卡 / 撤销；点名称 / 状态 = 进详情。完成时圆填色弹跳并播放
 * 粒子扩散（[CompletionBurst]），宿主要把卡片保留到动效播完再收起（见中心页 `celebrating`）。
 * 计数项走整行曲线卡（`EntryNumberCard`）；随记走整行 [EntryNoteCard]。
 */
@Composable
internal fun EntryCheckTile(
    row: EntryToday,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    celebrate: Boolean,
    onCelebrated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = row.entry.colorSpec.toColor()
    val skipDial = !row.isCalendar || row.state == HabitDayState.SKIPPED
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 整卡（打卡圆以外）都可点进详情：名称 / 状态文字本身只有 16–24dp 高，
                // 逐块挂点击会低于 48dp 命中区（ui-guidelines §1 第 6 条）。打卡圆是子级
                // 可点元素，点它只打卡、不会触发这里。
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (row.settledToday) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (row.streak > 0) {
                    Spacer(Modifier.width(CardInnerSpacing))
                    StreakBadge(streak = row.streak, weekly = row.streakInWeeks)
                }
            }
            if (!skipDial) {
                EntryCheckDial(
                    row = row,
                    accent = accent,
                    done = row.checkedToday,
                    celebrate = celebrate,
                    onToggle = onCheck,
                    onCelebrated = onCelebrated,
                )
            }
            Text(
                text = entryStatusText(row),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 大号打卡圆：未完成 = 描边环（多次型带进度弧），完成 = 实心填充 + 勾选弹跳。
 * 完成动效（粒子扩散）由 [celebrate] 触发，播完回调 [onCelebrated] 让宿主收起卡片。
 */
@Composable
private fun EntryCheckDial(
    row: EntryToday,
    accent: Color,
    done: Boolean,
    celebrate: Boolean,
    onToggle: () -> Unit,
    onCelebrated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = cardSurfaceColor()
    val scheme = MaterialTheme.colorScheme
    val burst = remember { Animatable(0f) }
    LaunchedEffect(celebrate, done) {
        if (celebrate && done) {
            burst.snapTo(0f)
            burst.animateTo(1f, CompletionBurstSpec.tween())
            burst.snapTo(0f)
            onCelebrated()
        }
    }
    val checkScale by animateFloatAsState(
        targetValue = if (done) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "entryDialCheck",
    )
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val clickLabel = stringResource(
        if (done) R.string.entry_today_uncheck_confirm_title else R.string.entry_today_check_confirm_title,
    )
    val burstColors = remember(accent, scheme) {
        listOf(accent, scheme.primary, scheme.secondary, scheme.tertiary)
    }
    Box(
        modifier = modifier
            .size(EntryCheckDialSize)
            .pressClickable(onClickLabel = clickLabel, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = CanvasStrokeWidth.toPx() * 1.5f
            val radius = (size.minDimension - stroke) / 2f
            if (done) {
                drawCircle(color = accent, radius = radius)
            } else {
                drawCircle(color = surface, radius = radius)
                drawCircle(color = accent.copy(alpha = 0.85f), radius = radius, style = Stroke(width = stroke))
            }
        }
        if (!done && row.target > 1) {
            HabitProgressArc(
                progress = row.progress.coerceIn(0f, 1f),
                color = accent,
                strokeWidth = CanvasStrokeWidth,
                modifier = Modifier.matchParentSize(),
            )
        }
        Icon(
            imageVector = LunoIcons.Check.vector,
            contentDescription = null,
            tint = onAccent,
            modifier = Modifier
                .size(EntryCheckDialSize * 0.46f)
                .graphicsLayer {
                    scaleX = checkScale
                    scaleY = checkScale
                    alpha = checkScale
                },
        )
        CompletionBurst(progress = burst, colors = burstColors, modifier = Modifier.matchParentSize())
    }
}

/**
 * 随记整行卡（文本型）：色点 + 名称 / 今日条数 + 「记一条」，下方平铺**最近 3 条**随记正文
 * （跨天，最新在上，带时间 / 日期）。始终显示（没有记录时给空态提示），一眼能看到最近写了什么；
 * 点卡进详情看全文 / 展开为笔记。
 */
@Composable
internal fun EntryNoteCard(
    row: EntryToday,
    recentEvents: List<EntryEvent>,
    onOpen: () -> Unit,
    onNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val markColor = row.entry.colorSpec.toColor()
    val today = rememberTodayEpochDay()
    val zone = remember { ZoneId.systemDefault() }
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 整卡可点进详情（含标题 / 最近正文行）：逐块挂点击会低于 48dp 命中区
                // （ui-guidelines §1 第 6 条）。「记一条」是子级可点元素，点它不会触发这里。
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EntryTileMark(row = row, markColor = markColor)
                Spacer(Modifier.width(EntryTileNameGap))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entryStatusText(row),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(CardInnerSpacing))
                Box(
                    modifier = Modifier
                        .size(MinInteractiveSize)
                        .clip(CircleShape)
                        .pressClickable(onClick = onNote),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LunoIcons.Add.vector,
                        contentDescription = stringResource(R.string.entry_note_add),
                        tint = markColor,
                    )
                }
            }
            Spacer(Modifier.height(CardInnerSpacing))
            if (recentEvents.isEmpty()) {
                Text(
                    text = stringResource(R.string.entry_note_card_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                recentEvents.forEach { event ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = CardInnerSpacing / 2),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = noteRecentTimeLabel(event, today, zone),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(CardInnerSpacing))
                        Text(
                            text = event.text.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** 随记条目的时间/日期标签：今天只显示时刻，昨天 / 更早带上日标签（与时间轴同口径）。 */
@Composable
private fun noteRecentTimeLabel(event: EntryEvent, today: Long, zone: ZoneId): String {
    val time = trendTimeText(event.ts, zone)
    return when (event.day) {
        today -> time

        today - 1 -> stringResource(R.string.entry_day_yesterday) + " " + time

        else -> {
            val date = LocalDate.ofEpochDay(event.day)
            stringResource(R.string.entry_day_label, date.monthValue, date.dayOfMonth) + " " + time
        }
    }
}

/** 卡上的色点（与列表行同一视觉：浅底 + 实心点）。 */
@Composable
private fun EntryTileMark(row: EntryToday, markColor: Color) {
    Box(
        modifier =
        Modifier
            .size(MarkColorSize)
            .clip(SmallShape)
            .background(markColor.copy(alpha = if (row.settledToday) 0.10f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(MarkColorSize / 2)
                .clip(CircleShape)
                .background(markColor.copy(alpha = if (row.settledToday) 0.7f else 1f)),
        )
    }
}
