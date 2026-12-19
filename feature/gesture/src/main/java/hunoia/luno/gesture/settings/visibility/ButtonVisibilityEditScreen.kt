package hunoia.luno.gesture.settings.visibility

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.VisibilityCapsule
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.config.model.VisibilityScreen
import hunoia.luno.config.model.VisibilityTargetMode
import hunoia.luno.config.model.VisibilityTargets
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GlobalGestureZone
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.domain.action.ActionLibrary
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.gesture.settings.global.globalZoneLabel
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityText.label
import hunoia.luno.ui.component.actions.actionText
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditPageGuard
import hunoia.luno.ui.component.row.LunoSelectableRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.AppPickerRequest
import hunoia.luno.ui.component.sheet.AppPickerSlot
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.navigation.actions.ConsumeAppPickerResult
import hunoia.luno.ui.navigation.actions.ConsumePickedAction
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlinx.coroutines.launch
import java.util.UUID
import hunoia.luno.gesture.R as GestureR

@Composable
fun ButtonVisibilityEditScreen(
    profileId: String,
    onBack: () -> Unit,
    /** 应用选择器由 `:app` 注入（与动作库 / 链接设置同一插槽）。 */
    appPicker: AppPickerSlot? = null,
    /**
     * 挑选触发动作：只挑一个动作回传本页草稿，不写配置（选择页是独立路由，
     * 结果写在当前 entry 的 [resultKey] 上，回页由 [ConsumePickedAction] 消费）。
     */
    onPickTriggerAction: (token: String, resultKey: String) -> Unit = { _, _ -> },
    /**
     * 挑选胶囊的点击动作：按「只挑一个动作」起选择页，结果写在调用方 entry 的
     * [resultKey] 上，回页由 [ConsumePickedAction] 消费。
     */
    onPickCapsuleAction: (token: String, resultKey: String) -> Unit = { _, _ -> },
    /** 保存后通知宿主：只有配了胶囊时才需要拉起结果胶囊的常驻宿主。 */
    onSaved: (hasCapsule: Boolean) -> Unit = {},
) {
    val initial by GestureConfig.initial.collectAsStateWithLifecycle(initialValue = GestureConfig.latestInitial())
    val buttons by GestureConfig.buttons.collectAsStateWithLifecycle(initialValue = GestureConfig.latestButtons())
    val globalGesture by GestureConfig.globalGesture.collectAsStateWithLifecycle(
        initialValue = GestureConfig.latestGlobalGesture(),
    )
    val librarySettings by ActionLibrary.settings.collectAsStateWithLifecycle(
        initialValue = ActionLibrary.latestSettings(),
    )
    val scope = rememberCoroutineScope()
    val isNew = profileId == NEW_VISIBILITY_PROFILE_ID
    // 新建流程也只在点保存时才写入配置；动作选择页只把结果回传到草稿，
    // 不提前落盘，避免未保存场景出现在列表或已有场景被顺带写入。
    // activeId / draft / baseline / loaded 必须 saveable：跳动作选择页会销毁本页组合，
    // 返回后按原 uuid 恢复草稿与未保存判定；loaded=true 挡掉配置重载覆盖草稿。
    val activeId = rememberSaveable { if (isNew) UUID.randomUUID().toString() else profileId }
    var draft by rememberSaveable(stateSaver = VisibilityProfileSaver) {
        mutableStateOf<VisibilityProfile?>(null)
    }
    var baseline by rememberSaveable(stateSaver = VisibilityProfileSaver) {
        mutableStateOf<VisibilityProfile?>(null)
    }
    var loaded by rememberSaveable(profileId) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showScreenPicker by remember { mutableStateOf(false) }
    var showEffectPicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showCooldownPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    // 胶囊 sheet 跨「挑点击动作」的选择页存活：回来时自动重开。
    var showCapsuleSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(activeId, initial.buttonVisibility.profiles) {
        if (loaded) return@LaunchedEffect
        val profile = if (isNew) {
            VisibilityProfile(id = activeId)
        } else {
            initial.buttonVisibility.profiles.find { it.id == activeId } ?: return@LaunchedEffect
        }
        draft = profile
        baseline = profile
        loaded = true
    }

    val current = draft
    if (current == null) {
        // 配置未加载完靠上面 LaunchedEffect 的「继续等」规避；真正落到这里说明场景已被删。
        LunoPage(
            title = stringResource(
                if (isNew) GestureR.string.button_visibility_new else GestureR.string.button_visibility_edit,
            ),
            onBack = onBack,
        ) {
            list(state = rememberLazyListState()) {
                lazy {
                    item(key = "missing") {
                        EmptyState(
                            message = stringResource(GestureR.string.button_visibility_missing),
                            icon = LunoIcons.Visibility,
                        )
                    }
                }
            }
        }
        return
    }

    // 应用选择器回传：选择器是独立导航路由（统一页面切换动画），push 时本页组合被销毁、
    // 草稿靠 rememberSaveable 存活；结果经本 entry 的 savedStateHandle 回传，回页时消费一次。
    ConsumeAppPickerResult { result ->
        draft = draft?.copy(packageNames = result.packageNames.toSet())
    }

    // 胶囊点击动作回传：选择页是独立路由，结果写在当前 entry 的 savedStateHandle，
    // 回页消费一次；sheet 用 rememberSaveable，回来时自动重开。
    ConsumePickedAction(CAPSULE_ACTION_RESULT) { action ->
        draft = draft?.let { it.copy(capsule = it.capsule?.copy(clickAction = action)) }
    }

    // 触发动作只回填草稿，不写配置；保存按钮统一提交整份场景。
    ConsumePickedAction(TRIGGER_ENTER_ACTION_RESULT) { action ->
        draft = draft?.let { it.copy(enterActions = it.enterActions + action) }
    }
    ConsumePickedAction(TRIGGER_EXIT_ACTION_RESULT) { action ->
        draft = draft?.let { it.copy(exitActions = it.exitActions + action) }
    }

    fun pickCapsuleAction() {
        onPickCapsuleAction(
            UUID.randomUUID().toString(),
            CAPSULE_ACTION_RESULT,
        )
    }

    fun pickTriggerAction(resultKey: String) {
        onPickTriggerAction(UUID.randomUUID().toString(), resultKey)
    }

    // 启用了胶囊就必须有文案：结果胶囊行只显示一行，空文案等于弹了个空白条。
    val capsuleValid = current.capsule?.let { it.text.isNotBlank() } ?: true
    val dirty = baseline != null && current != baseline
    val editGuard = rememberEditPageGuard(
        dirty = dirty,
        enabled = !saving,
        onBack = onBack,
    )

    fun save() {
        if (saving) return
        saving = true
        val profile = current
        val hasCapsule = profile.capsule != null
        scope.launch {
            try {
                GestureConfig.updateInitial { settings ->
                    val profiles = settings.buttonVisibility.profiles
                    val index = profiles.indexOfFirst { it.id == profile.id }
                    val next = if (index >= 0) {
                        profiles.toMutableList().also { it[index] = profile }
                    } else {
                        profiles + profile
                    }
                    settings.copy(buttonVisibility = settings.buttonVisibility.copy(profiles = next))
                }
                onSaved(hasCapsule)
                onBack()
            } finally {
                saving = false
            }
        }
    }

    fun delete() {
        val id = current.id
        scope.launch {
            GestureConfig.updateInitial { settings ->
                settings.copy(
                    buttonVisibility = settings.buttonVisibility.copy(
                        profiles = settings.buttonVisibility.profiles.filterNot { it.id == id },
                    ),
                )
            }
            onBack()
        }
    }

    EditDiscardDialog(editGuard)
    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(GestureR.string.button_visibility_delete_title),
            text = stringResource(GestureR.string.button_visibility_delete_text),
            destructive = true,
            onDismissRequest = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                delete()
            },
        )
    }

    LunoPage(
        title = stringResource(
            if (isNew) GestureR.string.button_visibility_new else GestureR.string.button_visibility_edit,
        ),
        onBack = editGuard.guardedBack,
        actions = {
            if (!isNew) {
                LunoIconButton(
                    icon = LunoIcons.Delete,
                    contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { if (!saving) showDeleteConfirm = true },
                )
            }
            LunoIconButton(
                icon = LunoIcons.Check,
                contentDescription = stringResource(hunoia.luno.design.R.string.save),
                enabled = capsuleValid && !saving,
                onClick = { save() },
            )
        },
        sheets = {
            if (showAppPicker) {
                val picker = appPicker
                if (picker == null) {
                    showAppPicker = false
                } else {
                    picker(
                        AppPickerRequest(
                            selectedPackageNames = current.packageNames.toList(),
                            selectedUserId = null,
                            // 可见性规则是多选，需要底部确认按钮
                            confirmOnSelect = false,
                            onDismiss = { showAppPicker = false },
                            onConfirm = { selected ->
                                draft = current.copy(packageNames = selected.toSet())
                                showAppPicker = false
                            },
                            onSelect = null,
                        ),
                    )
                }
            }
            if (showScreenPicker) {
                LunoSheet(
                    onDismissRequest = { showScreenPicker = false },
                    title = stringResource(GestureR.string.button_visibility_screens),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        group {
                            val screens = VisibilityScreen.entries
                            screens.forEach { screen ->
                                selectableRow(
                                    title = screen.label(),
                                    selected = screen in current.screens,
                                    onSelectedChange = { checked ->
                                        draft = current.copy(
                                            screens = if (checked) {
                                                current.screens + screen
                                            } else {
                                                current.screens - screen
                                            },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (showEffectPicker) {
                LunoSheet(
                    onDismissRequest = { showEffectPicker = false },
                    title = stringResource(GestureR.string.button_visibility_visible),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        // 三态：null = 本场景不改显隐（纯动作场景），true/false = 显示 / 隐藏。
                        val effects = listOf(
                            null to stringResource(GestureR.string.button_visibility_effect_none),
                            true to stringResource(GestureR.string.button_visibility_summary_show),
                            false to stringResource(GestureR.string.button_visibility_summary_hide),
                        )
                        group {
                            effects.forEach { (effect, label) ->
                                selectableRow(
                                    title = label,
                                    selected = current.visible == effect,
                                    singleSelect = true,
                                    onSelectedChange = {
                                        draft = current.copy(visible = effect)
                                        showEffectPicker = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (showTargetPicker) {
                TargetPickerSheet(
                    current = current,
                    buttons = buttons,
                    zones = globalGesture.zones,
                    onDismissRequest = { showTargetPicker = false },
                    onModeChange = { draft = current.copy(mode = it) },
                    onTargetToggle = { id, checked ->
                        draft = current.copy(
                            targetIds = if (checked) {
                                current.targetIds + id
                            } else {
                                current.targetIds - id
                            },
                        )
                    },
                )
            }
            if (showCooldownPicker) {
                LunoSheet(
                    onDismissRequest = { showCooldownPicker = false },
                    title = stringResource(GestureR.string.button_visibility_trigger_cooldown),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        val options = listOf(0, 1, 3, 10, 30)
                        group {
                            options.forEach { seconds ->
                                selectableRow(
                                    title = cooldownLabel(seconds),
                                    selected = current.cooldownSeconds == seconds,
                                    singleSelect = true,
                                    onSelectedChange = {
                                        draft = current.copy(cooldownSeconds = seconds)
                                        showCooldownPicker = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (showCapsuleSheet) {
                VisibilityCapsuleSheet(
                    title = stringResource(GestureR.string.button_visibility_capsule_display),
                    capsule = current.capsule,
                    actionLibraryEntries = librarySettings.entries,
                    onChange = { capsule -> draft = current.copy(capsule = capsule) },
                    onPickClickAction = { pickCapsuleAction() },
                    onDismissRequest = { showCapsuleSheet = false },
                )
            }
        },
    ) {
        list(state = rememberLazyListState()) {
            lazy {
                item(key = "name") {
                    group {
                        inputRow(
                            label = stringResource(GestureR.string.button_visibility_name),
                            value = current.name,
                            placeholder = stringResource(GestureR.string.button_visibility_name_hint),
                            onValueChange = { draft = current.copy(name = it) },
                        )
                    }
                }
                item(key = "match") {
                    group(title = stringResource(GestureR.string.button_visibility)) {
                        row(
                            title = stringResource(GestureR.string.button_visibility_apps),
                            subtitle = if (current.packageNames.isEmpty()) {
                                stringResource(GestureR.string.button_visibility_any_app)
                            } else {
                                pluralStringResource(GestureR.plurals.button_visibility_apps_count, current.packageNames.size, current.packageNames.size)
                            },
                            onClick = { showAppPicker = true },
                        )
                        row(
                            title = stringResource(GestureR.string.button_visibility_screens),
                            subtitle = if (current.screens.isEmpty()) {
                                stringResource(GestureR.string.button_visibility_any_screen)
                            } else {
                                current.screens.map { it.label() }.joinToString(" / ")
                            },
                            onClick = { showScreenPicker = true },
                        )
                    }
                }
                item(key = "effect") {
                    group(title = stringResource(GestureR.string.button_visibility_target)) {
                        row(
                            title = stringResource(GestureR.string.button_visibility_visible),
                            subtitle = current.visible.label(),
                            onClick = { showEffectPicker = true },
                        )
                        row(
                            title = stringResource(GestureR.string.button_visibility_target),
                            subtitle = ButtonVisibilityText.targetSummary(current),
                            onClick = { showTargetPicker = true },
                        )
                    }
                }
                item(key = "capsule") {
                    group(title = stringResource(GestureR.string.button_visibility_capsule_group)) {
                        row(
                            icon = LunoIcons.Lightbulb,
                            title = stringResource(GestureR.string.button_visibility_capsule_display),
                            subtitle = capsuleSummary(current.capsule),
                            onClick = { showCapsuleSheet = true },
                        )
                    }
                }
                item(key = "trigger_enter") {
                    TriggerActionsGroup(
                        title = stringResource(GestureR.string.button_visibility_trigger_enter),
                        actions = current.enterActions,
                        libraryEntries = librarySettings.entries,
                        onAdd = { pickTriggerAction(TRIGGER_ENTER_ACTION_RESULT) },
                        onDelete = { index ->
                            draft = current.copy(
                                enterActions = current.enterActions.filterIndexed { i, _ -> i != index },
                            )
                        },
                    )
                }
                item(key = "trigger_exit") {
                    TriggerActionsGroup(
                        title = stringResource(GestureR.string.button_visibility_trigger_exit),
                        actions = current.exitActions,
                        libraryEntries = librarySettings.entries,
                        onAdd = { pickTriggerAction(TRIGGER_EXIT_ACTION_RESULT) },
                        onDelete = { index ->
                            draft = current.copy(
                                exitActions = current.exitActions.filterIndexed { i, _ -> i != index },
                            )
                        },
                    )
                }
                item(key = "trigger_cooldown") {
                    group(title = stringResource(GestureR.string.button_visibility_trigger)) {
                        row(
                            title = stringResource(GestureR.string.button_visibility_trigger_cooldown),
                            subtitle = cooldownLabel(current.cooldownSeconds),
                            onClick = { showCooldownPicker = true },
                        )
                    }
                }
            }
        }
    }
}

/** 触发动作组：已配动作行（行尾删除）+ 添加动作行；列表只进不出换动作 = 删了重加。 */
@Composable
private fun TriggerActionsGroup(
    title: String,
    actions: List<StoredAction>,
    libraryEntries: List<ActionLibraryEntry>,
    onAdd: () -> Unit,
    onDelete: (Int) -> Unit,
) {
    group(title = title) {
        actions.forEachIndexed { index, action ->
            row(
                title = actionText(action, emptyIfNone = false, actionLibraryEntries = libraryEntries),
                trailing = {
                    LunoIconButton(
                        icon = LunoIcons.Delete,
                        contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = { onDelete(index) },
                    )
                },
            )
        }
        row(
            icon = LunoIcons.Add,
            title = stringResource(GestureR.string.button_visibility_trigger_add),
            onClick = onAdd,
        )
    }
}

@Composable
private fun capsuleSummary(capsule: VisibilityCapsule?): String = when {
    capsule == null -> stringResource(GestureR.string.button_visibility_capsule_off)
    capsule.text.isBlank() -> stringResource(GestureR.string.button_visibility_capsule_off)
    else -> capsule.text
}

@Composable
private fun cooldownLabel(seconds: Int): String = when (seconds) {
    0 -> stringResource(GestureR.string.button_visibility_trigger_cooldown_off)
    else -> stringResource(GestureR.string.button_visibility_trigger_cooldown_seconds, seconds)
}

@Composable
private fun TargetPickerSheet(
    current: VisibilityProfile,
    buttons: List<GestureButton>,
    zones: List<GlobalGestureZone>,
    onDismissRequest: () -> Unit,
    onModeChange: (VisibilityTargetMode) -> Unit,
    onTargetToggle: (String, Boolean) -> Unit,
) {
    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(GestureR.string.button_visibility_target),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
                VisibilityTargetMode.ALL to stringResource(GestureR.string.button_visibility_target_all),
                VisibilityTargetMode.ONLY to stringResource(GestureR.string.button_visibility_target_only),
                VisibilityTargetMode.EXCEPT to stringResource(GestureR.string.button_visibility_target_except),
            )
            // 逃生口：sheet 内混排「模式单选 + 分区标题 + 目标多选」，组 DSL 不表达多段结构；
            // 列表与页脚按钮共用同一滚动区（门禁基线按文件保留 direct-lazy-column）。
            LazyColumn(
                contentPadding = PaddingValues(
                    top = SheetContentTopPadding,
                    bottom = ContentBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(SegmentedGap),
            ) {
                items(modes) { (mode, label) ->
                    LunoSelectableRow(
                        title = label,
                        selected = current.mode == mode,
                        singleSelect = true,
                        onSelectedChange = { onModeChange(mode) },
                    )
                }
                if (current.mode != VisibilityTargetMode.ALL) {
                    item(key = "targets_title") {
                        Text(
                            text = stringResource(GestureR.string.button_visibility_target),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = PageGutter),
                        )
                    }
                    item(key = "float_ball") {
                        LunoSelectableRow(
                            title = stringResource(GestureR.string.button_visibility_target_float_ball),
                            selected = VisibilityTargets.FLOAT_BALL in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(VisibilityTargets.FLOAT_BALL, checked)
                            },
                        )
                    }
                    item(key = "notification_capsule") {
                        LunoSelectableRow(
                            title = stringResource(GestureR.string.button_visibility_target_notification_capsule),
                            selected = VisibilityTargets.NOTIFICATION_CAPSULE in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(VisibilityTargets.NOTIFICATION_CAPSULE, checked)
                            },
                        )
                    }
                    item(key = "result_capsule") {
                        LunoSelectableRow(
                            title = stringResource(GestureR.string.button_visibility_target_result_capsule),
                            selected = VisibilityTargets.RESULT_CAPSULE in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(VisibilityTargets.RESULT_CAPSULE, checked)
                            },
                        )
                    }
                    item(key = "zones_title") {
                        Text(
                            text = stringResource(GestureR.string.button_visibility_target_zones),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = PageGutter),
                        )
                    }
                    itemsIndexed(zones, key = { _, zone -> zone.id }) { index, zone ->
                        LunoSelectableRow(
                            title = globalZoneLabel(zone, index),
                            selected = zone.id in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(zone.id, checked)
                            },
                        )
                    }
                    items(buttons) { button ->
                        LunoSelectableRow(
                            title = button.name.ifBlank { button.id },
                            selected = button.id in current.targetIds,
                            onSelectedChange = { checked -> onTargetToggle(button.id, checked) },
                        )
                    }
                }
            }
        }
    }
}

/** 胶囊点击动作回传的 SavedStateHandle 键。 */
private const val CAPSULE_ACTION_RESULT = "capsule_action_result"

/** 进入 / 退出场景的触发动作回传键（动作选择页只回传，不写配置）。 */
private const val TRIGGER_ENTER_ACTION_RESULT = "visibility_trigger_enter_action_result"
private const val TRIGGER_EXIT_ACTION_RESULT = "visibility_trigger_exit_action_result"

// 草稿的 rememberSaveable Saver：应用选择器是独立导航路由（统一页面切换动画），
// push 时本页组合被销毁，草稿靠它跨销毁存活；回页后经 ConsumeAppPickerResult 还原。
private val VisibilityProfileSaver = Saver<VisibilityProfile?, String>(
    save = { it?.let { profile -> JsonSerializer.encodeToString(profile) } ?: "" },
    restore = {
        if (it.isEmpty()) {
            null
        } else {
            runCatching { JsonSerializer.decodeFromString<VisibilityProfile>(it) }.getOrNull()
        }
    },
)
