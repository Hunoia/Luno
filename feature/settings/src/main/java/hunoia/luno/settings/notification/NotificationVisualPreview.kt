package hunoia.luno.settings.notification

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.config.model.notification.NotificationActionButtonStyle
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.settings.R
import hunoia.luno.ui.component.LunoDivider
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ConnectionRadius
import hunoia.luno.ui.theme.ContainerRadius
import hunoia.luno.ui.theme.HairlineBorderWidth
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.NoSpacing
import hunoia.luno.ui.theme.NotificationPreviewActionPaddingVertical
import hunoia.luno.ui.theme.NotificationPreviewGlyphDot
import hunoia.luno.ui.theme.NotificationPreviewHeaderIconSize
import hunoia.luno.ui.theme.NotificationPreviewPillHorizontalPadding
import hunoia.luno.ui.theme.NotificationPreviewPillVerticalPadding
import hunoia.luno.ui.theme.NotificationPreviewProgressHeight
import hunoia.luno.ui.theme.NotificationPreviewStagePadding
import hunoia.luno.ui.theme.NotificationPreviewTagPaddingHorizontal
import hunoia.luno.ui.theme.NotificationPreviewTagPaddingVertical
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.ToolbarIconGap
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.containerShape

/**
 * 可视化预览：写清每个状态（收起态 / 展开态 / 通知栏 / Toast），
 * 文案直接来自「试发参数」与当前模板的渲染结果，图标使用实际通知图标。
 *
 * 右上角「形式」菜单可直接切换岛形态（非超级岛时切换呈现方式）。
 */
@Composable
internal fun NotificationVisualPreview(
    style: NotificationStyle,
    payload: NotificationTestPayload,
    formId: IslandFormId,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
    onSelectForm: (IslandFormId) -> Unit,
    onSelectMode: (NotificationMode) -> Unit,
) {
    val model = NotificationPreviewModelFactory.build(
        style = style,
        payload = payload,
        dismissActionLabel = stringResource(R.string.notification_preset_action_dismiss),
        collapseActionLabel = stringResource(R.string.notification_preset_action_collapse_island),
    )
    val menuState = rememberLunoMenuState()
    val formTitle = stringResource(
        IslandFormTemplates.all.firstOrNull { it.id == formId }?.titleRes
            ?: R.string.island_form_custom,
    )
    val headerLabel = if (style.usesIsland) {
        stringResource(R.string.notification_preview_form_label, formTitle)
    } else {
        stringResource(style.mode.labelRes)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape(ContainerRadius))
            .background(cardSurfaceColor())
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                Icon(
                    imageVector = LunoIcons.Visibility.vector,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(NotificationPreviewHeaderIconSize),
                )
                Text(
                    text = stringResource(R.string.notification_preview_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                LunoMenuButton(state = menuState) {
                    Row(
                        modifier = Modifier
                            .clip(CapsuleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(
                                horizontal = NotificationPreviewTagPaddingHorizontal,
                                vertical = NotificationPreviewTagPaddingVertical,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ToolbarIconGap),
                    ) {
                        Text(
                            text = headerLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = LunoIcons.ExpandMore.vector,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(NotificationPreviewHeaderIconSize),
                        )
                    }
                }
                LunoDropdownMenu(state = menuState) {
                    if (style.usesIsland) {
                        IslandFormTemplates.all.forEach { form ->
                            LunoDropdownMenuItem(
                                text = stringResource(form.titleRes),
                                leadingIcon = if (form.id == formId) {
                                    { Icon(LunoIcons.Check.vector, contentDescription = null) }
                                } else {
                                    { Icon(form.icon.vector, contentDescription = null) }
                                },
                                onClick = { onSelectForm(form.id) },
                            )
                        }
                    } else {
                        NotificationMode.entries.forEach { mode ->
                            LunoDropdownMenuItem(
                                text = stringResource(mode.labelRes),
                                leadingIcon = if (mode == style.mode) {
                                    { Icon(LunoIcons.Check.vector, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = { onSelectMode(mode) },
                            )
                        }
                    }
                }
            }
        }
        when (model.mode) {
            NotificationPreviewModel.NotificationModeLabel.Toast -> {
                PreviewStateBlock(stringResource(R.string.notification_preview_state_toast)) {
                    ToastPreview(style, model, selected, onSelect)
                }
            }

            NotificationPreviewModel.NotificationModeLabel.Standard -> {
                PreviewStateBlock(stringResource(R.string.notification_preview_state_shade)) {
                    ShadePreview(style, model, selected, onSelect)
                }
            }

            NotificationPreviewModel.NotificationModeLabel.Live -> {
                PreviewStateBlock(stringResource(R.string.notification_preview_state_live)) {
                    CollapsedPreview(style, model, selected, onSelect)
                }
                PreviewStateBlock(stringResource(R.string.notification_preview_state_shade)) {
                    ShadePreview(style, model, selected, onSelect)
                }
            }

            NotificationPreviewModel.NotificationModeLabel.Island -> {
                PreviewStateBlock(stringResource(R.string.notification_preview_state_collapsed)) {
                    CollapsedPreview(style, model, selected, onSelect)
                }
                PreviewStateBlock(stringResource(R.string.notification_preview_state_expanded)) {
                    ExpandedCardPreview(style, model, selected, onSelect)
                }
                PreviewStateBlock(
                    text = stringResource(R.string.notification_preview_state_shade),
                    active = style.island.keepShadeNotification,
                ) {
                    if (style.island.keepShadeNotification) {
                        ShadePreview(style, model, selected, onSelect)
                    } else {
                        Text(
                            text = stringResource(R.string.notification_preview_state_shade_off),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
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
private fun PreviewStateBlock(
    text: String,
    active: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ToolbarIconGap)) {
        PreviewStateLabel(text, active = active)
        content()
    }
}

@Composable
private fun PreviewStateLabel(text: String, active: Boolean = true) {
    Row(
        modifier = Modifier
            .clip(CapsuleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(
                horizontal = NotificationPreviewTagPaddingHorizontal,
                vertical = NotificationPreviewTagPaddingVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ToolbarIconGap),
    ) {
        Box(
            modifier = Modifier
                .size(NotificationPreviewGlyphDot)
                .clip(CircleShape)
                .background(
                    if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                ),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun PreviewStage(
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape(ContainerRadius))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f))
            .border(
                HairlineBorderWidth,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                containerShape(ContainerRadius),
            )
            .padding(NotificationPreviewStagePadding),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
private fun PresetIcon(style: NotificationStyle, tint: Color = MaterialTheme.colorScheme.primary) {
    NotificationIconBadge(
        iconKey = style.icon,
        iconPath = style.iconPath,
        size = MarkColorSize,
        tint = tint,
    )
}

@Composable
private fun CollapsedPreview(
    style: NotificationStyle,
    model: NotificationPreviewModel,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
) {
    val layout = style.island.layout
    val effective = if (layout.left.slot == IslandLayoutSlot.NONE && layout.right.slot == IslandLayoutSlot.NONE) {
        IslandLayout.DEFAULT
    } else {
        layout
    }
    val contentColor = MaterialTheme.colorScheme.inverseOnSurface
    val highlightColor = MaterialTheme.colorScheme.inversePrimary
    PreviewStage {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CapsuleShape)
                .background(MaterialTheme.colorScheme.inverseSurface)
                .padding(
                    horizontal = NotificationPreviewPillHorizontalPadding,
                    vertical = NotificationPreviewPillVerticalPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            val left = effective.left
            if (left.slot == IslandLayoutSlot.ICON || left.slot == IslandLayoutSlot.ICON_TEXT) {
                PresetIcon(style, tint = contentColor)
            }
            if (left.slot == IslandLayoutSlot.ICON_TEXT || left.slot == IslandLayoutSlot.TEXT) {
                CollapsedSideText(
                    side = model.collapsedLeft,
                    highlight = layout.highlightColor,
                    contentColor = contentColor,
                    highlightColor = highlightColor,
                    selected = selected,
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f),
                )
            }
            val right = effective.right
            if (right.slot == IslandLayoutSlot.TEXT) {
                CollapsedSideText(
                    side = model.collapsedRight,
                    highlight = layout.highlightColor,
                    contentColor = contentColor,
                    highlightColor = highlightColor,
                    selected = selected,
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f),
                )
            }
            if (right.slot == IslandLayoutSlot.ICON) {
                PresetIcon(style, tint = contentColor)
            }
        }
    }
}

@Composable
private fun CollapsedSideText(
    side: PreviewCollapsedSide,
    highlight: Boolean,
    contentColor: Color,
    highlightColor: Color,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (side.frontTitle.isNotBlank()) {
            Text(
                text = side.frontTitle,
                color = contentColor.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (side.title.isNotBlank()) {
            PreviewHotspot(
                text = side.title,
                color = if (highlight) highlightColor else contentColor,
                selected = selected == IslandPreviewField.Capsule,
                selectedColor = highlightColor,
                onClick = { onSelect(IslandPreviewField.Capsule) },
            )
        }
        if (side.subtitle.isNotBlank()) {
            Text(
                text = side.subtitle,
                color = contentColor.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExpandedCardPreview(
    style: NotificationStyle,
    model: NotificationPreviewModel,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
) {
    val card = style.island.card
    val accent = style.accentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val titleColor = card.titleColor?.let { Color(it) } ?: accent
    val contentColor = card.contentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant
    val cardBackground = style.backgroundColor?.let { Color(it) } ?: cardSurfaceColor()
    val hasHint = model.hintTitle.isNotBlank() || model.hintSubtitle.isNotBlank() ||
        model.hintContent.isNotBlank() || model.hintAction != null
    PreviewStage {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(containerShape(ContainerRadius))
                .background(cardBackground)
                .border(
                    HairlineBorderWidth,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    containerShape(ContainerRadius),
                )
                .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (model.cardIcon == IslandCardIcon.LEFT) {
                    Box(modifier = Modifier.pressClickable { onSelect(IslandPreviewField.Icon) }) {
                        PresetIcon(style)
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (model.cardIcon == IslandCardIcon.LEFT) CardInnerSpacing else NoSpacing),
                ) {
                    PreviewHotspot(
                        text = model.cardTitle,
                        color = titleColor,
                        selected = selected == IslandPreviewField.Title,
                        onClick = { onSelect(IslandPreviewField.Title) },
                    )
                    if (model.cardSubtitle.isNotBlank()) {
                        PreviewHotspot(
                            text = model.cardSubtitle,
                            color = contentColor,
                            small = true,
                            selected = selected == IslandPreviewField.Subtitle,
                            onClick = { onSelect(IslandPreviewField.Subtitle) },
                        )
                    }
                    if (model.cardExtras.isNotEmpty()) {
                        PreviewHotspot(
                            text = model.cardExtras.joinToString(" · "),
                            color = contentColor,
                            small = true,
                            selected = selected == IslandPreviewField.Extras,
                            onClick = { onSelect(IslandPreviewField.Extras) },
                        )
                    }
                }
                if (model.cardIcon == IslandCardIcon.RIGHT) {
                    Box(modifier = Modifier.pressClickable { onSelect(IslandPreviewField.Icon) }) {
                        PresetIcon(style)
                    }
                }
            }
            if (model.hasDivider) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(containerShape(ConnectionRadius))
                        .background(
                            if (selected == IslandPreviewField.Divider) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                Color.Transparent
                            },
                        )
                        .pressClickable { onSelect(IslandPreviewField.Divider) }
                        .padding(vertical = ToolbarIconGap),
                ) {
                    LunoDivider()
                }
            }
            if (model.hasProgress) {
                val percent = model.progressPercent ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressClickable { onSelect(IslandPreviewField.Progress) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(NotificationPreviewProgressHeight)
                            .clip(CapsuleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(percent / 100f)
                                .height(NotificationPreviewProgressHeight)
                                .clip(CapsuleShape)
                                .background(
                                    style.island.progress.reachColor?.let { Color(it) } ?: accent,
                                ),
                        )
                    }
                    if (model.progressPercent != null) {
                        Text(
                            text = "$percent%",
                            color = contentColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            if (model.rowActions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    model.rowActions.forEach { action ->
                        ActionChip(
                            action = action,
                            accent = accent,
                            selected = selected == IslandPreviewField.Action,
                            modifier = Modifier.weight(1f),
                        ) {
                            onSelect(IslandPreviewField.Action)
                        }
                    }
                }
            }
            if (hasHint) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(containerShape(ConnectionRadius))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                        .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .pressClickable { onSelect(IslandPreviewField.Hint) },
                    ) {
                        if (model.hintTitle.isNotBlank()) {
                            PreviewHotspot(
                                text = model.hintTitle,
                                color = contentColor,
                                small = true,
                                selected = selected == IslandPreviewField.Hint,
                                onClick = { onSelect(IslandPreviewField.Hint) },
                            )
                        }
                        if (model.hintSubtitle.isNotBlank()) {
                            Text(
                                text = model.hintSubtitle,
                                color = contentColor,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val round = model.hintSubtitle.isNotBlank()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        if (model.hintContent.isNotBlank()) {
                            Text(
                                text = model.hintContent,
                                color = if (round) contentColor else MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(containerShape(ConnectionRadius))
                                    .background(
                                        model.hintBgColor?.let { Color(it) }
                                            ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    )
                                    .pressClickable { onSelect(IslandPreviewField.Hint) }
                                    .padding(
                                        horizontal = CardInnerSpacing,
                                        vertical = NotificationPreviewTagPaddingVertical,
                                    ),
                            )
                        }
                        model.hintAction?.let { action ->
                            HintActionButton(
                                action = action,
                                accent = accent,
                                round = round,
                                bgColor = model.hintBgColor,
                                selected = selected == IslandPreviewField.Action,
                                onClick = { onSelect(IslandPreviewField.Action) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShadePreview(
    style: NotificationStyle,
    model: NotificationPreviewModel,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
) {
    PreviewStage {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(containerShape(ContainerRadius))
                .background(cardSurfaceColor())
                .border(
                    HairlineBorderWidth,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    containerShape(ContainerRadius),
                )
                .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PresetIcon(style)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = CardInnerSpacing),
                ) {
                    PreviewHotspot(
                        text = model.title,
                        color = style.accentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface,
                        selected = selected == IslandPreviewField.ShadeTitle,
                        onClick = { onSelect(IslandPreviewField.ShadeTitle) },
                    )
                    PreviewHotspot(
                        text = model.text,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        small = true,
                        selected = selected == IslandPreviewField.ShadeText,
                        onClick = { onSelect(IslandPreviewField.ShadeText) },
                    )
                }
            }
            if (model.rowActions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    model.rowActions.forEach { action ->
                        ActionChip(
                            action = action,
                            accent = style.accentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
                            selected = selected == IslandPreviewField.Action,
                            modifier = Modifier.weight(1f),
                        ) { onSelect(IslandPreviewField.Action) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToastPreview(
    style: NotificationStyle,
    model: NotificationPreviewModel,
    selected: IslandPreviewField?,
    onSelect: (IslandPreviewField?) -> Unit,
) {
    val contentColor = MaterialTheme.colorScheme.inverseOnSurface
    PreviewStage(contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CapsuleShape)
                .background(MaterialTheme.colorScheme.inverseSurface)
                .padding(
                    horizontal = NotificationPreviewPillHorizontalPadding,
                    vertical = NotificationPreviewPillVerticalPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            PresetIcon(style, tint = contentColor)
            PreviewHotspot(
                text = model.toastText,
                color = contentColor,
                selected = selected == IslandPreviewField.ToastText,
                selectedColor = MaterialTheme.colorScheme.inversePrimary,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(IslandPreviewField.ToastText) },
            )
        }
    }
}

@Composable
private fun HintActionButton(
    action: PreviewAction,
    accent: Color,
    round: Boolean,
    bgColor: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (round) {
        bgColor?.let { Color(it) } ?: accent
    } else {
        bgColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    }
    val contentColor = if (round) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        } else {
            Color.Transparent
        },
        label = "hintActionBorder",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing / 2),
        modifier = Modifier
            .clip(containerShape(ConnectionRadius))
            .background(background)
            .border(HairlineBorderWidth, borderColor, containerShape(ConnectionRadius))
            .pressClickable(onClick = onClick)
            .padding(horizontal = CardInnerSpacing, vertical = NotificationPreviewTagPaddingVertical),
    ) {
        NotificationIconBadge(
            iconKey = null,
            iconPath = action.iconPath,
            size = NotificationPreviewGlyphDot,
            tint = contentColor,
        )
        Text(
            text = action.title,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ActionChip(
    action: PreviewAction,
    accent: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val filled = action.buttonStyle == NotificationActionButtonStyle.FILLED_SYSTEM ||
        action.buttonStyle == NotificationActionButtonStyle.FILLED_ACCENT ||
        action.buttonStyle == NotificationActionButtonStyle.FILLED_CUSTOM
    val background = when (action.buttonStyle) {
        NotificationActionButtonStyle.FILLED_SYSTEM -> MaterialTheme.colorScheme.primary

        NotificationActionButtonStyle.FILLED_ACCENT -> accent

        NotificationActionButtonStyle.FILLED_CUSTOM -> action.backgroundColor?.let { Color(it) }
            ?: MaterialTheme.colorScheme.primary

        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
    }
    val textColor = when {
        action.textColor != null -> Color(action.textColor)
        filled -> MaterialTheme.colorScheme.onPrimary
        action.buttonStyle == NotificationActionButtonStyle.TEXT_COLOR -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
            filled -> Color.Transparent
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
        },
        label = "actionChipBorder",
    )
    Row(
        modifier = modifier
            .clip(containerShape(ConnectionRadius))
            .background(background)
            .border(HairlineBorderWidth, borderColor, containerShape(ConnectionRadius))
            .pressClickable(onClick = onClick)
            .padding(vertical = NotificationPreviewActionPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        NotificationIconBadge(
            iconKey = null,
            iconPath = action.iconPath,
            size = NotificationPreviewGlyphDot,
            tint = textColor,
        )
        Text(
            text = action.title,
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = CardInnerSpacing / 2),
        )
    }
}

@Composable
private fun PreviewHotspot(
    text: String,
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    if (text.isBlank()) return
    val background by animateColorAsState(
        targetValue = if (selected) selectedColor.copy(alpha = 0.18f) else Color.Transparent,
        label = "previewHotspotBackground",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) selectedColor.copy(alpha = 0.65f) else Color.Transparent,
        label = "previewHotspotBorder",
    )
    Text(
        text = text,
        color = color,
        style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
        fontWeight = if (small) FontWeight.Normal else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(containerShape(ConnectionRadius))
            .background(background)
            .border(HairlineBorderWidth, borderColor, containerShape(ConnectionRadius))
            .pressClickable(onClick = onClick)
            .padding(horizontal = NotificationPreviewTagPaddingHorizontal),
    )
}
