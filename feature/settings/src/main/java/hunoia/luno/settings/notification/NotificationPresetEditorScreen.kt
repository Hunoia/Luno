package hunoia.luno.settings.notification

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationPreset
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.settings.R
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditDraft
import hunoia.luno.ui.component.page.rememberEditPageGuard
import hunoia.luno.ui.component.row.LunoExpandableContent
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ListSpacing
import kotlinx.coroutines.launch

private val NotificationPresetDraftSaver = Saver<NotificationPreset, Any>(
    save = { JsonSerializer.encodeToString(it) },
    restore = { raw ->
        runCatching {
            JsonSerializer.decodeFromString<NotificationPreset>(raw as String)
        }.getOrNull()
    },
)

/**
 * 通知预设编辑页 —— **样式的唯一编辑入口**。
 *
 * 页面状态收在 [NotificationPresetEditorState]；分组顺序 / 可见性 / 折叠由
 * [NotificationPresetSections] 声明；各分组内容在 `NotificationPresetEditor*Sections.kt` 中
 * 以 inline 扩展实现，行收集仍归属页面 `section { }` 内联作用域（ui-guidelines §3.1）。
 */
@Composable
fun NotificationPresetEditorScreen(
    presetId: String,
    onBack: () -> Unit,
    onOpenPreset: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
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
    val state = remember(presetId, draftState, resources) {
        NotificationPresetEditorState(presetId, draftState, resources)
    }
    val draft = state.draft
    val style = state.style
    val rulesUsingPreset = action.recognition.rules.filter { rule ->
        (rule.output as? RecognitionOutput.Notify)?.spec?.presetId == preset.id
    }
    val referencedKinds = display.kindsReferencing(preset.id) +
        if (rulesUsingPreset.isNotEmpty()) setOf(NotificationKind.RECOGNITION) else emptySet()
    val channelKinds = referencedKinds.sortedBy { it.ordinal }
    val placeholderKinds = referencedKinds.ifEmpty { NotificationKind.entries.toSet() }
    val placeholders = withBuiltInPlaceholders(
        placeholderKinds
            .flatMap(::notificationPlaceholders)
            .distinctBy { it.token },
    )
    val copyName = stringResource(R.string.notification_preset_copy_name, draft.name)
    val menuState = rememberLunoMenuState()
    val editGuard = rememberEditPageGuard(
        dirty = state.dirty,
        enabled = !state.saving,
        onBack = onBack,
        onDiscard = {
            val orphaned = state.pendingIconPaths - state.initial.style.iconPaths()
            state.pendingIconPaths = emptySet()
            if (orphaned.isEmpty()) {
                onBack()
            } else {
                scope.launch {
                    NotificationPresetEditorUseCase.deleteIcons(orphaned)
                    onBack()
                }
            }
        },
    )

    // 另存为副本：完整复制当前草稿样式，已有引用不动；复制完直接进副本继续改。
    fun duplicate() {
        if (state.saving) return
        state.saving = true
        scope.launch {
            try {
                val id = NotificationPresetEditorUseCase.duplicatePreset(
                    presetId = presetId,
                    draft = state.draft,
                    initialName = state.initial.name,
                    copyName = copyName,
                )
                onOpenPreset(id)
            } finally {
                state.saving = false
            }
        }
    }

    fun save() {
        if (state.saving) return
        val current = state.draft
        val target = current.copy(name = current.name.trim().ifEmpty { state.initial.name })
        if (target == state.initial) {
            val orphaned = state.pendingIconPaths - state.initial.style.iconPaths()
            state.pendingIconPaths = emptySet()
            if (orphaned.isEmpty()) {
                onBack()
            } else {
                scope.launch {
                    NotificationPresetEditorUseCase.deleteIcons(orphaned)
                    onBack()
                }
            }
            return
        }
        state.saving = true
        scope.launch {
            try {
                NotificationPresetEditorUseCase.savePreset(presetId, target)
                val orphaned =
                    (state.initial.style.iconPaths() + state.pendingIconPaths) - target.style.iconPaths()
                NotificationPresetEditorUseCase.deleteIcons(orphaned)
                state.draftState.set(target)
                state.draftState.commit()
                onBack()
            } finally {
                state.saving = false
            }
        }
    }

    fun delete() {
        if (state.saving) return
        state.saving = true
        scope.launch {
            try {
                NotificationPresetEditorUseCase.deletePreset(preset.id)
                val orphaned = state.pendingIconPaths - state.initial.style.iconPaths()
                state.pendingIconPaths = emptySet()
                NotificationPresetEditorUseCase.deleteIcons(orphaned)
                onBack()
            } finally {
                state.saving = false
            }
        }
    }

    val usage = mutableListOf<String>()
    if (display.globalPresetId == preset.id) usage += stringResource(R.string.notification_preset_usage_global)
    NotificationKind.entries.forEach { kind ->
        val explicit = display.kindPresetIds[kind]
        val promptFallback = kind == NotificationKind.PROMPT &&
            explicit == null &&
            display.presetFor(kind).id == preset.id
        if (explicit == preset.id || promptFallback) usage += notificationKindLabel(kind)
    }
    rulesUsingPreset.forEach { rule ->
        usage += stringResource(
            R.string.notification_preset_usage_rule,
            rule.name.ifBlank { rule.id },
        )
    }

    fun pickIcon(key: String?, target: NotificationIconTarget) {
        if (key == null) {
            when (target) {
                NotificationIconTarget.Preset -> state.resetPresetIcon()

                is NotificationIconTarget.Slot ->
                    state.write { it.withSlot(target.index) { slot -> slot.copy(iconPath = null) } }

                is NotificationIconTarget.PresetAction ->
                    state.write { it.withPresetAction(target.index) { presetAction -> presetAction.copy(iconPath = null) } }
            }
            return
        }
        scope.launch {
            val path = NotificationPresetEditorUseCase.saveIcon(context, key)
            if (path != null) state.pendingIconPaths = state.pendingIconPaths + path
            when (target) {
                NotificationIconTarget.Preset -> state.write { it.copy(icon = key, iconPath = path) }

                is NotificationIconTarget.Slot ->
                    state.write { it.withSlot(target.index) { slot -> slot.copy(iconPath = path) } }

                is NotificationIconTarget.PresetAction ->
                    state.write { it.withPresetAction(target.index) { presetAction -> presetAction.copy(iconPath = path) } }
            }
        }
    }

    val previewField = state.previewField
    SideEffect { if (previewField != null) state.lastAdjustField = previewField }
    val adjustField = previewField ?: state.lastAdjustField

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
                        onClick = { if (!state.saving) state.showDeleteConfirm = true },
                    )
                }
            }
        },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = {
                        state.trialResult = null
                        state.showTrialSheet = true
                    },
                    icon = LunoIcons.NotificationsActive,
                    contentDescription = stringResource(R.string.notification_preset_trial),
                )
                LunoActionBarItem(
                    onClick = ::save,
                    icon = LunoIcons.Save,
                    contentDescription = stringResource(hunoia.luno.design.R.string.save),
                    contentColor = MaterialTheme.colorScheme.primary,
                    enabled = !state.saving,
                )
            }
        },
        dialogs = {
            EditDiscardDialog(editGuard)
            NotificationPresetEditorDialogs(
                state = state,
                scheme = scheme,
                onPickIcon = ::pickIcon,
                onDeleteConfirm = ::delete,
            )
            if (state.showTrialSheet) {
                NotificationTrialSheet(
                    state = state,
                    onDismiss = { state.showTrialSheet = false },
                    onSend = {
                        if (state.trialSending) return@NotificationTrialSheet
                        state.trialSending = true
                        state.trialResult = null
                        NotificationPresetEditorUseCase.sendTrial(
                            context = context,
                            style = state.style,
                            payload = state.testPayload,
                        ) { result ->
                            state.trialSending = false
                            state.trialResult = result?.trialResultLabel(resources) ?: resources.getString(R.string.notification_trial_not_sent)
                        }
                    },
                )
            }
        },
    ) {
        list {
            block {
                Column {
                    NotificationVisualPreview(
                        style = state.style,
                        payload = state.testPayload,
                        formId = state.formId,
                        selected = state.previewField,
                        onSelect = { field ->
                            state.previewField = if (state.previewField == field) null else field
                        },
                        onSelectForm = { form -> state.selectForm(form) },
                        onSelectMode = { mode -> state.write { it.copy(mode = mode) } },
                    )
                    LunoExpandableContent(expanded = previewField != null) {
                        adjustField?.let { field ->
                            Box(modifier = Modifier.padding(top = ListSpacing)) {
                                NotificationPreviewAdjustCard(state, placeholders, field)
                            }
                        }
                    }
                }
            }
            NotificationPresetSections.visible(style, channelKinds, state.formId).forEach { spec ->
                when (spec.id) {
                    NotificationPresetSectionId.Name -> presetNameSection(state, usage)
                    NotificationPresetSectionId.Mode -> presetModeSection(state, placeholders)
                    NotificationPresetSectionId.Icon -> presetIconSection(state)
                    NotificationPresetSectionId.Behavior -> presetBehaviorSection(state, placeholders)
                    NotificationPresetSectionId.Live -> presetLiveSection(state, placeholders)
                    NotificationPresetSectionId.Aggregation -> presetAggregationSection(state)
                    NotificationPresetSectionId.IslandBasic -> presetIslandBasicSection(state)
                    NotificationPresetSectionId.IslandLayout -> presetIslandLayoutSection(state, placeholders)
                    NotificationPresetSectionId.IslandSmall -> presetIslandSmallSection(state, placeholders)
                    NotificationPresetSectionId.IslandColor -> presetIslandColorSection(state)
                    NotificationPresetSectionId.IslandExperiments -> presetIslandExperimentsSection(state, placeholders)
                }
            }
        }
    }
}

private fun NotificationStyle.iconPaths(): Set<String> = buildSet {
    iconPath?.let { add(it) }
    actions.slots.forEach { slot -> slot.iconPath?.let { add(it) } }
    actions.presetActions.forEach { action -> action.iconPath?.let { add(it) } }
}

/** 深链到系统的通道通知设置；拿不到具体通道时退回应用通知设置。 */
internal fun openChannelSettings(context: android.content.Context, kind: NotificationKind) {
    val channel = runCatching {
        hunoia.luno.capability.notify.LunoNotifier.get(context.applicationContext).channelId(kind)
    }.getOrNull()
    val opened = runCatching {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channel)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
