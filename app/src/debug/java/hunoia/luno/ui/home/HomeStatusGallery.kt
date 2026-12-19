package hunoia.luno.home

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hunoia.luno.home.R
import hunoia.luno.ui.component.ExpressiveShapePreset
import hunoia.luno.ui.component.ExpressiveStatusBadge
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.row.LunoNavChevron
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.floatingSurfaceColor

/**
 * 主页运行状态区「形态对比」画廊（**仅 debug 变体**）。
 *
 * 目的：最终方案落地前，在真机上把几种非卡片形态和现状并排看一遍再定。
 * 每个候选都只是静态展示（点击无副作用），状态由顶部三个按钮切换（运行 / 需要处理 / 暂不可用）。
 */
@Composable
fun HomeStatusGallery(modifier: Modifier = Modifier) {
    var level by remember { mutableStateOf(HomeRuntimeStatusLevel.Running) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "主页运行状态区（对比）",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = PageGutter, top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HomeRuntimeStatusLevel.entries.forEach { candidate ->
                PressTextButton(onClick = { level = candidate }, enabled = level != candidate) {
                    Text(stringResource(levelTitleRes(candidate)))
                }
            }
        }

        val status = sampleStatus(level)
        Variant("V0 · 最终方案（A 内容 + 中性卡片）") {
            HomeRuntimeStatusCard(
                runtimeStatus = status,
                onPrimaryAction = {},
                onToggleMaster = {},
                onOpenDetail = {},
                modifier = Modifier.padding(horizontal = PageGutter),
            )
        }
        Variant("A · 大胆英雄（大 M3E 徽章 · 无容器）") { HeroA(status) }
        Variant("B · 静谧英雄（徽章 + 轻淡底 + 细分割线）") { CalmHeroB(status) }
        Variant("C · 极简状态行（点 + 短字 + 行动）") { MinimalC(status) }
        Variant("E · 模糊胶囊（画廊内无背景模糊）") { BlurCapsuleVariant(status) }
        Variant("D · 内联状态（点 + 标题 · 描述）") { InlineD(status) }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Variant(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = PageGutter, top = 14.dp, bottom = 6.dp),
        )
        content()
    }
}

/** A：无容器英雄，大号 M3E 徽章 + 大标题 + 描述 + 箭头。 */
@Composable
private fun HeroA(status: HomeRuntimeStatus) {
    val accent = accentFor(status.level)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExpressiveStatusBadge(
            preset = presetFor(status.level),
            accent = accent,
            icon = iconFor(status.level),
            size = 56.dp,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        ) {
            Text(
                text = stringResource(levelTitleRes(status.level)),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = stringResource(issueDescRes(status)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        LunoNavChevron(tint = accent)
    }
}

/** B：静谧英雄，无整卡底色，只用很淡的色带托一层 + 底部分割线。 */
@Composable
private fun CalmHeroB(status: HomeRuntimeStatus) {
    val accent = accentFor(status.level)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.05f))
                .padding(horizontal = PageGutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveStatusBadge(
                preset = presetFor(status.level),
                accent = accent,
                icon = iconFor(status.level),
                size = 44.dp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = stringResource(levelTitleRes(status.level)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(issueDescRes(status)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            LunoNavChevron(tint = accent)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/** C：极简状态行，状态点 + 短标题 + 行尾行动。 */
@Composable
private fun MinimalC(status: HomeRuntimeStatus) {
    val accent = accentFor(status.level)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(accent, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(levelTitleRes(status.level)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (status.primaryIssue == HomePrimaryIssue.None) "去查看" else "去处理",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
        )
    }
}

/** E：模糊胶囊（画廊里用不透明浮层色近似，真实场景为毛模糊）。 */
@Composable
private fun BlurCapsuleVariant(status: HomeRuntimeStatus) {
    val accent = accentFor(status.level)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CapsuleShape)
                .background(floatingSurfaceColor())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(accent, CircleShape),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(levelTitleRes(status.level)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "查看",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** D：Linear 式内联状态，点 + 标题 · 描述挤在一行。 */
@Composable
private fun InlineD(status: HomeRuntimeStatus) {
    val accent = accentFor(status.level)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(accent, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(levelTitleRes(status.level)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "  ·  " + stringResource(issueDescRes(status)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private fun sampleStatus(level: HomeRuntimeStatusLevel): HomeRuntimeStatus {
    val issue = when (level) {
        HomeRuntimeStatusLevel.Running -> HomePrimaryIssue.None
        HomeRuntimeStatusLevel.NeedsAttention -> HomePrimaryIssue.KeepAliveDisabled
        HomeRuntimeStatusLevel.Unavailable -> HomePrimaryIssue.AccessibilityDisabled
    }
    return HomeRuntimeStatus(
        level = level,
        primaryIssue = issue,
        shizuku = HomeShizukuUiStatus.Authorized,
        items = emptyList(),
    )
}

@Composable
private fun accentFor(level: HomeRuntimeStatusLevel): Color = when (level) {
    HomeRuntimeStatusLevel.Running -> MaterialTheme.colorScheme.primary
    HomeRuntimeStatusLevel.NeedsAttention -> MaterialTheme.colorScheme.tertiary
    HomeRuntimeStatusLevel.Unavailable -> MaterialTheme.colorScheme.error
}

private fun presetFor(level: HomeRuntimeStatusLevel): ExpressiveShapePreset = when (level) {
    HomeRuntimeStatusLevel.Running -> ExpressiveShapePreset.Calm
    HomeRuntimeStatusLevel.NeedsAttention -> ExpressiveShapePreset.Attention
    HomeRuntimeStatusLevel.Unavailable -> ExpressiveShapePreset.Critical
}

private fun iconFor(level: HomeRuntimeStatusLevel): LunoIcon = when (level) {
    HomeRuntimeStatusLevel.Running -> LunoIcons.Check
    HomeRuntimeStatusLevel.NeedsAttention -> LunoIcons.Warning
    HomeRuntimeStatusLevel.Unavailable -> LunoIcons.Close
}

private fun levelTitleRes(level: HomeRuntimeStatusLevel): Int = when (level) {
    HomeRuntimeStatusLevel.Running -> R.string.home_status_running
    HomeRuntimeStatusLevel.NeedsAttention -> R.string.home_status_needs_attention
    HomeRuntimeStatusLevel.Unavailable -> R.string.home_status_unavailable
}

private fun issueDescRes(status: HomeRuntimeStatus): Int = when (status.primaryIssue) {
    HomePrimaryIssue.AccessibilityDisabled -> R.string.home_status_accessibility_desc
    HomePrimaryIssue.GestureDisabled -> R.string.home_status_gesture_desc
    HomePrimaryIssue.KeepAliveDisabled -> R.string.home_status_keep_alive_desc
    HomePrimaryIssue.None -> R.string.home_status_running_desc
}
