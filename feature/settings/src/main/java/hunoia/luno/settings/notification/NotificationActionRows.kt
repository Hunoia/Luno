package hunoia.luno.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.NotificationActionButtonStyle
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationActionSlot
import hunoia.luno.config.model.notification.NotificationActionSource
import hunoia.luno.config.model.notification.NotificationActionStyle
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.notification.PresetAction
import hunoia.luno.config.model.notification.PresetActionKind
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.icon.LunoIcons

/** 把预设里的槽位补齐到固定 2 个，缺位回退默认槽位（别再叠一个 `CALLER_FIRST`）。 */
internal fun NotificationStyle.actionSlots(): List<NotificationActionSlot> = List(NotificationActionStyle.MAX_SLOTS) { index ->
    actions.slots.getOrNull(index)
        ?: NotificationActionStyle.DEFAULT_SLOTS.getOrNull(index)
        ?: NotificationActionSlot()
}

/** 把预设里的动作补齐到固定 2 个。 */
internal fun NotificationStyle.presetActions(): List<PresetAction> = List(NotificationActionStyle.MAX_PRESET_ACTIONS) { index ->
    actions.presetActions.getOrNull(index) ?: PresetAction()
}

/**
 * 被槽位实际引用的预设动作下标（升序）。
 *
 * 预设动作区只在被引用时出现：没有槽位选 `PRESET_*` 就不该让每个预设多出两块空表单。
 */
internal fun NotificationStyle.referencedPresetActionIndexes(): List<Int> {
    val sources = actionSlots().filter { it.visible }.map { it.source }.toSet()
    return buildList {
        if (NotificationActionSource.PRESET_FIRST in sources) add(0)
        if (NotificationActionSource.PRESET_SECOND in sources) add(1)
    }
}

/** 写入第 [index] 个槽位。 */
internal fun NotificationStyle.withSlot(
    index: Int,
    transform: (NotificationActionSlot) -> NotificationActionSlot,
): NotificationStyle {
    val updated = actionSlots().toMutableList()
    updated[index] = transform(updated[index])
    return copy(actions = actions.copy(slots = updated))
}

/** 写入第 [index] 个预设动作。 */
internal fun NotificationStyle.withPresetAction(
    index: Int,
    transform: (PresetAction) -> PresetAction,
): NotificationStyle {
    val updated = presetActions().toMutableList()
    updated[index] = transform(updated[index])
    return copy(actions = actions.copy(presetActions = updated))
}

/**
 * 预设的「按钮」分区：形态 + 两个槽位。
 *
 * 槽位只选来源（调用方第 1/2 个动作 / 预设动作 1/2）与呈现，排序 = 改来源，
 * 隐藏 = 关掉「显示」；调用方自己的动作顺序不会因此改变。系统动作形态下样式 / 颜色 /
 * 收起三态都不生效（由 SystemUI 决定），这里直接隐藏，避免给出假的开关。
 */
@Composable
internal fun LunoGroupScope.notificationActionSlotRows(
    style: NotificationStyle,
    onWrite: ((NotificationStyle) -> NotificationStyle) -> Unit,
    onPickIcon: (NotificationIconTarget) -> Unit,
    onPickColor: (NotificationColorTarget) -> Unit,
    placeholders: List<NotificationPlaceholder> = emptyList(),
    templateInsert: TemplateInsert? = null,
    onRequestInsert: (String, String) -> Unit = { _, _ -> },
    onConsumeInsert: () -> Unit = {},
) {
    val slots = style.actionSlots()
    for (index in 0 until NotificationActionStyle.MAX_SLOTS) {
        val slotKey = "action_slot_$index"
        val slot = slots[index]
        dropdownRow(
            title = stringResource(R.string.notification_action_slot, index + 1),
            subtitle = stringResource(R.string.notification_action_source),
            options = NotificationActionSource.entries.map { sourceLabel(it) },
            selectedIndex = slot.source.ordinal,
            onSelect = { selected ->
                onWrite { current ->
                    current.withSlot(index) {
                        it.copy(source = NotificationActionSource.entries[selected])
                    }
                }
            },
        )
        switchRow(
            title = stringResource(R.string.notification_action_visible),
            checked = slot.visible,
            onCheckedChange = { checked ->
                onWrite { current -> current.withSlot(index) { it.copy(visible = checked) } }
            },
        )
        if (!slot.visible) continue

        dropdownRow(
            title = stringResource(R.string.notification_action_place),
            options = NotificationActionPlace.entries.map { placeLabel(it) },
            selectedIndex = slot.place.ordinal,
            onSelect = { selected ->
                onWrite { current ->
                    current.withSlot(index) {
                        it.copy(place = NotificationActionPlace.entries[selected])
                    }
                }
            },
        )
        if (slot.place == NotificationActionPlace.HINT) {
            // 提示行标签只吃文案：底色 / 图标 / 收起三态都不生效，不给出假开关。
            inputRow(
                label = stringResource(R.string.notification_action_title_template),
                value = slot.titleTemplate,
                onValueChange = { value ->
                    onWrite { current -> current.withSlot(index) { it.copy(titleTemplate = value) } }
                },
                placeholder = stringResource(R.string.notification_action_title_template_placeholder),
                trailing = {
                    PlaceholderMenuButton(placeholders + actionTitlePlaceholder) {
                        onRequestInsert(slotKey, it.templateToken)
                    }
                },
                insertRequest = templateInsert?.takeIf { it.key == slotKey }?.token,
                onInsertRequestConsumed = onConsumeInsert,
            )
            continue
        }

        dropdownRow(
            title = stringResource(R.string.notification_action_style),
            options = NotificationActionButtonStyle.entries.map { buttonStyleLabel(it) },
            selectedIndex = slot.buttonStyle.ordinal,
            onSelect = { selected ->
                onWrite { current ->
                    current.withSlot(index) {
                        it.copy(buttonStyle = NotificationActionButtonStyle.entries[selected])
                    }
                }
            },
        )
        when (slot.buttonStyle) {
            NotificationActionButtonStyle.FILLED_CUSTOM -> {
                colorRow(
                    title = stringResource(R.string.notification_action_bg_color),
                    color = slot.backgroundColor,
                    onClick = {
                        onPickColor(NotificationColorTarget.ButtonBackground(index))
                    },
                    onReset = {
                        onWrite { current ->
                            current.withSlot(index) { it.copy(backgroundColor = null) }
                        }
                    },
                )
                colorRow(
                    title = stringResource(R.string.notification_action_text_color),
                    color = slot.textColor,
                    onClick = {
                        onPickColor(NotificationColorTarget.ButtonText(index))
                    },
                    onReset = {
                        onWrite { current ->
                            current.withSlot(index) { it.copy(textColor = null) }
                        }
                    },
                )
            }

            NotificationActionButtonStyle.TEXT_COLOR -> colorRow(
                title = stringResource(R.string.notification_action_text_color),
                color = slot.textColor,
                onClick = {
                    onPickColor(NotificationColorTarget.ButtonText(index))
                },
                onReset = {
                    onWrite { current ->
                        current.withSlot(index) { it.copy(textColor = null) }
                    }
                },
            )

            else -> Unit
        }

        row(
            title = stringResource(R.string.notification_action_icon),
            subtitle = if (slot.iconPath.isNullOrBlank()) {
                stringResource(R.string.notification_action_icon_default)
            } else {
                stringResource(R.string.notification_action_icon_custom)
            },
            onClick = { onPickIcon(NotificationIconTarget.Slot(index)) },
        )
        if (!slot.iconPath.isNullOrBlank()) {
            row(
                title = stringResource(R.string.notification_action_icon_reset),
                icon = LunoIcons.Refresh,
                onClick = {
                    onWrite { current -> current.withSlot(index) { it.copy(iconPath = null) } }
                },
            )
        }
        inputRow(
            label = stringResource(R.string.notification_action_title_template),
            value = slot.titleTemplate,
            onValueChange = { value ->
                onWrite { current -> current.withSlot(index) { it.copy(titleTemplate = value) } }
            },
            placeholder = stringResource(R.string.notification_action_title_template_placeholder),
            trailing = {
                PlaceholderMenuButton(placeholders + actionTitlePlaceholder) {
                    onRequestInsert(slotKey, it.templateToken)
                }
            },
            insertRequest = templateInsert?.takeIf { it.key == slotKey }?.token,
            onInsertRequestConsumed = onConsumeInsert,
        )
        if (slot.place == NotificationActionPlace.ROW) {
            dropdownRow(
                title = stringResource(R.string.notification_action_collapse),
                options = listOf(
                    stringResource(R.string.notification_action_collapse_follow),
                    stringResource(R.string.notification_action_collapse_on),
                    stringResource(R.string.notification_action_collapse_off),
                ),
                selectedIndex = when (slot.collapseOnClick) {
                    null -> 0
                    true -> 1
                    false -> 2
                },
                onSelect = { selected ->
                    onWrite { current ->
                        current.withSlot(index) {
                            it.copy(
                                collapseOnClick = when (selected) {
                                    0 -> null
                                    1 -> true
                                    else -> false
                                },
                            )
                        }
                    }
                },
            )
        }
    }
}

/**
 * 预设自带动作（关闭通知 / 收起岛），只渲染被槽位引用的那几项。
 *
 * 没有引用时整段不出现；只引用第 2 个就不渲染第 1 个。
 */
@Composable
internal fun LunoGroupScope.notificationPresetActionRows(
    style: NotificationStyle,
    onWrite: ((NotificationStyle) -> NotificationStyle) -> Unit,
    onPickIcon: (NotificationIconTarget) -> Unit,
) {
    val indexes = style.referencedPresetActionIndexes()
    if (indexes.isEmpty()) return
    val presetActions = style.presetActions()
    for (index in indexes) {
        val preset = presetActions[index]
        dropdownRow(
            title = stringResource(R.string.notification_preset_action_title, index + 1),
            options = PresetActionKind.entries.map { presetActionKindLabel(it) },
            selectedIndex = preset.kind.ordinal,
            onSelect = { selected ->
                onWrite { current ->
                    current.withPresetAction(index) {
                        it.copy(kind = PresetActionKind.entries[selected])
                    }
                }
            },
        )
        inputRow(
            label = stringResource(R.string.notification_preset_action_text),
            value = preset.title,
            onValueChange = { value ->
                onWrite { current -> current.withPresetAction(index) { it.copy(title = value) } }
            },
            placeholder = stringResource(R.string.notification_preset_action_text_placeholder),
        )
        row(
            title = stringResource(R.string.notification_preset_action_icon),
            subtitle = if (preset.iconPath.isNullOrBlank()) {
                stringResource(R.string.notification_action_icon_default)
            } else {
                stringResource(R.string.notification_action_icon_custom)
            },
            onClick = { onPickIcon(NotificationIconTarget.PresetAction(index)) },
        )
        if (!preset.iconPath.isNullOrBlank()) {
            row(
                title = stringResource(R.string.notification_action_icon_reset),
                icon = LunoIcons.Refresh,
                onClick = {
                    onWrite { current -> current.withPresetAction(index) { it.copy(iconPath = null) } }
                },
            )
        }
    }
}

/** 颜色行：未设 = 跟随自动；设了给一条重置。 */
@Composable
internal fun LunoGroupScope.colorRow(
    title: String,
    color: Int?,
    onClick: () -> Unit,
    onReset: () -> Unit,
) {
    row(
        title = title,
        subtitle = color?.let(::colorHex) ?: stringResource(R.string.notification_action_color_auto),
        onClick = onClick,
    )
    if (color != null) {
        row(
            title = stringResource(R.string.notification_action_color_reset),
            icon = LunoIcons.Refresh,
            onClick = onReset,
        )
    }
}

private fun colorHex(color: Int): String = String.format("#%06X", 0xFFFFFF and color)

/** 槽位来源的选项文案；按枚举穷尽映射，不依赖 ordinal 对齐。 */
@Composable
private fun sourceLabel(source: NotificationActionSource): String = stringResource(
    when (source) {
        NotificationActionSource.CALLER_FIRST -> R.string.notification_action_source_caller_first
        NotificationActionSource.CALLER_SECOND -> R.string.notification_action_source_caller_second
        NotificationActionSource.PRESET_FIRST -> R.string.notification_action_source_preset_first
        NotificationActionSource.PRESET_SECOND -> R.string.notification_action_source_preset_second
    },
)

/** 预设动作种类的选项文案。 */
@Composable
private fun presetActionKindLabel(kind: PresetActionKind): String = stringResource(
    when (kind) {
        PresetActionKind.DISMISS -> R.string.notification_preset_action_dismiss
        PresetActionKind.COLLAPSE -> R.string.notification_preset_action_collapse_island
    },
)

/** 按钮位置（整行 / 提示行标签）的选项文案。 */
@Composable
internal fun placeLabel(place: NotificationActionPlace): String = stringResource(
    when (place) {
        NotificationActionPlace.ROW -> R.string.notification_action_place_row
        NotificationActionPlace.HINT -> R.string.notification_action_place_hint_label
    },
)

/** 胶囊按钮样式的选项文案。 */
@Composable
internal fun buttonStyleLabel(style: NotificationActionButtonStyle): String = stringResource(
    when (style) {
        NotificationActionButtonStyle.PLAIN -> R.string.notification_action_style_plain
        NotificationActionButtonStyle.TEXT_COLOR -> R.string.notification_action_style_text_color
        NotificationActionButtonStyle.FILLED_SYSTEM -> R.string.notification_action_style_filled_system
        NotificationActionButtonStyle.FILLED_ACCENT -> R.string.notification_action_style_filled_accent
        NotificationActionButtonStyle.FILLED_CUSTOM -> R.string.notification_action_style_filled_custom
    },
)
