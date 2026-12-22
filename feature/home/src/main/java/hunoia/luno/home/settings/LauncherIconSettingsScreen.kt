package hunoia.luno.home.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.system.AppIconPacks
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.appearance.LauncherEntry
import hunoia.luno.config.model.appearance.LauncherIconSettings
import hunoia.luno.config.model.appearance.LauncherIconVariant
import hunoia.luno.config.model.appearance.LauncherLabel
import hunoia.luno.config.model.appearance.LauncherPinSettings
import hunoia.luno.config.model.appearance.LauncherShortcutPreset
import hunoia.luno.config.model.appearance.LauncherShortcutSlot
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.home.R
import hunoia.luno.home.shortcut.LauncherPinEntry
import hunoia.luno.home.shortcut.LauncherShortcuts
import hunoia.luno.ui.component.LunoSwitch
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.SheetBottomSearch
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberAppDrawable
import hunoia.luno.ui.icon.toIconBitmap
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ExtraLargeShape
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.PageMatchIconSize
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SheetContentBottomPadding
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SheetListMaxHeight
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Luno 自己的桌面图标：变体 × 名称 + 第二入口 + 隐藏 + 长按快捷方式 + 自定义 pin 入口。
 *
 * Android 不允许运行时改 APK 的 `android:icon`，预置样式只切换 manifest 的
 * `activity-alias`（见 [hunoia.luno.bridge.system.LauncherIconSwitcher]）；alias 矩阵之外
 * 的图标 / 名称走 pin 快捷方式（见 [LauncherPinEntry]）。
 *
 * 本页只写配置；alias 切换、动态快捷方式重发与 pin 同步统一由 App.kt 的配置订阅执行，
 * 避免页面与订阅两条路径竞争（MIUI / 澎湃系桌面在组件变更后需要「先切 alias、后重发」）。
 */
@Composable
fun LauncherIconSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced
        .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val settings = advanced.ui.launcherIcon
    // 槽位显示名按动作库现取（只影响展示；发布侧同样现取，删除动作时两侧一致回退）。
    val libraryEntries = remember(settings.shortcutSlots) { TuneConfig.latestActionLibrary().entries }
    val systemDark = isSystemInDarkTheme()
    var darkPreview by remember { mutableStateOf(systemDark) }
    var showHideConfirm by remember { mutableStateOf(false) }
    var showSlotSheet by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf<LauncherPinSettings?>(null) }
    var pinPicking by remember { mutableStateOf(false) }
    var showPinRemove by remember { mutableStateOf(false) }

    fun update(next: LauncherIconSettings) {
        scope.launch {
            TuneConfig.updateAdvanced { it.copy(ui = it.ui.copy(launcherIcon = next)) }
        }
    }

    /** 改主入口：与第二入口撞车时自动清掉第二入口。 */
    fun updateMain(icon: LauncherIconVariant = settings.icon, label: LauncherLabel = settings.label) {
        val main = LauncherEntry(icon, label)
        update(settings.copy(icon = icon, label = label, secondary = settings.secondary?.takeIf { it != main }))
    }

    LunoPage(
        title = stringResource(R.string.launcher_icon_title),
        onBack = onBack,
    ) {
        column {
            block {
                VariantGrid(
                    selected = settings.icon,
                    onSelect = { variant -> updateMain(icon = variant) },
                )
            }
            section(title = stringResource(R.string.launcher_icon_name)) {
                LauncherLabel.entries.forEach { label ->
                    row(
                        title = stringResource(labelTitle(label)),
                        stateDescription =
                        if (settings.label == label) {
                            stringResource(R.string.common_selected)
                        } else {
                            null
                        },
                        trailing = {
                            if (settings.label == label) {
                                CheckMark(visible = true)
                            }
                        },
                        onClick = { updateMain(label = label) },
                    )
                }
            }
            section(
                title = stringResource(R.string.launcher_icon_secondary),
                subtitle = stringResource(R.string.launcher_icon_secondary_hint),
            ) {
                secondaryEntries().forEach { entry ->
                    if (entry == LauncherEntry(settings.icon, settings.label)) return@forEach
                    val selected = settings.secondary == entry
                    row(
                        title = "${stringResource(variantTitle(entry.icon))} · ${stringResource(labelTitle(entry.label))}",
                        leading = {
                            LauncherIconPreview(
                                icon = entry.icon,
                                dark = darkPreview,
                                shape = LargeShape,
                                size = RowIconBadgeSize,
                            )
                        },
                        stateDescription =
                        if (selected) {
                            stringResource(R.string.common_selected)
                        } else {
                            null
                        },
                        trailing = { CheckMark(visible = selected) },
                        onClick = { update(settings.copy(secondary = entry)) },
                    )
                }
                row(
                    title = stringResource(R.string.launcher_icon_secondary_none),
                    stateDescription =
                    if (settings.secondary == null) {
                        stringResource(R.string.common_selected)
                    } else {
                        null
                    },
                    trailing = { CheckMark(visible = settings.secondary == null) },
                    onClick = { update(settings.copy(secondary = null)) },
                )
            }
            block {
                PreviewSection(
                    icon = settings.icon,
                    label = settings.label,
                    dark = darkPreview,
                    onDarkChange = { darkPreview = it },
                )
            }
            section(title = stringResource(R.string.launcher_icon_behavior)) {
                switchRow(
                    title = stringResource(R.string.launcher_icon_shortcuts),
                    subtitle = stringResource(R.string.launcher_icon_shortcuts_hint),
                    checked = settings.showShortcuts,
                    onCheckedChange = { enabled ->
                        update(settings.copy(showShortcuts = enabled))
                    },
                )
                switchRow(
                    title = stringResource(R.string.launcher_icon_hide),
                    subtitle = stringResource(R.string.launcher_icon_hide_hint),
                    checked = settings.hidden,
                    onCheckedChange = { hidden ->
                        if (!hidden) {
                            update(settings.copy(hidden = false))
                        } else {
                            val hasEntry =
                                TuneConfig.latestAction().floatBall.enabled ||
                                    TuneConfig.latestInitial().gestureEnabled
                            if (hasEntry) {
                                showHideConfirm = true
                            } else {
                                showToast(R.string.launcher_icon_hide_no_entry)
                            }
                        }
                    },
                )
            }
            if (settings.showShortcuts) {
                section(
                    title = stringResource(R.string.launcher_icon_shortcut_slots),
                    subtitle = stringResource(R.string.launcher_icon_shortcut_slots_hint),
                ) {
                    val slots = settings.shortcutSlots
                    if (slots.isEmpty()) {
                        row(
                            title = stringResource(R.string.launcher_icon_shortcut_default_title),
                            subtitle = stringResource(R.string.launcher_icon_shortcut_default_subtitle),
                            enabled = false,
                        )
                    }
                    slots.forEach { slot ->
                        val title =
                            slot.preset?.let { stringResource(presetTitle(it)) }
                                ?: libraryEntries.firstOrNull { entry -> entry.id == slot.entryId }
                                    ?.name?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.launcher_icon_shortcut_removed_entry)
                        row(
                            title = title,
                            trailing = {
                                LunoIconButton(
                                    icon = LunoIcons.Delete,
                                    contentDescription = stringResource(R.string.common_delete),
                                    onClick = {
                                        update(settings.copy(shortcutSlots = slots - slot))
                                    },
                                )
                            },
                        )
                    }
                    row(
                        title = stringResource(R.string.launcher_icon_shortcut_add),
                        icon = LunoIcons.Add,
                        enabled = slots.size < LauncherShortcuts.MAX_SLOTS,
                        onClick = { showSlotSheet = true },
                    )
                }
            }
            section(
                title = stringResource(R.string.launcher_icon_pin_section),
                subtitle = stringResource(R.string.launcher_icon_pin_hint),
            ) {
                val pin = settings.pin
                if (pin == null) {
                    row(
                        title = stringResource(R.string.launcher_icon_pin_create),
                        onClick = { pinDraft = LauncherPinSettings(name = "Luno") },
                    )
                } else {
                    row(
                        title = stringResource(R.string.launcher_icon_pin_name),
                        subtitle = pin.name,
                        onClick = { pinDraft = pin },
                    )
                    row(
                        title = stringResource(R.string.launcher_icon_pin_icon),
                        subtitle = pin.packPackage
                            ?.let { "$it · ${pin.drawableName.orEmpty()}" }
                            ?: stringResource(R.string.launcher_icon_pin_icon_default),
                        onClick = {
                            pinDraft = pin
                            pinPicking = true
                        },
                    )
                    row(
                        title = stringResource(R.string.launcher_icon_pin_remove),
                        onClick = { showPinRemove = true },
                    )
                }
            }
            block {
                Text(
                    text = stringResource(R.string.launcher_icon_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PageGutter),
                )
            }
        }
    }

    if (showHideConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.launcher_icon_hide_confirm_title),
            text = stringResource(R.string.launcher_icon_hide_confirm_text),
            destructive = true,
            onDismissRequest = { showHideConfirm = false },
            onConfirm = {
                showHideConfirm = false
                update(settings.copy(hidden = true))
            },
        )
    }

    if (showSlotSheet) {
        AddShortcutSheet(
            slots = settings.shortcutSlots,
            maxShortcutSlots = LauncherShortcuts.MAX_SLOTS,
            onDismiss = { showSlotSheet = false },
            onPick = { slot ->
                showSlotSheet = false
                update(settings.copy(shortcutSlots = settings.shortcutSlots + slot))
            },
        )
    }

    if (!pinPicking) {
        pinDraft?.let { draft ->
            val isNew = settings.pin == null
            PinEditSheet(
                draft = draft,
                isNew = isNew,
                onDraftChange = { pinDraft = it },
                onPickIcon = {
                    pinDraft = it
                    pinPicking = true
                },
                onDismiss = { pinDraft = null },
                onConfirm = { next ->
                    pinDraft = null
                    update(settings.copy(pin = next))
                    if (isNew) {
                        if (LauncherPinEntry.requestPin(context, next)) {
                            showToast(R.string.launcher_icon_pin_requested)
                        } else {
                            showToast(R.string.launcher_icon_pin_failed)
                        }
                    } else {
                        showToast(R.string.launcher_icon_pin_updated)
                    }
                },
            )
        }
    }

    if (pinPicking) {
        PinIconPickerSheet(
            current = pinDraft,
            onDismiss = { pinPicking = false },
            onPick = { packPackage, drawableName ->
                pinPicking = false
                val base = pinDraft ?: settings.pin ?: LauncherPinSettings(name = "Luno")
                pinDraft = base.copy(packPackage = packPackage, drawableName = drawableName)
            },
        )
    }

    if (showPinRemove) {
        ConfirmDialog(
            title = stringResource(R.string.launcher_icon_pin_remove_title),
            text = stringResource(R.string.launcher_icon_pin_remove_text),
            destructive = true,
            onDismissRequest = { showPinRemove = false },
            onConfirm = {
                showPinRemove = false
                update(settings.copy(pin = null))
            },
        )
    }
}

/** 第二入口候选：变体 × 名称全部组合（渲染时排除与主入口相同的一项）。 */
private fun secondaryEntries(): List<LauncherEntry> = LauncherIconVariant.entries.flatMap { icon ->
    LauncherLabel.entries.map { label -> LauncherEntry(icon, label) }
}

@Composable
private fun CheckMark(visible: Boolean) {
    if (!visible) return
    Icon(
        LunoIcons.Check.vector,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(RowIconSize),
    )
}

@Composable
private fun VariantGrid(
    selected: LauncherIconVariant,
    onSelect: (LauncherIconVariant) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
        LauncherIconVariant.entries.chunked(2).forEach { rowVariants ->
            Row(horizontalArrangement = Arrangement.spacedBy(ListSpacing)) {
                rowVariants.forEach { variant ->
                    VariantCard(
                        variant = variant,
                        selected = selected == variant,
                        onClick = { onSelect(variant) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowVariants.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun VariantCard(
    variant: LauncherIconVariant,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderModifier =
        if (selected) {
            Modifier.border(CanvasStrokeWidth, MaterialTheme.colorScheme.primary, LargeShape)
        } else {
            Modifier
        }
    Column(
        modifier = modifier
            .clip(LargeShape)
            .background(cardSurfaceColor())
            .then(borderModifier)
            .semantics { this.selected = selected }
            .pressClickable(role = Role.RadioButton, onClick = onClick)
            .padding(CardInnerSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        LauncherIconPreview(
            icon = variant,
            dark = isSystemInDarkTheme(),
            shape = LargeShape,
            size = MinInteractiveSize,
        )
        Text(
            text = stringResource(variantTitle(variant)),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(variantHint(variant)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
    }
}

@Composable
private fun PreviewSection(
    icon: LauncherIconVariant,
    label: LauncherLabel,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.launcher_icon_preview),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        if (dark) R.string.launcher_icon_preview_dark else R.string.launcher_icon_preview_light,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LunoSwitch(checked = dark, onCheckedChange = onDarkChange)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            PreviewCell(icon, dark, CapsuleShape)
            PreviewCell(icon, dark, LargeShape)
            PreviewCell(icon, dark, ExtraLargeShape)
        }
        // 预览同步反映所选桌面名称（桌面图标下方文字）。
        Text(
            text = "${stringResource(variantTitle(icon))} · ${stringResource(labelTitle(label))}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreviewCell(
    icon: LauncherIconVariant,
    dark: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
) {
    LauncherIconPreview(
        icon = icon,
        dark = dark,
        shape = shape,
        size = MinInteractiveSize,
    )
}

@Composable
private fun LauncherIconPreview(
    icon: LauncherIconVariant,
    dark: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    size: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val background: Brush? =
        when (icon) {
            LauncherIconVariant.Dynamic ->
                Brush.linearGradient(listOf(scheme.primary, scheme.secondary))

            LauncherIconVariant.System ->
                SolidColor(if (dark) Color.Black else Color.White)

            LauncherIconVariant.Solid ->
                SolidColor(scheme.primary)

            LauncherIconVariant.Reverse ->
                Brush.linearGradient(listOf(scheme.secondary, scheme.tertiary))

            LauncherIconVariant.Mono, LauncherIconVariant.Thin -> null
        }
    val tint =
        when (icon) {
            LauncherIconVariant.Dynamic, LauncherIconVariant.Solid, LauncherIconVariant.Reverse -> Color.White

            LauncherIconVariant.System, LauncherIconVariant.Mono, LauncherIconVariant.Thin ->
                if (dark) Color.White else Color.Black
        }
    val vector = if (icon == LauncherIconVariant.Thin) LunoIcons.MarkThin else LunoIcons.Mark
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .border(CanvasStrokeWidth, scheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = rememberVectorPainter(vector),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.fillMaxSize(0.62f),
        )
    }
}

/** 长按快捷方式槽位编辑（已内联进主页面 DSL，此处只保留 sheet 实现）。 */
@Composable
private fun AddShortcutSheet(
    slots: List<LauncherShortcutSlot>,
    maxShortcutSlots: Int,
    onDismiss: () -> Unit,
    onPick: (LauncherShortcutSlot) -> Unit,
) {
    val library = remember { TuneConfig.latestActionLibrary().entries }
    val full = slots.size >= maxShortcutSlots
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.launcher_icon_shortcut_add),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            group(title = stringResource(R.string.launcher_icon_shortcut_group_preset)) {
                LauncherShortcutPreset.entries.forEach { preset ->
                    val used = slots.any { it.preset == preset }
                    row(
                        title = stringResource(presetTitle(preset)),
                        enabled = !used && !full,
                        trailing = { CheckMark(visible = used) },
                        onClick = { onPick(LauncherShortcutSlot(preset = preset)) },
                    )
                }
            }
            group(title = stringResource(R.string.launcher_icon_shortcut_group_library)) {
                if (library.isEmpty()) {
                    row(
                        title = stringResource(R.string.launcher_icon_shortcut_library_empty),
                        enabled = false,
                    )
                }
                library.forEach { entry ->
                    val used = slots.any { it.entryId == entry.id }
                    row(
                        title = entry.name.ifBlank { entry.typeId },
                        subtitle = entry.typeId,
                        enabled = !used && !full,
                        trailing = { CheckMark(visible = used) },
                        onClick = { onPick(LauncherShortcutSlot(entryId = entry.id)) },
                    )
                }
            }
        }
    }
}

/** 自定义桌面入口（pin）编辑：名称 + 图标，创建时确认后发起系统 pin。 */
@Composable
private fun PinEditSheet(
    draft: LauncherPinSettings,
    isNew: Boolean,
    onDraftChange: (LauncherPinSettings) -> Unit,
    onPickIcon: (LauncherPinSettings) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (LauncherPinSettings) -> Unit,
) {
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(
            if (isNew) R.string.launcher_icon_pin_create else R.string.launcher_icon_pin_edit_title,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            LunoInputRow(
                label = stringResource(R.string.launcher_icon_pin_name),
                value = draft.name,
                onValueChange = { onDraftChange(draft.copy(name = it)) },
                placeholder = "Luno",
            )
            group {
                row(
                    title = stringResource(R.string.launcher_icon_pin_icon),
                    subtitle = draft.packPackage
                        ?.let { "$it · ${draft.drawableName.orEmpty()}" }
                        ?: stringResource(R.string.launcher_icon_pin_icon_default),
                    onClick = { onPickIcon(draft) },
                )
            }
            group {
                row(
                    title = stringResource(
                        if (isNew) R.string.launcher_icon_pin_create_confirm else R.string.launcher_icon_pin_save,
                    ),
                    enabled = draft.name.isNotBlank(),
                    onClick = { onConfirm(draft) },
                )
                row(
                    title = stringResource(R.string.common_cancel),
                    onClick = onDismiss,
                )
            }
        }
    }
}

/** pin 图标选择：先选已安装图标包，再在包内 drawable 网格里选一枚；可选默认标记。 */
@Composable
private fun PinIconPickerSheet(
    current: LauncherPinSettings?,
    onDismiss: () -> Unit,
    onPick: (String?, String?) -> Unit,
) {
    val context = LocalContext.current
    var packs by remember { mutableStateOf<List<AppIconPacks.PackInfo>>(emptyList()) }
    var selectedPack by remember { mutableStateOf<String?>(null) }
    var drawableNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            packs = AppIconPacks.installed(context)
        }
    }
    LaunchedEffect(selectedPack) {
        drawableNames =
            withContext(Dispatchers.IO) {
                selectedPack?.let {
                    runCatching { AppIconPacks.mapping(context, it)?.drawableNames }.getOrNull()
                }.orEmpty()
            }
    }
    val names =
        remember(drawableNames, query) {
            drawableNames.filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }
        }
    val pack = selectedPack
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.launcher_icon_pin_icon),
        // 选了图标包后，搜索常显在底部悬浮胶囊里，图标网格留在正文。
        bottomBar = { haze ->
            if (pack != null) {
                SheetBottomSearch(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.app_icon_pack_search_icon_hint),
                    hazeState = haze,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = SheetContentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            if (pack == null) {
                group(title = stringResource(R.string.launcher_icon_pin_pick_pack)) {
                    row(
                        title = stringResource(R.string.launcher_icon_pin_icon_default),
                        subtitle = stringResource(R.string.launcher_icon_pin_icon_default_hint),
                        onClick = { onPick(null, null) },
                    )
                    if (packs.isEmpty()) {
                        row(
                            title = stringResource(R.string.app_icon_pack_empty),
                            subtitle = stringResource(R.string.app_icon_pack_empty_hint),
                            enabled = false,
                        )
                    }
                    packs.forEach { info ->
                        row(
                            title = info.label,
                            subtitle = info.packageName,
                            onClick = { selectedPack = info.packageName },
                        )
                    }
                }
            } else {
                if (names.isEmpty()) {
                    Text(
                        text = stringResource(R.string.app_icon_pack_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = PageGutter),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = SheetListMaxHeight),
                        horizontalArrangement = Arrangement.spacedBy(PageGutter),
                        verticalArrangement = Arrangement.spacedBy(PageGutter),
                    ) {
                        items(names, key = { it }) { name ->
                            PackIconCell(
                                packPackage = pack,
                                drawableName = name,
                                onClick = { onPick(pack, name) },
                            )
                        }
                    }
                }
                group {
                    row(
                        title = stringResource(R.string.launcher_icon_pin_back_packs),
                        onClick = { selectedPack = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun PackIconCell(
    packPackage: String,
    drawableName: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { PageMatchIconSize.roundToPx() }
    val drawable = rememberAppDrawable("pinicon/$packPackage/$drawableName") {
        AppIconPacks.drawable(context, packPackage, drawableName)
    }
    val bitmap = remember(drawable, sizePx) { drawable?.toIconBitmap(sizePx) }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(LargeShape)
            .border(CanvasStrokeWidth, MaterialTheme.colorScheme.outlineVariant, LargeShape)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = drawableName, modifier = Modifier.size(PageMatchIconSize))
        }
    }
}

private fun variantTitle(variant: LauncherIconVariant): Int = when (variant) {
    LauncherIconVariant.Dynamic -> R.string.launcher_icon_variant_dynamic
    LauncherIconVariant.System -> R.string.launcher_icon_variant_system
    LauncherIconVariant.Mono -> R.string.launcher_icon_variant_mono
    LauncherIconVariant.Thin -> R.string.launcher_icon_variant_thin
    LauncherIconVariant.Solid -> R.string.launcher_icon_variant_solid
    LauncherIconVariant.Reverse -> R.string.launcher_icon_variant_reverse
}

private fun variantHint(variant: LauncherIconVariant): Int = when (variant) {
    LauncherIconVariant.Dynamic -> R.string.launcher_icon_variant_dynamic_hint
    LauncherIconVariant.System -> R.string.launcher_icon_variant_system_hint
    LauncherIconVariant.Mono -> R.string.launcher_icon_variant_mono_hint
    LauncherIconVariant.Thin -> R.string.launcher_icon_variant_thin_hint
    LauncherIconVariant.Solid -> R.string.launcher_icon_variant_solid_hint
    LauncherIconVariant.Reverse -> R.string.launcher_icon_variant_reverse_hint
}

private fun labelTitle(label: LauncherLabel): Int = when (label) {
    LauncherLabel.Luno -> R.string.launcher_icon_name_luno
    LauncherLabel.Tools -> R.string.launcher_icon_name_tools
    LauncherLabel.Settings -> R.string.launcher_icon_name_settings
}

private fun presetTitle(preset: LauncherShortcutPreset): Int = when (preset) {
    LauncherShortcutPreset.Search -> R.string.launcher_icon_shortcut_search
    LauncherShortcutPreset.Settings -> R.string.launcher_icon_shortcut_settings
    LauncherShortcutPreset.ScreenPick -> R.string.launcher_icon_shortcut_screen_pick
}
