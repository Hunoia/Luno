package hunoia.luno.settings.notification

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.actions.library.IconPickerSheet
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandProgressStyle
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.IslandSmallArea
import hunoia.luno.config.model.notification.NotificationAggregationStyle
import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.NotificationIslandStyle
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationPreset
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.records.reminder.entry.EntryReminderNotifier
import hunoia.luno.settings.R
import hunoia.luno.ui.component.IconRasterizer
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditDraft
import hunoia.luno.ui.component.page.rememberEditPageGuard
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.toArgb
import hunoia.luno.ui.icon.IconPacks
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.NotificationPreviewAccentDotSize
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 试发 / 切桌面后等通知投递的间隔：等桌面切换动画完成，岛才会浮出。
 *
 * 首帧浮出判定发生在**投递瞬间**——应用在前台时 SystemUI 连胶囊都不给（2026-12 真机验证），
 * 且投递时桌面切换必须已结束；1s 足够 HOME 动画（约 300-500ms）完成。
 */
internal const val TEST_AWAY_DELAY_MS = 1000L

private val NotificationPresetDraftSaver = Saver<NotificationPreset, Any>(
    save = { JsonSerializer.encodeToString(it) },
    restore = { raw ->
        runCatching {
            JsonSerializer.decodeFromString<NotificationPreset>(raw as String)
        }.getOrNull()
    },
)

/**
 * 试发前回桌面。
 *
 * 直接发 HOME intent 切走前台；应用在前台时 SystemUI 不建岛，回桌面后岛才浮出。
 * 必须在主线程 + activity context 调用（后台线程发 startActivity 会被系统拒）。
 */
internal fun goHome(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * 通知预设编辑页 —— **样式的唯一编辑入口**。
 *
 * 预设是一份完整样式（模式 / 岛 / 图标 / 模板 / 胶囊 / 超时 / 进度移除 / 强调色），
 * 全局、各类型（含 Toast）与识别规则只引用它的 id。默认预设可编辑但不可删除；删除别的
 * 预设时，全局 / 类型引用回退默认，识别规则引用回退跟随类型。页面按 [NotificationStyle.mode] 裁剪：
 * 标准不显示胶囊 / 岛，实时只显示胶囊，超级岛才显示完整岛配置。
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
    val action by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val display = advanced.notificationDisplay
    val preset = display.preset(presetId) ?: display.effectivePreset(presetId)
    val draftState = rememberEditDraft(
        presetId,
        saver = NotificationPresetDraftSaver,
    ) { preset }
    val draft = draftState.draft
    val style = draft.style
    val rulesUsingPreset = action.recognition.rules.filter { rule ->
        (rule.output as? RecognitionOutput.Notify)?.spec?.presetId == preset.id
    }
    // 通道行为按类型创建；从预设反推一个「最可能的类型」给深链 / 重建通道用。
    val presetKindHint = remember(preset.id) {
        display.kindsReferencing(preset.id).firstOrNull() ?: NotificationKind.REMINDER
    }
    val referencedKinds = display.kindsReferencing(preset.id) +
        if (rulesUsingPreset.isNotEmpty()) setOf(NotificationKind.RECOGNITION) else emptySet()
    val placeholderKinds = referencedKinds.ifEmpty { NotificationKind.entries.toSet() }
    val placeholders = placeholderKinds
        .flatMap(::notificationPlaceholders)
        .distinctBy { it.token }
    val copyName = stringResource(R.string.notification_preset_copy_name, draft.name)
    val menuState = rememberLunoMenuState()
    var showIconPicker by remember { mutableStateOf(false) }
    var showAccentPicker by remember { mutableStateOf(false) }
    var showShadeColorPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var titleInsert by remember(preset.id) { mutableStateOf<String?>(null) }
    var textInsert by remember(preset.id) { mutableStateOf<String?>(null) }
    var capsuleInsert by remember(preset.id) { mutableStateOf<String?>(null) }
    var buttonIconTarget by remember { mutableStateOf<NotificationButtonIcon?>(null) }
    var buttonColorTarget by remember { mutableStateOf<NotificationButtonColor?>(null) }
    var cardColorTarget by remember { mutableStateOf<NotificationCardColor?>(null) }
    var previewField by remember { mutableStateOf<IslandPreviewField?>(null) }
    var previewCollapsed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var pendingIconPaths by remember { mutableStateOf(setOf<String>()) }
    val editGuard = rememberEditPageGuard(
        dirty = draftState.dirty,
        enabled = !saving,
        onBack = onBack,
        onDiscard = {
            val orphaned = pendingIconPaths - draftState.initial.style.iconPaths()
            pendingIconPaths = emptySet()
            if (orphaned.isEmpty()) {
                onBack()
            } else {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        orphaned.forEach { NotificationIconFiles.delete(it) }
                    }
                    onBack()
                }
            }
        },
    )

    fun write(transform: (NotificationStyle) -> NotificationStyle) {
        if (!saving) draftState.update { it.copy(style = transform(it.style)) }
    }

    fun rename(name: String) {
        if (!saving) draftState.update { it.copy(name = name) }
    }

    // 另存为副本：完整复制当前草稿样式，已有引用不动；复制完直接进副本继续改。
    fun duplicate() {
        if (saving) return
        saving = true
        val id = "p${System.currentTimeMillis()}"
        val name = copyName
        val source = draft.copy(name = draft.name.trim().ifEmpty { draftState.initial.name })
        scope.launch {
            try {
                TuneConfig.updateAdvanced { current ->
                    val display = current.notificationDisplay
                    val withSource = display.copy(
                        presets = display.presets.map {
                            if (it.id == presetId) source else it
                        },
                    )
                    current.copy(
                        notificationDisplay = withSource.duplicatePreset(presetId, id, name),
                    )
                }
                onOpenPreset(id)
            } finally {
                saving = false
            }
        }
    }

    // 试发：走真实发布链路，用当前草稿预设的完整样式；岛 / 胶囊要先切桌面才浮出。
    fun sendTrial() {
        val app = context.applicationContext
        val away = style.mode != NotificationMode.STANDARD
        if (away) goHome(context)
        AppContext.applicationScope?.launch {
            if (away) delay(TEST_AWAY_DELAY_MS)
            EntryReminderNotifier.showTest(app, style = style)
        }
    }

    fun save() {
        if (saving) return
        val current = draftState.draft
        val target = current.copy(name = current.name.trim().ifEmpty { draftState.initial.name })
        if (target == draftState.initial) {
            onBack()
            return
        }
        saving = true
        scope.launch {
            try {
                TuneConfig.updateAdvanced { currentSettings ->
                    val display = currentSettings.notificationDisplay
                    val presets = if (display.preset(presetId) != null) {
                        display.presets.map { if (it.id == presetId) target else it }
                    } else {
                        display.presets + target
                    }
                    currentSettings.copy(notificationDisplay = display.copy(presets = presets))
                }
                val orphaned =
                    (draftState.initial.style.iconPaths() + pendingIconPaths) - target.style.iconPaths()
                if (orphaned.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        orphaned.forEach { NotificationIconFiles.delete(it) }
                    }
                }
                draftState.set(target)
                draftState.commit()
                onBack()
            } finally {
                saving = false
            }
        }
    }

    fun delete() {
        if (saving) return
        saving = true
        scope.launch {
            try {
                TuneConfig.updateAdvanced { current ->
                    current.copy(
                        notificationDisplay = current.notificationDisplay.deletePreset(preset.id),
                    )
                }
                // 规则引用跨域存在 ActionSettings 里：删预设时一起清成「跟随识别类型」，
                // 否则规则会留下悬空 id（读时虽能兜底，但使用数 / 删除确认都会失真）。
                TuneConfig.updateAction { current ->
                    val recognition = current.recognition
                    current.copy(
                        recognition = recognition.copy(
                            rules = recognition.rules.map { rule ->
                                val output = rule.output
                                if (output is RecognitionOutput.Notify && output.spec.presetId == preset.id) {
                                    rule.copy(output = RecognitionOutput.Notify(output.spec.copy(presetId = null)))
                                } else {
                                    rule
                                }
                            },
                        ),
                    )
                }
                val orphaned = pendingIconPaths - draftState.initial.style.iconPaths()
                pendingIconPaths = emptySet()
                if (orphaned.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        orphaned.forEach { NotificationIconFiles.delete(it) }
                    }
                }
                onBack()
            } finally {
                saving = false
            }
        }
    }

    val usage = mutableListOf<String>()
    if (display.globalPresetId == preset.id) usage += stringResource(R.string.notification_preset_usage_global)
    NotificationKind.entries.forEach { kind ->
        if (display.kindPresetIds[kind] == preset.id) usage += notificationKindLabel(kind)
    }
    rulesUsingPreset.forEach { rule ->
        usage += stringResource(
            R.string.notification_preset_usage_rule,
            rule.name.ifBlank { rule.id },
        )
    }

    fun pickIcon(key: String?) {
        if (key == null) {
            write { it.copy(icon = null, iconPath = null) }
            return
        }
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bitmap = IconPalette.byKey(key)
                    ?.let { IconRasterizer.vector(IconPacks.current(it)) }
                    ?: IconRasterizer.text(key)
                NotificationIconFiles.save(context, bitmap, key)
            }
            if (path != null) pendingIconPaths = pendingIconPaths + path
            write { it.copy(icon = key, iconPath = path) }
        }
    }

    /** 按钮图标：和预设图标同一套落盘流程，只是写进槽位 / 预设动作。 */
    fun pickButtonIcon(key: String, target: NotificationButtonIcon) {
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bitmap = IconPalette.byKey(key)
                    ?.let { IconRasterizer.vector(IconPacks.current(it)) }
                    ?: IconRasterizer.text(key)
                NotificationIconFiles.save(context, bitmap, key)
            }
            if (path != null) pendingIconPaths = pendingIconPaths + path
            when (target) {
                is NotificationButtonIcon.Slot ->
                    write { it.withSlot(target.index) { slot -> slot.copy(iconPath = path) } }

                is NotificationButtonIcon.PresetAction ->
                    write { it.withPresetAction(target.index) { preset -> preset.copy(iconPath = path) } }
            }
        }
    }

    LunoPage(
        title = stringResource(R.string.notification_preset_editor_title, draft.name),
        onBack = editGuard.guardedBack,
        actions = {
            LunoMenuButton(state = menuState) {
                Icon(
                    imageVector = LunoIcons.MoreVert.vector,
                    contentDescription = stringResource(R.string.notification_preset_more),
                )
            }
            LunoDropdownMenu(state = menuState) {
                LunoDropdownMenuItem(
                    text = stringResource(R.string.notification_preset_copy),
                    leadingIcon = { Icon(LunoIcons.ContentCopy.vector, contentDescription = null) },
                    onClick = { duplicate() },
                )
                if (preset.id != NotificationDisplaySettings.DEFAULT_PRESET_ID &&
                    preset.id != NotificationDisplaySettings.PROMPT_PRESET_ID
                ) {
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.notification_preset_delete),
                        leadingIcon = { Icon(LunoIcons.Delete.vector, contentDescription = null) },
                        isError = true,
                        onClick = { if (!saving) showDeleteConfirm = true },
                    )
                }
            }
        },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { sendTrial() },
                    icon = LunoIcons.NotificationsActive,
                    contentDescription = stringResource(R.string.notification_preset_trial),
                )
                LunoActionBarItem(
                    onClick = ::save,
                    icon = LunoIcons.Save,
                    contentDescription = stringResource(hunoia.luno.design.R.string.save),
                    contentColor = MaterialTheme.colorScheme.primary,
                    enabled = !saving,
                )
            }
        },
        dialogs = {
            EditDiscardDialog(editGuard)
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
            val iconTarget = buttonIconTarget
            if (iconTarget != null) {
                IconPickerSheet(
                    onDismissRequest = { buttonIconTarget = null },
                    onPick = { key ->
                        buttonIconTarget = null
                        when {
                            key == null -> when (val target = iconTarget) {
                                is NotificationButtonIcon.Slot ->
                                    write { it.withSlot(target.index) { slot -> slot.copy(iconPath = null) } }

                                is NotificationButtonIcon.PresetAction ->
                                    write {
                                        it.withPresetAction(target.index) { preset ->
                                            preset.copy(iconPath = null)
                                        }
                                    }
                            }

                            else -> pickButtonIcon(key, iconTarget)
                        }
                    },
                    currentKey = null,
                    defaultIcon = LunoIcons.Mark,
                )
            }
            val colorTarget = buttonColorTarget
            if (colorTarget != null) {
                val slot = style.actionSlots()[colorTarget.index]
                val current = when (colorTarget) {
                    is NotificationButtonColor.Background -> slot.backgroundColor
                    is NotificationButtonColor.Text -> slot.textColor
                }
                ColorPickerBottomSheet(
                    onDismissRequest = { buttonColorTarget = null },
                    initialSelection = ColorSelection.Custom(
                        current?.let { Color(it) } ?: scheme.primary,
                    ),
                    onColorSelected = { selection ->
                        val argb = selection.toArgb(scheme)
                        buttonColorTarget = null
                        when (colorTarget) {
                            is NotificationButtonColor.Background ->
                                write {
                                    it.withSlot(colorTarget.index) { slot ->
                                        slot.copy(backgroundColor = argb)
                                    }
                                }

                            is NotificationButtonColor.Text ->
                                write {
                                    it.withSlot(colorTarget.index) { slot ->
                                        slot.copy(textColor = argb)
                                    }
                                }
                        }
                    },
                )
            }
            val cardColor = cardColorTarget
            if (cardColor != null) {
                val card = style.island.card
                ColorPickerBottomSheet(
                    onDismissRequest = { cardColorTarget = null },
                    initialSelection = ColorSelection.Custom(
                        (
                            when (cardColor) {
                                NotificationCardColor.Title -> card.titleColor
                                NotificationCardColor.Content -> card.contentColor
                            }
                            )?.let { Color(it) } ?: scheme.primary,
                    ),
                    onColorSelected = { selection ->
                        val argb = selection.toArgb(scheme)
                        cardColorTarget = null
                        write {
                            it.copy(
                                island = it.island.copy(
                                    card = when (cardColor) {
                                        NotificationCardColor.Title -> it.island.card.copy(titleColor = argb)
                                        NotificationCardColor.Content -> it.island.card.copy(contentColor = argb)
                                    },
                                ),
                            )
                        }
                    },
                )
            }
            if (showShadeColorPicker) {
                ColorPickerBottomSheet(
                    onDismissRequest = { showShadeColorPicker = false },
                    initialSelection = ColorSelection.Custom(
                        style.shade.color?.let { Color(it) } ?: scheme.primary,
                    ),
                    onColorSelected = { selection ->
                        val argb = selection.toArgb(scheme)
                        showShadeColorPicker = false
                        write { it.copy(shade = it.shade.copy(color = argb)) }
                    },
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
            if (showDeleteConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.notification_preset_delete_confirm_title, draft.name),
                    text = stringResource(R.string.notification_preset_delete_hint),
                    destructive = true,
                    onDismissRequest = { showDeleteConfirm = false },
                    onConfirm = {
                        showDeleteConfirm = false
                        delete()
                    },
                )
            }
        },
    ) {
        list {
            section(title = stringResource(R.string.notification_preset_name)) {
                inputRow(
                    label = stringResource(R.string.notification_preset_name_label),
                    value = draft.name,
                    onValueChange = { rename(it) },
                    placeholder = stringResource(R.string.notification_preset_name_placeholder),
                )
                row(
                    title = stringResource(R.string.notification_preset_usage),
                    subtitle = if (usage.isEmpty()) {
                        stringResource(R.string.notification_preset_usage_none)
                    } else {
                        pluralStringResource(R.plurals.notification_preset_usage_value, usage.size, usage.size, usage.joinToString(" · "))
                    },
                )
            }
            section(
                title = stringResource(R.string.notification_display_mode_group),
                subtitle = stringResource(R.string.notification_display_mode_hint),
            ) {
                dropdownRow(
                    title = stringResource(R.string.notification_display_mode_row),
                    subtitle = stringResource(R.string.notification_display_mode_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_mode_standard),
                        stringResource(R.string.notification_display_mode_live),
                        stringResource(R.string.notification_display_mode_island),
                        stringResource(R.string.notification_display_mode_toast),
                    ),
                    selectedIndex = style.mode.ordinal,
                    onSelect = { index -> write { it.copy(mode = NotificationMode.entries[index]) } },
                )
                if (style.usesToast) {
                    dropdownRow(
                        title = stringResource(R.string.notification_toast_seconds),
                        subtitle = stringResource(R.string.notification_toast_seconds_hint),
                        options = NotificationStyle.TOAST_SECONDS_OPTIONS.map {
                            stringResource(R.string.notification_toast_seconds_value, it)
                        },
                        selectedIndex = NotificationStyle.TOAST_SECONDS_OPTIONS
                            .indexOf(style.toastSeconds).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(toastSeconds = NotificationStyle.TOAST_SECONDS_OPTIONS[index])
                            }
                        },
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
                val noPlaceholdersNote = if (placeholders.isEmpty()) {
                    stringResource(R.string.notification_style_template_no_placeholders)
                } else {
                    ""
                }
                item { shape ->
                    LunoCardInput(
                        value = style.titleTemplate,
                        onValueChange = { value -> write { it.copy(titleTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_title),
                        placeholder = stringResource(R.string.notification_style_template_title_placeholder),
                        supportingText = noPlaceholdersNote,
                        singleLine = true,
                        shape = shape,
                        trailing = {
                            PlaceholderMenuButton(placeholders) {
                                titleInsert = it.templateToken
                            }
                        },
                        insertRequest = titleInsert,
                        onInsertRequestConsumed = { titleInsert = null },
                    )
                }
                item { shape ->
                    LunoCardInput(
                        value = style.textTemplate,
                        onValueChange = { value -> write { it.copy(textTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_text),
                        placeholder = stringResource(R.string.notification_style_template_text_placeholder),
                        supportingText = noPlaceholdersNote,
                        singleLine = false,
                        minLines = 2,
                        shape = shape,
                        trailing = {
                            PlaceholderMenuButton(placeholders) {
                                textInsert = it.templateToken
                            }
                        },
                        insertRequest = textInsert,
                        onInsertRequestConsumed = { textInsert = null },
                    )
                }
                if (style.usesCapsule) {
                    item { shape ->
                        LunoCardInput(
                            value = style.capsuleTemplate,
                            onValueChange = { value -> write { it.copy(capsuleTemplate = value) } },
                            label = stringResource(R.string.notification_style_template_capsule),
                            placeholder = stringResource(R.string.notification_style_template_capsule_placeholder),
                            supportingText = noPlaceholdersNote,
                            singleLine = true,
                            shape = shape,
                            trailing = {
                                PlaceholderMenuButton(placeholders) {
                                    capsuleInsert = it.templateToken
                                }
                            },
                            insertRequest = capsuleInsert,
                            onInsertRequestConsumed = { capsuleInsert = null },
                        )
                    }
                    dropdownRow(
                        title = stringResource(R.string.notification_style_capsule_chars),
                        subtitle = stringResource(R.string.notification_style_capsule_chars_hint),
                        options = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.map { chars ->
                            when {
                                chars == null -> stringResource(R.string.notification_style_capsule_chars_default)
                                chars <= 0 -> stringResource(R.string.notification_style_capsule_chars_none)
                                else -> pluralStringResource(R.plurals.notification_style_capsule_chars_value, chars, chars)
                            }
                        },
                        selectedIndex = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS
                            .indexOf(style.capsuleMaxChars).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(
                                    capsuleMaxChars = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS[index],
                                )
                            }
                        },
                    )
                }
            }
            section(title = stringResource(R.string.notification_display_behavior_group)) {
                dropdownRow(
                    title = stringResource(R.string.notification_display_timeout),
                    subtitle = stringResource(R.string.notification_display_timeout_hint),
                    options = NotificationStyle.TIMEOUT_SECONDS_OPTIONS.map {
                        when (it) {
                            0 -> stringResource(R.string.notification_display_timeout_none)
                            300 -> stringResource(R.string.notification_display_timeout_5m)
                            1800 -> stringResource(R.string.notification_display_timeout_30m)
                            else -> stringResource(R.string.notification_display_timeout_1h)
                        }
                    },
                    selectedIndex = NotificationStyle.TIMEOUT_SECONDS_OPTIONS
                        .indexOf(style.timeoutSeconds).coerceAtLeast(0),
                    onSelect = { index ->
                        write { it.copy(timeoutSeconds = NotificationStyle.TIMEOUT_SECONDS_OPTIONS[index]) }
                    },
                )
                if (!style.usesToast) {
                    switchRow(
                        title = stringResource(R.string.notification_shade_large_icon),
                        subtitle = stringResource(R.string.notification_shade_large_icon_hint),
                        checked = style.shade.largeIcon,
                        onCheckedChange = { checked ->
                            write { it.copy(shade = it.shade.copy(largeIcon = checked)) }
                        },
                    )
                    row(
                        title = stringResource(R.string.notification_shade_color),
                        subtitle = style.shade.color?.let {
                            stringResource(R.string.notification_shade_color_value, it)
                        } ?: stringResource(R.string.notification_shade_color_follow),
                        onClick = { showShadeColorPicker = true },
                    )
                    if (style.shade.color != null) {
                        row(
                            title = stringResource(R.string.notification_shade_color_reset),
                            icon = LunoIcons.Refresh,
                            onClick = { write { it.copy(shade = it.shade.copy(color = null)) } },
                        )
                    }
                    switchRow(
                        title = stringResource(R.string.notification_shade_timestamp),
                        checked = style.shade.showTimestamp,
                        onCheckedChange = { checked ->
                            write { it.copy(shade = it.shade.copy(showTimestamp = checked)) }
                        },
                    )
                    dropdownRow(
                        title = stringResource(R.string.notification_shade_visibility),
                        subtitle = stringResource(R.string.notification_shade_visibility_hint),
                        options = listOf(
                            stringResource(R.string.notification_shade_follow),
                            stringResource(R.string.notification_shade_visibility_public),
                            stringResource(R.string.notification_shade_visibility_private),
                            stringResource(R.string.notification_shade_visibility_secret),
                        ),
                        selectedIndex = when (style.shade.visibility) {
                            null -> 0
                            hunoia.luno.core.domain.NotificationVisibility.PUBLIC -> 1
                            hunoia.luno.core.domain.NotificationVisibility.PRIVATE -> 2
                            hunoia.luno.core.domain.NotificationVisibility.SECRET -> 3
                        },
                        onSelect = { index ->
                            write {
                                it.copy(
                                    shade = it.shade.copy(
                                        visibility = when (index) {
                                            1 -> hunoia.luno.core.domain.NotificationVisibility.PUBLIC
                                            2 -> hunoia.luno.core.domain.NotificationVisibility.PRIVATE
                                            3 -> hunoia.luno.core.domain.NotificationVisibility.SECRET
                                            else -> null
                                        },
                                    ),
                                )
                            }
                        },
                    )
                    dropdownRow(
                        title = stringResource(R.string.notification_shade_category),
                        subtitle = stringResource(R.string.notification_shade_category_hint),
                        options = listOf(
                            stringResource(R.string.notification_shade_follow),
                            stringResource(R.string.notification_shade_category_reminder),
                            stringResource(R.string.notification_shade_category_error),
                            stringResource(R.string.notification_shade_category_status),
                            stringResource(R.string.notification_shade_category_progress),
                            stringResource(R.string.notification_shade_category_service),
                            stringResource(R.string.notification_shade_category_message),
                        ),
                        selectedIndex = when (style.shade.category) {
                            null -> 0
                            hunoia.luno.core.domain.NotificationCategory.REMINDER -> 1
                            hunoia.luno.core.domain.NotificationCategory.ERROR -> 2
                            hunoia.luno.core.domain.NotificationCategory.STATUS -> 3
                            hunoia.luno.core.domain.NotificationCategory.PROGRESS -> 4
                            hunoia.luno.core.domain.NotificationCategory.SERVICE -> 5
                            hunoia.luno.core.domain.NotificationCategory.MESSAGE -> 6
                        },
                        onSelect = { index ->
                            write {
                                it.copy(
                                    shade = it.shade.copy(
                                        category = when (index) {
                                            1 -> hunoia.luno.core.domain.NotificationCategory.REMINDER
                                            2 -> hunoia.luno.core.domain.NotificationCategory.ERROR
                                            3 -> hunoia.luno.core.domain.NotificationCategory.STATUS
                                            4 -> hunoia.luno.core.domain.NotificationCategory.PROGRESS
                                            5 -> hunoia.luno.core.domain.NotificationCategory.SERVICE
                                            6 -> hunoia.luno.core.domain.NotificationCategory.MESSAGE
                                            else -> null
                                        },
                                    ),
                                )
                            }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.notification_shade_open_on_click),
                        subtitle = stringResource(R.string.notification_shade_open_on_click_hint),
                        checked = style.shade.openOnClick,
                        onCheckedChange = { checked ->
                            write { it.copy(shade = it.shade.copy(openOnClick = checked)) }
                        },
                    )
                    triStateSilentRow(style = style, onWrite = ::write)
                    switchRow(
                        title = stringResource(R.string.notification_shade_alert_once),
                        subtitle = stringResource(R.string.notification_shade_alert_once_hint),
                        checked = style.shade.alertOnce,
                        onCheckedChange = { checked ->
                            write { it.copy(shade = it.shade.copy(alertOnce = checked)) }
                        },
                    )
                }
            }
            // 进度类通知的收尾节奏跟着预设走（原来是通知设置根页的全局单列设置）。
            if (!style.usesToast) {
                section(title = stringResource(R.string.notification_display_progress_group)) {
                    dropdownRow(
                        title = stringResource(R.string.notification_display_progress_dismiss),
                        subtitle = stringResource(R.string.notification_display_progress_dismiss_hint),
                        options = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS.map {
                            if (it == 0) {
                                stringResource(R.string.notification_display_progress_dismiss_none)
                            } else {
                                stringResource(R.string.notification_display_progress_dismiss_value, it)
                            }
                        },
                        selectedIndex = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS
                            .indexOf(style.progressDismissSeconds).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(
                                    progressDismissSeconds =
                                    NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS[index],
                                )
                            }
                        },
                    )
                }
            }
            if (style.mode == NotificationMode.LIVE) {
                section(
                    title = stringResource(R.string.notification_live_group),
                    subtitle = stringResource(R.string.notification_live_group_hint),
                ) {
                    item { shape ->
                        LunoCardInput(
                            value = style.live.shortCriticalTextTemplate,
                            onValueChange = { value ->
                                write { it.copy(live = it.live.copy(shortCriticalTextTemplate = value)) }
                            },
                            label = stringResource(R.string.notification_live_critical_text),
                            supportingText = stringResource(R.string.notification_live_critical_text_hint),
                            singleLine = true,
                            shape = shape,
                        )
                    }
                    switchRow(
                        title = stringResource(R.string.notification_live_chronometer),
                        subtitle = stringResource(R.string.notification_live_chronometer_hint),
                        checked = style.live.chronometer,
                        onCheckedChange = { checked ->
                            write { it.copy(live = it.live.copy(chronometer = checked)) }
                        },
                    )
                    if (style.live.chronometer) {
                        switchRow(
                            title = stringResource(R.string.notification_live_countdown),
                            subtitle = stringResource(R.string.notification_live_countdown_hint),
                            checked = style.live.countDown,
                            onCheckedChange = { checked ->
                                write { it.copy(live = it.live.copy(countDown = checked)) }
                            },
                        )
                    }
                }
            }
            if (!style.usesToast) {
                section(
                    title = stringResource(R.string.notification_actions_group),
                    subtitle = stringResource(R.string.notification_actions_group_hint),
                ) {
                    notificationActionSlotRows(
                        style = style,
                        onWrite = ::write,
                        onPickIcon = { buttonIconTarget = it },
                        onPickColor = { buttonColorTarget = it },
                    )
                    switchRow(
                        title = stringResource(R.string.notification_actions_collapse_default),
                        subtitle = stringResource(R.string.notification_actions_collapse_default_hint),
                        checked = style.actions.defaultCollapseOnClick,
                        onCheckedChange = { checked ->
                            write { it.copy(actions = it.actions.copy(defaultCollapseOnClick = checked)) }
                        },
                    )
                }
                if (style.referencedPresetActionIndexes().isNotEmpty()) {
                    section(
                        title = stringResource(R.string.notification_preset_actions_group),
                        subtitle = stringResource(R.string.notification_preset_actions_group_hint),
                    ) {
                        notificationPresetActionRows(
                            style = style,
                            onWrite = ::write,
                            onPickIcon = { buttonIconTarget = it },
                        )
                    }
                }
            }
            if (!style.usesToast) {
                section(
                    title = stringResource(R.string.notification_aggregation_group),
                    subtitle = stringResource(R.string.notification_aggregation_group_hint),
                ) {
                    dropdownRow(
                        title = stringResource(R.string.notification_aggregation_from),
                        subtitle = stringResource(R.string.notification_aggregation_from_hint),
                        options = NotificationAggregationStyle.FROM_OPTIONS.map {
                            if (it == 0) {
                                stringResource(R.string.notification_aggregation_off)
                            } else {
                                pluralStringResource(R.plurals.notification_aggregation_from_value, it, it)
                            }
                        },
                        selectedIndex = NotificationAggregationStyle.FROM_OPTIONS
                            .indexOf(style.aggregation.from).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(
                                    aggregation = it.aggregation.copy(
                                        from = NotificationAggregationStyle.FROM_OPTIONS[index],
                                    ),
                                )
                            }
                        },
                    )
                    if (style.aggregation.from > 0) {
                        item { shape ->
                            LunoCardInput(
                                value = style.aggregation.summaryTitleTemplate,
                                onValueChange = { value ->
                                    write { it.copy(aggregation = it.aggregation.copy(summaryTitleTemplate = value)) }
                                },
                                label = stringResource(R.string.notification_aggregation_title),
                                placeholder = stringResource(R.string.notification_aggregation_title_placeholder),
                                singleLine = true,
                                shape = shape,
                            )
                        }
                        item { shape ->
                            LunoCardInput(
                                value = style.aggregation.summaryTextTemplate,
                                onValueChange = { value ->
                                    write { it.copy(aggregation = it.aggregation.copy(summaryTextTemplate = value)) }
                                },
                                label = stringResource(R.string.notification_aggregation_text),
                                placeholder = stringResource(R.string.notification_aggregation_text_placeholder),
                                singleLine = true,
                                shape = shape,
                            )
                        }
                    }
                }
            }
            if (style.usesIsland) {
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
                        highlighted = previewCollapsed,
                    )
                }
                section(
                    title = stringResource(R.string.island_small_group),
                    subtitle = stringResource(R.string.island_small_group_hint),
                ) {
                    dropdownRow(
                        title = stringResource(R.string.island_small_title),
                        subtitle = stringResource(R.string.island_small_title_hint),
                        options = IslandSmallArea.TITLE_OPTIONS.map { islandSourceOptionLabel(it) },
                        selectedIndex = IslandSmallArea.TITLE_OPTIONS
                            .indexOf(style.island.smallArea.titleSource).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(
                                    island = it.island.copy(
                                        smallArea = it.island.smallArea.copy(
                                            titleSource = IslandSmallArea.TITLE_OPTIONS[index],
                                        ),
                                    ),
                                )
                            }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.island_small_icon),
                        subtitle = stringResource(R.string.island_small_icon_hint),
                        checked = style.island.smallArea.showIcon,
                        onCheckedChange = { checked ->
                            write {
                                it.copy(
                                    island = it.island.copy(
                                        smallArea = it.island.smallArea.copy(showIcon = checked),
                                    ),
                                )
                            }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.island_logo_loop),
                        subtitle = stringResource(R.string.island_logo_loop_hint),
                        checked = style.island.logoAnim.loop,
                        onCheckedChange = { checked ->
                            write {
                                it.copy(island = it.island.copy(logoAnim = it.island.logoAnim.copy(loop = checked)))
                            }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.island_logo_autoplay),
                        checked = style.island.logoAnim.autoplay,
                        onCheckedChange = { checked ->
                            write {
                                it.copy(island = it.island.copy(logoAnim = it.island.logoAnim.copy(autoplay = checked)))
                            }
                        },
                    )
                    dropdownRow(
                        title = stringResource(R.string.island_logo_frames),
                        subtitle = stringResource(R.string.island_logo_frames_hint),
                        options = listOf("0", "2", "4", "6", "8"),
                        selectedIndex = listOf(0, 2, 4, 6, 8)
                            .indexOf(style.island.logoAnim.frames).coerceAtLeast(0),
                        onSelect = { index ->
                            write {
                                it.copy(
                                    island = it.island.copy(
                                        logoAnim = it.island.logoAnim.copy(frames = listOf(0, 2, 4, 6, 8)[index]),
                                    ),
                                )
                            }
                        },
                    )
                }
                section(
                    title = stringResource(R.string.island_behavior_group),
                    subtitle = stringResource(R.string.island_behavior_group_hint),
                ) {
                    switchRow(
                        title = stringResource(R.string.island_behavior_order),
                        subtitle = stringResource(R.string.island_behavior_order_hint),
                        checked = style.island.islandOrder,
                        onCheckedChange = { checked ->
                            write { it.copy(island = it.island.copy(islandOrder = checked)) }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.island_behavior_max_size),
                        subtitle = stringResource(R.string.island_behavior_max_size_hint),
                        checked = style.island.maxSize,
                        onCheckedChange = { checked ->
                            write { it.copy(island = it.island.copy(maxSize = checked)) }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.island_behavior_dismiss),
                        subtitle = stringResource(R.string.island_behavior_dismiss_hint),
                        checked = style.island.dismissIsland,
                        onCheckedChange = { checked ->
                            write { it.copy(island = it.island.copy(dismissIsland = checked)) }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.island_behavior_close_anim),
                        subtitle = stringResource(R.string.island_behavior_close_anim_hint),
                        checked = style.island.needCloseAnimation,
                        onCheckedChange = { checked ->
                            write { it.copy(island = it.island.copy(needCloseAnimation = checked)) }
                        },
                    )
                }
                block {
                    IslandCardPreview(
                        style = style,
                        selected = previewField,
                        onSelect = { previewField = it },
                    )
                }
                block {
                    IslandCollapsedPreview(
                        style = style,
                        selected = previewCollapsed,
                        onSelect = { previewCollapsed = !previewCollapsed },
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
                        onPickColor = { cardColorTarget = it },
                        highlight = previewField,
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
                                    island = it.island.copy(
                                        progress = it.island.progress.copy(mode = IslandProgressMode.entries[index]),
                                    ),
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
                section(
                    title = stringResource(R.string.notification_island_experiments_group),
                    subtitle = stringResource(R.string.notification_island_experiments_hint),
                ) {
                    item { shape ->
                        LunoCardInput(
                            value = style.island.aodTitleTemplate,
                            onValueChange = { value ->
                                write { it.copy(island = it.island.copy(aodTitleTemplate = value)) }
                            },
                            label = stringResource(R.string.notification_island_aod_title),
                            supportingText = stringResource(R.string.notification_island_aod_title_hint),
                            singleLine = true,
                            shape = shape,
                        )
                    }
                    item { shape ->
                        LunoCardInput(
                            value = style.island.tickerTemplate,
                            onValueChange = { value ->
                                write { it.copy(island = it.island.copy(tickerTemplate = value)) }
                            },
                            label = stringResource(R.string.notification_island_ticker),
                            placeholder = stringResource(R.string.notification_island_ticker_placeholder),
                            singleLine = true,
                            shape = shape,
                        )
                    }
                    dropdownRow(
                        title = stringResource(R.string.notification_island_property),
                        subtitle = stringResource(R.string.notification_island_property_hint),
                        options = listOf(
                            stringResource(R.string.notification_island_property_auto),
                            stringResource(R.string.notification_island_property_info),
                            stringResource(R.string.notification_island_property_action),
                        ),
                        selectedIndex = style.island.islandProperty.ordinal,
                        onSelect = { index ->
                            write {
                                it.copy(
                                    island = it.island.copy(
                                        islandProperty = IslandPropertyMode.entries[index],
                                    ),
                                )
                            }
                        },
                    )
                    switchRow(
                        title = stringResource(R.string.notification_island_updatable),
                        subtitle = stringResource(R.string.notification_island_updatable_hint),
                        checked = style.island.updatable,
                        onCheckedChange = { checked ->
                            write { it.copy(island = it.island.copy(updatable = checked)) }
                        },
                    )
                }
                section(
                    title = stringResource(R.string.notification_style_channel_group),
                    subtitle = stringResource(R.string.notification_style_channel_hint),
                ) {
                    row(
                        title = stringResource(R.string.notification_style_channel_open),
                        subtitle = stringResource(R.string.notification_style_channel_open_hint),
                        icon = LunoIcons.OpenInNew,
                        onClick = { openChannelSettings(context, presetKindHint) },
                    )
                    row(
                        title = stringResource(R.string.notification_style_channel_rebuild),
                        subtitle = stringResource(R.string.notification_style_channel_rebuild_hint),
                        icon = LunoIcons.Refresh,
                        onClick = {
                            scope.launch {
                                TuneConfig.updateAdvanced { current ->
                                    current.copy(
                                        notificationDisplay = current.notificationDisplay
                                            .rebuildChannel(presetKindHint),
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 静默三态行：跟随调用方 / 永远静音 / 永远响铃。用下拉承载三态。
 */
@Composable
private fun LunoGroupScope.triStateSilentRow(
    style: NotificationStyle,
    onWrite: ((NotificationStyle) -> NotificationStyle) -> Unit,
) {
    dropdownRow(
        title = stringResource(R.string.notification_shade_silent),
        subtitle = stringResource(R.string.notification_shade_silent_hint),
        options = listOf(
            stringResource(R.string.notification_shade_follow),
            stringResource(R.string.notification_shade_silent_on),
            stringResource(R.string.notification_shade_silent_off),
        ),
        selectedIndex = when (style.shade.silent) {
            null -> 0
            true -> 1
            false -> 2
        },
        onSelect = { index ->
            onWrite { current ->
                current.copy(
                    shade = current.shade.copy(
                        silent = when (index) {
                            1 -> true
                            2 -> false
                            else -> null
                        },
                    ),
                )
            }
        },
    )
}

private fun NotificationStyle.iconPaths(): Set<String> = buildSet {
    iconPath?.let { add(it) }
    actions.slots.forEach { slot -> slot.iconPath?.let { add(it) } }
    actions.presetActions.forEach { action -> action.iconPath?.let { add(it) } }
}

/** 深链到系统的通道通知设置；拿不到具体通道时退回应用通知设置。 */
internal fun openChannelSettings(context: Context, kind: NotificationKind) {
    val channel = runCatching {
        hunoia.luno.capability.notify.LunoNotifier.get(context.applicationContext).channelId(kind)
    }.getOrNull()
    val opened = runCatching {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channel)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
