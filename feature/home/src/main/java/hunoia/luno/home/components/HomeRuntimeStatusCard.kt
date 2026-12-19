package hunoia.luno.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.home.R
import hunoia.luno.ui.component.ExpressiveShapePreset
import hunoia.luno.ui.component.ExpressiveStatusBadge
import hunoia.luno.ui.component.ExpressiveStatusCard
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.component.pressToggleable
import hunoia.luno.ui.component.row.LunoNavChevron
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.StatusBadgeLargeSize

private fun statusIcon(level: HomeRuntimeStatusLevel): LunoIcon = when (level) {
    HomeRuntimeStatusLevel.Running -> LunoIcons.Check
    HomeRuntimeStatusLevel.NeedsAttention -> LunoIcons.Warning
    HomeRuntimeStatusLevel.Unavailable -> LunoIcons.Close
}

private fun statusTitleRes(level: HomeRuntimeStatusLevel): Int = when (level) {
    HomeRuntimeStatusLevel.Running -> R.string.home_status_running
    HomeRuntimeStatusLevel.NeedsAttention -> R.string.home_status_needs_attention
    HomeRuntimeStatusLevel.Unavailable -> R.string.home_status_unavailable
}

private fun statusPreset(level: HomeRuntimeStatusLevel): ExpressiveShapePreset = when (level) {
    HomeRuntimeStatusLevel.Running -> ExpressiveShapePreset.Calm
    HomeRuntimeStatusLevel.NeedsAttention -> ExpressiveShapePreset.Attention
    HomeRuntimeStatusLevel.Unavailable -> ExpressiveShapePreset.Critical
}

@Composable
private fun statusAccent(level: HomeRuntimeStatusLevel): Color = when (level) {
    HomeRuntimeStatusLevel.Running -> MaterialTheme.colorScheme.primary
    HomeRuntimeStatusLevel.NeedsAttention -> MaterialTheme.colorScheme.tertiary
    HomeRuntimeStatusLevel.Unavailable -> MaterialTheme.colorScheme.error
}

private val HomePrimaryIssue.descRes: Int?
    get() = when (this) {
        HomePrimaryIssue.AccessibilityDisabled -> R.string.home_status_accessibility_desc
        HomePrimaryIssue.GestureDisabled -> R.string.home_status_gesture_desc
        HomePrimaryIssue.KeepAliveDisabled -> R.string.home_status_keep_alive_desc
        HomePrimaryIssue.None -> null
    }

/** 卡体主行动文案：同时用作行尾提示、无障碍 `onClickLabel` 与语义描述。 */
private val HomePrimaryIssue.actionRes: Int
    get() = when (this) {
        HomePrimaryIssue.AccessibilityDisabled -> R.string.home_status_action_enable_accessibility
        HomePrimaryIssue.GestureDisabled -> R.string.home_status_action_enable_gesture
        HomePrimaryIssue.KeepAliveDisabled -> R.string.home_status_action_enable_keepalive
        HomePrimaryIssue.None -> R.string.home_status_action_view
    }

/**
 * 主页运行状态卡（A 大胆英雄内容 + 中性卡片容器）。
 *
 * 两个命中区（见 ui-guidelines §4.5.1 第 6 条）：
 *  - **左侧方形 M3E 徽章 = 手势总闸开关**：`checked = 无障碍已开 && 手势总闸开启`（有效总闸）。
 *    开走启用链路（Shizuku → 开无障碍 → 开保活 → 恢复悬浮球，失败跳无障碍设置），
 *    关切手势 + 停保活（不动无障碍服务）。
 *  - **卡体 = 主行动**：有故障点击 = 一键修复（`onPrimaryAction`）；运行正常点击 = 开明细
 *    （`onOpenDetail`）；任何状态长按都能进明细。
 *
 * 状态色只由方形徽章承载；卡片本体是中性 squircle，不做整卡变形 / 描边。
 */
@Composable
fun HomeRuntimeStatusCard(
    runtimeStatus: HomeRuntimeStatus,
    onPrimaryAction: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val level = runtimeStatus.level
    val accent = statusAccent(level)
    val actionLabel = stringResource(runtimeStatus.primaryIssue.actionRes)
    val detailLabel = stringResource(R.string.home_status_sheet_title)
    val masterLabel = stringResource(R.string.home_status_sheet_gesture)
    val running = runtimeStatus.primaryIssue == HomePrimaryIssue.None
    val accessibilityOn =
        runtimeStatus.items.firstOrNull { it.type == HomeStatusItemType.Accessibility }?.available == true
    val gestureOn =
        runtimeStatus.items.firstOrNull { it.type == HomeStatusItemType.Gesture }?.available == true
    val masterOn = accessibilityOn && gestureOn

    ExpressiveStatusCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PageGutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 方形 M3E 状态徽章：形状随状态 morph，状态色只在这里；同时是总闸开关本体。
            Box(
                modifier = Modifier
                    .pressToggleable(value = masterOn, onValueChange = onToggleMaster)
                    .semantics { contentDescription = masterLabel },
            ) {
                AnimatedContent(
                    targetState = level,
                    transitionSpec = {
                        (
                            fadeIn(tween(hunoia.luno.ui.theme.MotionPageEnter)) +
                                scaleIn(initialScale = 0.7f, animationSpec = tween(hunoia.luno.ui.theme.MotionPageEnter))
                            ) togetherWith fadeOut(tween(hunoia.luno.ui.theme.MotionPageExit))
                    },
                    label = "statusBadge",
                ) { statusLevel ->
                    ExpressiveStatusBadge(
                        preset = statusPreset(statusLevel),
                        accent = statusAccent(statusLevel),
                        icon = statusIcon(statusLevel),
                        size = StatusBadgeLargeSize,
                    )
                }
            }
            // 卡体：主行动（故障一键修复 / 正常开明细），长按开明细；与徽标是两个独立命中区。
            Row(
                modifier = Modifier
                    .weight(1f)
                    .pressCombinedClickable(
                        onClickLabel = actionLabel,
                        onLongClickLabel = detailLabel,
                        onLongClick = onOpenDetail,
                        role = Role.Button,
                        onClick = if (running) onOpenDetail else onPrimaryAction,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 标题/描述随状态「向上滚动 + 淡入淡出」，contentKey 只取 level/primaryIssue。
                AnimatedContent(
                    targetState = runtimeStatus,
                    contentKey = { status -> status.level to status.primaryIssue },
                    transitionSpec = {
                        (
                            (
                                fadeIn(tween(hunoia.luno.ui.theme.MotionStatusIn)) +
                                    slideInVertically(tween(hunoia.luno.ui.theme.MotionStatusIn)) { height -> height / 3 }
                                ) togetherWith
                                (
                                    fadeOut(tween(hunoia.luno.ui.theme.MotionStatusOut)) +
                                        slideOutVertically(tween(hunoia.luno.ui.theme.MotionStatusOut)) { height -> -height / 3 }
                                    )
                            ).using(SizeTransform(clip = false))
                    },
                    label = "statusText",
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = PageGutter),
                ) { status ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(statusTitleRes(status.level)),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(status.primaryIssue.descRes ?: R.string.home_status_running_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // 行尾：运行正常显示进入明细的箭头；有故障显示主行动文案（点卡体即执行）。
                if (running) {
                    LunoNavChevron(
                        tint = accent,
                        modifier = Modifier.padding(start = PageGutter),
                    )
                } else {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        maxLines = 1,
                        modifier = Modifier.padding(start = PageGutter),
                    )
                }
            }
        }
    }
}
