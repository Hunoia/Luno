package hunoia.luno.settings.notification

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactCheckBoxSize
import hunoia.luno.ui.theme.CompactCheckIconSize
import hunoia.luno.ui.theme.HairlineBorderWidth
import hunoia.luno.ui.theme.NotificationPreviewActionPaddingVertical
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor

internal data class CompactToggle(
    val title: String,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit,
)

/** 紧凑枚举选项：标题 + 自动换行胶囊选项，替代整行下拉。 */
@Composable
internal fun CompactChoiceBlock(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    shape: Shape = SmallShape,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardSurfaceColor())
            .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val background by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                    },
                    label = "compactChoiceBackground",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    label = "compactChoiceContent",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        Color.Transparent
                    },
                    label = "compactChoiceBorder",
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CapsuleShape)
                        .background(background)
                        .border(HairlineBorderWidth, borderColor, CapsuleShape)
                        .pressClickable { onSelect(index) }
                        .padding(horizontal = CardInnerSpacing, vertical = NotificationPreviewActionPaddingVertical),
                )
            }
        }
    }
}

/** 紧凑开关网格：两列可点选项，替代一整排整行开关。 */
@Composable
internal fun CompactToggleBlock(
    items: List<CompactToggle>,
    shape: Shape = SmallShape,
    columns: Int = 2,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardSurfaceColor())
            .padding(CardInnerSpacing),
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        items.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                rowItems.forEach { item ->
                    val background by animateColorAsState(
                        targetValue = if (item.checked) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                        },
                        label = "compactToggleBackground",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (item.checked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        label = "compactToggleContent",
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (item.checked) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            Color.Transparent
                        },
                        label = "compactToggleBorder",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(SmallShape)
                            .background(background)
                            .border(HairlineBorderWidth, borderColor, SmallShape)
                            .pressClickable { item.onCheckedChange(!item.checked) }
                            .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(CompactCheckBoxSize)
                                .clip(CircleShape)
                                .border(
                                    HairlineBorderWidth,
                                    if (item.checked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    },
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.checked) {
                                Icon(
                                    imageVector = LunoIcons.Check.vector,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(CompactCheckIconSize),
                                )
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = contentColor,
                            fontWeight = if (item.checked) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
