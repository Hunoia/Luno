package hunoia.luno.records.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hunoia.luno.records.R
import hunoia.luno.records.todo.TodoReminderFormat
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** 推迟时长下限（分钟）。 */
internal const val SnoozeMinMinutes = 1

/** 推迟时长上限（分钟）：6 小时。 */
internal const val SnoozeMaxMinutes = 6 * 60

/** 表盘自绘几何：只在本文件使用，集中声明避免 Canvas 调用点散落裸 dp。 */
private val SnoozeContentGap = 12.dp
private val SnoozeChipGap = 4.dp
private val SnoozeDialSize = 220.dp
private val SnoozeRingInset = 6.dp
private val SnoozeRingStroke = 10.dp
private val SnoozeTickOuterInset = 2.dp
private val SnoozeMajorTickLength = 11.dp
private val SnoozeMinorTickLength = 5.dp
private val SnoozeMajorTickStroke = 2.dp
private val SnoozeMinorTickStroke = 1.dp
private val SnoozeThumbInset = 20.dp
private val SnoozeThumbRadius = 9.dp

/** 「推迟时长」文案（分钟 → 中文），通知按钮与编辑页共用。 */
@Composable
internal fun snoozeDurationLabel(minutes: Int): String = TodoReminderFormat.snoozeDurationLabel(LocalContext.current, minutes)

/**
 * 推迟时长选择：圆形分钟表盘（0–59 分、60 刻度、拖动 / 点按）+ 0–6 小时快捷档。
 *
 * 总范围 1 分钟 – 6 小时：小时为 0 时分钟至少 1，选 6 小时时分钟固定 0。
 * 表盘只负责分钟，小时由快捷档决定，两者组合成 [SnoozeMaxMinutes] 以内的总时长。
 *
 * 习惯编辑页与待办设置共用；具体「推迟」语义（通知按钮文案 / 调度）由调用方负责。
 */
@Composable
internal fun SnoozeDurationDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (minutes: Int) -> Unit,
) {
    var total by remember {
        mutableIntStateOf(initialMinutes.coerceIn(SnoozeMinMinutes, SnoozeMaxMinutes))
    }
    val hour = total / 60
    val minute = total % 60
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.snooze_dialog_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SnoozeContentGap),
        ) {
            MinuteDial(
                minute = minute,
                enabled = hour < 6,
                onMinuteChange = { picked ->
                    val safeMinute = if (hour == 0) {
                        picked.coerceIn(1, 59)
                    } else {
                        picked.coerceIn(0, 59)
                    }
                    total = hour * 60 + safeMinute
                },
            )
            Text(
                text = snoozeDurationLabel(total),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SnoozeChipGap),
            ) {
                (0..6).forEach { h ->
                    PressFilterChip(
                        selected = h == hour,
                        onClick = {
                            total = when {
                                h == 6 -> SnoozeMaxMinutes
                                h == 0 -> (total % 60).coerceAtLeast(SnoozeMinMinutes)
                                else -> h * 60 + (total % 60)
                            }
                        },
                        label = {
                            Text(
                                text = h.toString(),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(total)
                dismiss()
            },
        )
    }
}

/** 60 刻度的分钟表盘：12 点方向为 0 分，顺时针递增；拖动 / 点按都能改。 */
@Composable
private fun MinuteDial(
    minute: Int,
    enabled: Boolean,
    onMinuteChange: (Int) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val surface = trackSurfaceColor()
    val dialModifier = Modifier
        .size(SnoozeDialSize)
        .then(
            if (enabled) {
                Modifier.pointerInput(Unit) {
                    fun update(position: Offset) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = position.x - cx
                        val dy = position.y - cy
                        if (dx == 0f && dy == 0f) return
                        var degrees = Math.toDegrees(
                            atan2(dy.toDouble(), dx.toDouble()),
                        ).toFloat() + 90f
                        if (degrees < 0f) degrees += 360f
                        onMinuteChange(((degrees / 6f).roundToInt()) % 60)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        update(down.position)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { change ->
                                if (change.pressed) {
                                    update(change.position)
                                    change.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
            } else {
                Modifier
            },
        )
    Box(modifier = dialModifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = minOf(size.width, size.height) / 2f - SnoozeRingInset.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = surface, radius = radius, center = center)
            // 已选区间的淡色弧，让「转了多少」一眼可见。
            drawArc(
                color = primary.copy(alpha = 0.16f),
                startAngle = -90f,
                sweepAngle = minute * 6f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = SnoozeRingStroke.toPx(), cap = StrokeCap.Round),
            )
            for (i in 0 until 60) {
                val major = i % 5 == 0
                val angle = Math.toRadians((i * 6 - 90).toDouble())
                val outer = radius - SnoozeTickOuterInset.toPx()
                val inner = outer - if (major) SnoozeMajorTickLength.toPx() else SnoozeMinorTickLength.toPx()
                val start = Offset(
                    center.x + (cos(angle) * inner).toFloat(),
                    center.y + (sin(angle) * inner).toFloat(),
                )
                val end = Offset(
                    center.x + (cos(angle) * outer).toFloat(),
                    center.y + (sin(angle) * outer).toFloat(),
                )
                drawLine(
                    color = if (i == minute) primary else track,
                    start = start,
                    end = end,
                    strokeWidth = if (major) SnoozeMajorTickStroke.toPx() else SnoozeMinorTickStroke.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val thumbAngle = Math.toRadians((minute * 6 - 90).toDouble())
            val thumbRadius = radius - SnoozeThumbInset.toPx()
            drawCircle(
                color = primary,
                radius = SnoozeThumbRadius.toPx(),
                center = Offset(
                    center.x + (cos(thumbAngle) * thumbRadius).toFloat(),
                    center.y + (sin(thumbAngle) * thumbRadius).toFloat(),
                ),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = minute.toString(),
                style = MaterialTheme.typography.displaySmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else track,
            )
            Text(
                text = stringResource(R.string.snooze_minutes_unit),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
