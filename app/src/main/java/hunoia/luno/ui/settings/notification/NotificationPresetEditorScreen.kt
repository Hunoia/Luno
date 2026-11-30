package hunoia.luno.ui.settings.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.actions.library.IconPickerSheet
import hunoia.luno.config.model.IslandCardIcon
import hunoia.luno.config.model.IslandProgressMode
import hunoia.luno.config.model.IslandProgressStyle
import hunoia.luno.config.model.IslandTextSource
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationDisplaySettings
import hunoia.luno.config.model.NotificationIslandStyle
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.NotificationStyle
import hunoia.luno.core.AppContext
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.reminder.habit.HabitReminderNotifier
import hunoia.luno.ui.component.IconRasterizer
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.component.feedback.LunoLinearProgress
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.toArgb
import hunoia.luno.ui.icon.IconPacks
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.NotificationPreviewAccentDotSize
import hunoia.luno.ui.theme.NotificationPreviewDividerGap
import hunoia.luno.ui.theme.NotificationPreviewIconGap
import hunoia.luno.ui.theme.NotificationPreviewPaddingHorizontal
import hunoia.luno.ui.theme.NotificationPreviewPaddingVertical
import hunoia.luno.ui.theme.NotificationPreviewTextGap
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通知预设编辑页 —— **样式的唯一编辑入口**。
 *
 * 预设是一份完整样式（模式 / 岛 / 通道 / 图标 / 模板 / 胶囊 / 强调色），全局与各类型只引用它的 id。
 * 默认预设（[NotificationDisplaySettings.DEFAULT_PRESET_ID]）可编辑但不可删除；
 * 删除别的预设时，引用它的位置自动回退默认。本页还提供「另存为副本」与「试发」。
 */
@Composable
fun NotificationPresetEditorScreen(
    presetId: String,
    onBack: () -> Unit,
    onOpenPreset: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val display = advanced.notificationDisplay
    val preset = display.preset(presetId) ?: display.effectivePreset(presetId)
    val style = preset.style
    val copyName = stringResource(R.string.notification_preset_copy_name, preset.name)
    var showIconPicker by remember { mutableStateOf(false) }
    var showAccentPicker by remember { mutableStateOf(false) }
    var nameDraft by remember(preset.id) { mutableStateOf(preset.name) }

    fun write(transform: (NotificationStyle) -> NotificationStyle) {
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(
                    notificationDisplay = current.notificationDisplay.updatePresetStyle(preset.id, transform),
                )
            }
        }
    }

    fun rename(name: String) {
        nameDraft = name
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(notificationDisplay = current.notificationDisplay.renamePreset(preset.id, name))
            }
        }
    }

    // 另存为副本：完整复制样式，已有引用不动；复制完直接进副本继续改。
    fun duplicate() {
        val id = "p${System.currentTimeMillis()}"
        val name = copyName
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(
                    notificationDisplay = current.notificationDisplay.duplicatePreset(preset.id, id, name),
                )
            }
            onOpenPreset(id)
        }
    }

    // 试发：走真实发布链路，用当前预设的完整样式；岛 / 胶囊要先切桌面才浮出。
    fun sendTrial() {
        val app = context.applicationContext
        val away = style.mode != NotificationMode.STANDARD
        if (away) goHome(context)
        AppContext.applicationScope?.launch {
            if (away) delay(TEST_AWAY_DELAY_MS)
            HabitReminderNotifier.showTest(app, style = style)
        }
    }

    val usage = mutableListOf<String>()
    if (display.globalPresetId == preset.id) usage += stringResource(R.string.notification_preset_usage_global)
    NotificationKind.entries.forEach { kind ->
        if (display.kindPresetIds[kind] == preset.id) usage += notificationKindLabel(kind)
    }
    if (display.toastPresetId == preset.id) usage += stringResource(R.string.notification_preset_usage_toast)

    fun pickIcon(key: String?) {
        val previousPath = style.iconPath
        if (key == null) {
            write { it.copy(icon = null, iconPath = null) }
            NotificationIconFiles.delete(previousPath)
            return
        }
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bitmap = IconPalette.byKey(key)
                    ?.let { IconRasterizer.vector(IconPacks.current(it)) }
                    ?: IconRasterizer.text(key)
                NotificationIconFiles.save(context, bitmap, key)
            }
            write { it.copy(icon = key, iconPath = path) }
            if (previousPath != null && previousPath != path) NotificationIconFiles.delete(previousPath)
        }
    }

    LunoPage(
        title = stringResource(R.string.notification_preset_editor_title, nameDraft),
        onBack = onBack,
        dialogs = {
            if (showIconPicker) {
                IconPickerSheet(
                    onDismissRequest = { showIconPicker = false },
                    onPick = { key ->
                        showIconPicker = false
                        pickIcon(key)
                    },
                    currentKey = style.icon,
                    defaultIcon = LunoIcons.Mark,
                )
            }
            if (showAccentPicker) {
                ColorPickerBottomSheet(
                    onDismissRequest = { showAccentPicker = false },
                    initialSelection = ColorSelection.Custom(
                        style.accentColor?.let { Color(it) } ?: scheme.primary,
                    ),
                    onColorSelected = { selection ->
                        val argb = selection.toArgb(scheme)
                        showAccentPicker = false
                        write { it.copy(accentColor = argb) }
                    },
                )
            }
        },
    ) {
        list {
            section(title = stringResource(R.string.notification_preset_name)) {
                item { shape ->
                    LunoCardInput(
                        value = nameDraft,
                        onValueChange = { rename(it) },
                        label = stringResource(R.string.notification_preset_name),
                        placeholder = stringResource(R.string.notification_preset_name_placeholder),
                        singleLine = true,
                        shape = shape,
                    )
                }
                row(
                    title = stringResource(R.string.notification_preset_usage),
                    subtitle = if (usage.isEmpty()) {
                        stringResource(R.string.notification_preset_usage_none)
                    } else {
                        stringResource(
                            R.string.notification_preset_usage_value,
                            usage.size,
                            usage.joinToString(" · "),
                        )
                    },
                )
                row(
                    title = stringResource(R.string.notification_preset_copy),
                    subtitle = stringResource(R.string.notification_preset_copy_hint),
                    icon = LunoIcons.ContentCopy,
                    onClick = { duplicate() },
                )
                if (preset.id != NotificationDisplaySettings.DEFAULT_PRESET_ID) {
                    row(
                        title = stringResource(R.string.notification_preset_delete),
                        subtitle = stringResource(R.string.notification_preset_delete_hint),
                        icon = LunoIcons.Delete,
                        onClick = {
                            scope.launch {
                                TuneConfig.updateAdvanced { current ->
                                    current.copy(
                                        notificationDisplay = current.notificationDisplay.deletePreset(preset.id),
                                    )
                                }
                            }
                            onBack()
                        },
                    )
                }
            }
            section(
                title = stringResource(R.string.notification_preset_preview),
                subtitle = stringResource(R.string.notification_preset_preview_hint),
            ) {
                item { shape -> PresetPreviewCard(style = style, shape = shape) }
            }
            section(title = stringResource(R.string.notification_display_mode_group)) {
                dropdownRow(
                    title = stringResource(R.string.notification_display_mode_row),
                    subtitle = stringResource(R.string.notification_display_mode_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_mode_standard),
                        stringResource(R.string.notification_display_mode_live),
                        stringResource(R.string.notification_display_mode_island),
                    ),
                    selectedIndex = style.mode.ordinal,
                    onSelect = { index -> write { it.copy(mode = NotificationMode.entries[index]) } },
                )
            }
            section(title = stringResource(R.string.notification_display_island_group)) {
                switchRow(
                    title = stringResource(R.string.notification_display_island_auto_expand),
                    subtitle = stringResource(R.string.notification_display_island_auto_expand_hint),
                    checked = style.island.autoExpand,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(autoExpand = checked)) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_expand_seconds),
                    subtitle = stringResource(R.string.notification_display_island_expand_seconds_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_island_expand_3s),
                        stringResource(R.string.notification_display_island_expand_5s),
                        stringResource(R.string.notification_display_island_expand_10s),
                    ),
                    selectedIndex = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS
                        .indexOf(style.island.expandSeconds).coerceAtLeast(0),
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(
                                    expandSeconds = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS[index],
                                ),
                            )
                        }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_disconnect),
                    subtitle = stringResource(R.string.notification_display_island_disconnect_hint),
                    options = NotificationIslandStyle.DISCONNECT_MS_OPTIONS.map {
                        stringResource(R.string.notification_display_island_disconnect_value, it)
                    },
                    selectedIndex = NotificationIslandStyle.DISCONNECT_MS_OPTIONS
                        .indexOf(style.island.disconnectMs).coerceAtLeast(0),
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(
                                    disconnectMs = NotificationIslandStyle.DISCONNECT_MS_OPTIONS[index],
                                ),
                            )
                        }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_outer_glow),
                    subtitle = stringResource(R.string.notification_display_island_outer_glow_hint),
                    checked = style.island.outerGlow,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(outerGlow = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_keep_shade),
                    subtitle = stringResource(R.string.notification_display_island_keep_shade_hint),
                    checked = style.island.keepShadeNotification,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(keepShadeNotification = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_drag_share),
                    subtitle = stringResource(R.string.notification_display_island_drag_share_hint),
                    checked = style.island.dragShare,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(dragShare = checked)) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_timeout),
                    subtitle = stringResource(R.string.notification_display_island_timeout_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_island_timeout_none),
                        stringResource(R.string.notification_display_island_timeout_5m),
                        stringResource(R.string.notification_display_island_timeout_30m),
                        stringResource(R.string.notification_display_island_timeout_1h),
                    ),
                    selectedIndex = NotificationIslandStyle.TIMEOUT_SECONDS_OPTIONS
                        .indexOf(style.island.timeoutSeconds).coerceAtLeast(0),
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(
                                    timeoutSeconds = NotificationIslandStyle.TIMEOUT_SECONDS_OPTIONS[index],
                                ),
                            )
                        }
                    },
                )
            }
            section(
                title = stringResource(R.string.island_layout_group),
                subtitle = stringResource(R.string.island_layout_group_hint),
            ) {
                islandLayoutRows(
                    layout = style.island.layout,
                    onLayoutChange = { layout ->
                        write { it.copy(island = it.island.copy(layout = layout)) }
                    },
                )
            }
            section(
                title = stringResource(R.string.island_card_group),
                subtitle = stringResource(R.string.island_card_group_hint),
            ) {
                islandCardRows(
                    card = style.island.card,
                    enabled = true,
                    onCardChange = { card ->
                        write { it.copy(island = it.island.copy(card = card)) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_island_progress),
                    subtitle = stringResource(R.string.notification_island_progress_hint),
                    options = listOf(
                        stringResource(R.string.notification_island_progress_follow),
                        stringResource(R.string.notification_island_progress_fixed),
                        stringResource(R.string.notification_island_progress_off),
                    ),
                    selectedIndex = style.island.progress.mode.ordinal,
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(progress = it.island.progress.copy(mode = IslandProgressMode.entries[index])),
                            )
                        }
                    },
                )
                if (style.island.progress.mode == IslandProgressMode.FIXED) {
                    dropdownRow(
                        title = stringResource(R.string.notification_island_progress_percent),
                        options = IslandProgressStyle.FIXED_PERCENT_OPTIONS.map {
                            stringResource(R.string.notification_island_progress_percent_value, it)
                        },
                        selectedIndex = IslandProgressStyle.FIXED_PERCENT_OPTIONS
                            .indexOf(style.island.progress.fixedPercent).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(
                                    island = it.island.copy(
                                        progress = it.island.progress.copy(
                                            fixedPercent = IslandProgressStyle.FIXED_PERCENT_OPTIONS[index],
                                        ),
                                    ),
                                )
                            }
                        },
                    )
                }
            }
            section(
                title = stringResource(R.string.notification_style_channel_group),
                subtitle = stringResource(R.string.notification_style_channel_hint),
            ) {
                dropdownRow(
                    title = stringResource(R.string.notification_style_channel_importance),
                    options = listOf(
                        stringResource(R.string.notification_style_importance_default),
                        stringResource(R.string.notification_style_importance_high),
                        stringResource(R.string.notification_style_importance_normal),
                        stringResource(R.string.notification_style_importance_low),
                    ),
                    selectedIndex = when (style.channel.importance) {
                        null -> 0
                        NotificationChannelImportance.HIGH -> 1
                        NotificationChannelImportance.DEFAULT -> 2
                        NotificationChannelImportance.LOW -> 3
                    },
                    onSelect = { index ->
                        val importance = when (index) {
                            1 -> NotificationChannelImportance.HIGH
                            2 -> NotificationChannelImportance.DEFAULT
                            3 -> NotificationChannelImportance.LOW
                            else -> null
                        }
                        write { it.copy(channel = it.channel.copy(importance = importance)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_style_channel_sound),
                    checked = style.channel.sound != false,
                    onCheckedChange = { checked ->
                        write { it.copy(channel = it.channel.copy(sound = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_style_channel_vibration),
                    checked = style.channel.vibration != false,
                    onCheckedChange = { checked ->
                        write { it.copy(channel = it.channel.copy(vibration = checked)) }
                    },
                )
            }
            section(
                title = stringResource(R.string.notification_display_color_group),
                subtitle = stringResource(R.string.notification_island_accent_hint),
            ) {
                row(
                    title = stringResource(R.string.notification_island_accent),
                    subtitle = style.accentColor?.let {
                        stringResource(R.string.notification_island_accent_value, it)
                    } ?: stringResource(R.string.notification_island_accent_follow),
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(NotificationPreviewAccentDotSize)
                                .clip(CircleShape)
                                .background(
                                    style.accentColor?.let { Color(it) }
                                        ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                ),
                        )
                    },
                    onClick = { showAccentPicker = true },
                )
                if (style.accentColor != null) {
                    row(
                        title = stringResource(R.string.notification_island_accent_reset),
                        icon = LunoIcons.Refresh,
                        onClick = { write { it.copy(accentColor = null) } },
                    )
                }
            }
            section(title = stringResource(R.string.notification_style_icon_group)) {
                row(
                    title = stringResource(R.string.notification_style_icon_row),
                    subtitle = if (style.icon.isNullOrBlank()) {
                        stringResource(R.string.notification_style_icon_default)
                    } else {
                        stringResource(R.string.notification_style_icon_custom)
                    },
                    leading = {
                        val icon = style.icon?.let { IconPalette.byKey(it) }
                        when {
                            icon != null -> Icon(
                                imageVector = icon.vector,
                                contentDescription = null,
                                modifier = Modifier.size(RowIconSize),
                            )

                            !style.icon.isNullOrBlank() -> TextIconGlyph(
                                text = style.icon.orEmpty(),
                                size = RowIconSize,
                            )

                            else -> Icon(
                                imageVector = LunoIcons.Mark,
                                contentDescription = null,
                                modifier = Modifier.size(RowIconSize),
                            )
                        }
                    },
                    onClick = { showIconPicker = true },
                )
                if (!style.icon.isNullOrBlank()) {
                    row(
                        title = stringResource(R.string.notification_style_icon_reset),
                        icon = LunoIcons.Refresh,
                        onClick = { pickIcon(null) },
                    )
                }
            }
            section(
                title = stringResource(R.string.notification_style_template_group),
                subtitle = stringResource(R.string.notification_style_template_hint),
            ) {
                item { shape ->
                    LunoCardInput(
                        value = style.titleTemplate,
                        onValueChange = { value -> write { it.copy(titleTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_title),
                        placeholder = stringResource(R.string.notification_style_template_title_placeholder),
                        supportingText = stringResource(R.string.notification_style_placeholders),
                        singleLine = true,
                        shape = shape,
                    )
                }
                item { shape ->
                    LunoCardInput(
                        value = style.textTemplate,
                        onValueChange = { value -> write { it.copy(textTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_text),
                        placeholder = stringResource(R.string.notification_style_template_text_placeholder),
                        supportingText = stringResource(R.string.notification_style_placeholders),
                        singleLine = false,
                        minLines = 2,
                        shape = shape,
                    )
                }
                item { shape ->
                    LunoCardInput(
                        value = style.capsuleTemplate,
                        onValueChange = { value -> write { it.copy(capsuleTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_capsule),
                        placeholder = stringResource(R.string.notification_style_template_capsule_placeholder),
                        supportingText = stringResource(R.string.notification_style_placeholders),
                        singleLine = true,
                        shape = shape,
                    )
                }
                dropdownRow(
                    title = stringResource(R.string.notification_style_capsule_chars),
                    subtitle = stringResource(R.string.notification_style_capsule_chars_hint),
                    options = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.map {
                        if (it <= 0) {
                            stringResource(R.string.notification_style_capsule_chars_none)
                        } else {
                            stringResource(R.string.notification_style_capsule_chars_value, it)
                        }
                    },
                    selectedIndex = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS
                        .indexOf(style.capsuleMaxChars).coerceAtLeast(0),
                    onSelect = { index ->
                        write {
                            it.copy(capsuleMaxChars = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS[index])
                        }
                    },
                )
            }
            section(title = stringResource(R.string.notification_display_test_group)) {
                row(
                    title = stringResource(R.string.notification_preset_trial),
                    subtitle = stringResource(R.string.notification_preset_trial_hint),
                    icon = LunoIcons.NotificationsActive,
                    onClick = { sendTrial() },
                )
            }
        }
    }
}

/**
 * 预设预览卡：**示意**，实际由系统渲染（HyperOS 岛卡有自己的内边距、字号与截断）。
 * 只画模型里可控的部分：图标位置、主 / 副行、分割线、底部提示、进度条。
 */
@Composable
private fun PresetPreviewCard(style: NotificationStyle, shape: Shape) {
    val card = style.island.card
    val accent = style.accentColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val title = sampleText(card.titleSource)
    val subtitle = if (card.subtitleSource == IslandTextSource.NONE) {
        ""
    } else {
        sampleText(card.subtitleSource)
    }
    val progress = when (style.island.progress.mode) {
        IslandProgressMode.FOLLOW -> 0.6f
        IslandProgressMode.FIXED -> style.island.progress.fixedPercent / 100f
        IslandProgressMode.OFF -> null
    }
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NotificationPreviewPaddingHorizontal, vertical = NotificationPreviewPaddingVertical),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (card.icon == IslandCardIcon.LEFT) {
                    Icon(
                        imageVector = LunoIcons.Mark,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(RowIconSize),
                    )
                    Spacer(Modifier.width(NotificationPreviewIconGap))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (card.icon == IslandCardIcon.RIGHT) {
                    Spacer(Modifier.width(NotificationPreviewIconGap))
                    Icon(
                        imageVector = LunoIcons.Mark,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(RowIconSize),
                    )
                }
            }
            if (card.divider) {
                HorizontalDivider(Modifier.padding(vertical = NotificationPreviewDividerGap))
            }
            if (card.hint.isNotBlank()) {
                Text(
                    text = card.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = NotificationPreviewTextGap),
                )
            }
            if (progress != null) {
                LunoLinearProgress(
                    progress = { progress },
                    color = accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = NotificationPreviewDividerGap),
                )
            }
        }
    }
}

@Composable
private fun sampleText(source: IslandTextSource): String = when (source) {
    IslandTextSource.CAPSULE -> stringResource(R.string.notification_preset_preview_sample_capsule)
    IslandTextSource.TITLE -> stringResource(R.string.notification_preset_preview_sample_title)
    IslandTextSource.TEXT -> stringResource(R.string.notification_preset_preview_sample_text)
    IslandTextSource.NONE -> ""
}
