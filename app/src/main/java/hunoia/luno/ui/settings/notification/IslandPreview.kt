package hunoia.luno.ui.settings.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.R
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ConnectionRadius
import hunoia.luno.ui.theme.ContainerRadius
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.NoSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.ToolbarIconGap
import hunoia.luno.ui.theme.containerShape

/** 预设预览里可点选、并在下面设置行高亮的字段。 */
internal enum class IslandPreviewField { Title, Subtitle, Divider, Hint }

/**
 * 展开态岛卡预览（近似系统渲染，不引图片资源）。
 *
 * 点预览里的任意文字 = 选中该字段，下面的设置行标题前出现「▶」。
 * 文案用占位样例，颜色 / 窄体 / 分割线 / 提示行都跟随当前预设实时变化。
 */
@Composable
internal fun IslandCardPreview(
    style: NotificationStyle,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
) {
    val card = style.island.card
    val accent = style.accentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val titleColor = card.titleColor?.let { Color(it) } ?: accent
    val contentColor = card.contentColor?.let { Color(it) }
        ?: MaterialTheme.colorScheme.onSurfaceVariant
    val sampleTitle = stringResource(R.string.island_preview_sample_title)
    val sampleText = stringResource(R.string.island_preview_sample_text)
    val sampleHint = card.hint.ifBlank { stringResource(R.string.island_preview_sample_hint) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape(ContainerRadius))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(ToolbarIconGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (card.icon == IslandCardIcon.LEFT) AppIconDot()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (card.icon == IslandCardIcon.LEFT) CardInnerSpacing else NoSpacing),
            ) {
                PreviewHotspot(
                    text = sampleTitle,
                    color = titleColor,
                    selected = selected == IslandPreviewField.Title,
                    onClick = { onSelect(IslandPreviewField.Title) },
                )
                PreviewHotspot(
                    text = sampleText,
                    color = contentColor,
                    small = true,
                    selected = selected == IslandPreviewField.Subtitle,
                    onClick = { onSelect(IslandPreviewField.Subtitle) },
                )
            }
            if (card.icon == IslandCardIcon.RIGHT) AppIconDot()
        }
        if (card.divider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(IslandPreviewField.Divider) },
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PreviewHotspot(
                text = sampleHint,
                color = contentColor,
                small = true,
                selected = selected == IslandPreviewField.Hint,
                onClick = { onSelect(IslandPreviewField.Hint) },
            )
            if (style.actions.slots.any { it.place == NotificationActionPlace.HINT }) {
                Text(
                    text = stringResource(R.string.island_preview_sample_tag),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(containerShape(ConnectionRadius))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = CardInnerSpacing),
                )
            }
        }
        Text(
            text = stringResource(R.string.island_preview_tip),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun AppIconDot() {
    Box(
        modifier = Modifier
            .size(MarkColorSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    )
}

@Composable
private fun PreviewHotspot(
    text: String,
    color: Color,
    selected: Boolean,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        color = color,
        style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
        fontWeight = if (small) FontWeight.Normal else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(containerShape(ConnectionRadius))
            .clickable(onClick = onClick)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
            )
            .padding(horizontal = ToolbarIconGap),
    )
}

/** 收起态浮岛预览（图标 + 文本块），点一下在下面的版式行标出对应项。 */
@Composable
internal fun IslandCollapsedPreview(
    style: NotificationStyle,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val accent = style.accentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape(ContainerRadius))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onSelect)
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        AppIconDot()
        Text(
            text = style.island.layout.frontTitle.ifBlank {
                stringResource(R.string.island_preview_sample_capsule)
            },
            color = if (style.island.layout.highlightColor) accent else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .background(if (selected) accent.copy(alpha = 0.12f) else Color.Transparent),
        )
    }
}
