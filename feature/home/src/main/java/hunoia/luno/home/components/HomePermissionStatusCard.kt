package hunoia.luno.home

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.home.R
import hunoia.luno.ui.component.ExpressiveShapePreset
import hunoia.luno.ui.component.ExpressiveStatusBadge
import hunoia.luno.ui.component.ExpressiveStatusCard
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.StatusBadgeMediumSize

/**
 * 主页权限状态卡：**一行摘要 + 右侧一键授权**，无分组标题，逐项解释留给授权页。
 *
 * 与运行状态卡共用中性卡片外壳（A 内容 + M3E 方形徽章），但保留自己的「点卡进授权页 +
 * 行尾一键补齐」语义：
 * - 只数缺口，不分类：`missing` 里「必须」与「降级」不分开，主页不承担解释成本。
 * - 点卡去授权页；点右侧按钮在本页直接补当前缺失项（只补被跟踪的这几项，不静默扩权）。
 * - Shizuku 不可用时按钮降级为「需 Shizuku」并跳授权页。
 * - 无缺失时调用方不组合本卡（不占空间）。
 */
@Composable
fun HomePermissionStatusCard(
    missingCount: Int,
    shizukuReady: Boolean,
    isGranting: Boolean,
    onOpen: () -> Unit,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.error
    val title = pluralStringResource(R.plurals.home_permission_pending, missingCount, missingCount)
    val hint = stringResource(R.string.home_permission_pending_hint)

    ExpressiveStatusCard(
        modifier = modifier,
        onClick = onOpen,
        onClickLabel = hint,
        contentDescription = "$title，$hint",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PageGutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveStatusBadge(
                preset = ExpressiveShapePreset.Attention,
                accent = accent,
                icon = LunoIcons.Warning,
                size = StatusBadgeMediumSize,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = PageGutter),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.padding(start = PageGutter)) {
                PressTextButton(onClick = onGrant, enabled = !isGranting) {
                    Text(
                        text = stringResource(
                            when {
                                isGranting -> R.string.privileged_granting
                                shizukuReady -> R.string.home_permission_grant
                                else -> R.string.home_permission_grant_needs_shizuku
                            },
                        ),
                    )
                }
            }
        }
    }
}
