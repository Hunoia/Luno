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
import hunoia.luno.config.model.GestureButton
import hunoia.luno.config.model.GlobalGestureZone
import hunoia.luno.config.model.VisibilityCapsule
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.config.model.VisibilityScreen
import hunoia.luno.config.model.VisibilityTargetMode
import hunoia.luno.config.model.VisibilityTargets
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.domain.action.ActionLibrary
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.gesture.R
import hunoia.luno.gesture.settings.global.globalZoneLabel
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityText.label
import hunoia.luno.ui.component.actionText
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoSelectableRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.AppPickerRequest
import hunoia.luno.ui.component.sheet.AppPickerSlot
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.navigation.ConsumeAppPickerResult
import hunoia.luno.ui.navigation.ConsumePickedAction
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ButtonVisibilityEditScreen(
    profileId: String,
    onBack: () -> Unit,
    /** 应用选择器由 `:app` 注入（与动作库 / 链接设置同一插槽）。 */
    appPicker: AppPickerSlot? = null,
    /** 挑选触发动作：先落盘草稿再导航，调用方起动作选择页（visibilityProfile 槽）。 */
    onPickTriggerAction: (profileId: String, enter: Boolean) -> Unit = { _, _ -> },
    /**
     * 挑选胶囊的点击动作：按「只挑一个动作」起选择页，结果写在调用方 entry 的
     * [resultKey] 上，回页由 [ConsumePickedAction] 消费。
     */
    onPickCapsuleAction: (enter: Boolean, token: String, resultKey: String) -> Unit = { _, _, _ -> },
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
    // 新建流程：添加触发动作前会把草稿落盘，返回后按这个真实 id 找回配置；
    // 路由参数仍是 "new"，不能拿它当查找键。
    // activeId / persisted 必须 saveable：跳动作选择页会销毁本页组合，返回时
    // remember 会重新生成 uuid、persisted 归零 → 起一份空白新草稿，保存后与
    // 先前落盘的那条并存（列表里多出重复场景）。saveable 后按原 uuid 从配置
    // 流找回草稿，写回与保存都落在同一条上。
    // draft / loaded 也 saveable：应用选择器（AppPicker 路由）push 时会销毁本页组合，
    // 返回后靠它们恢复未落盘的编辑——loaded=true 挡掉 LaunchedEffect 的配置重载
    // （否则配置里的旧值会把恢复的草稿覆盖回去）。
    val activeId = rememberSaveable { if (isNew) UUID.randomUUID().toString() else profileId }
    var persisted by rememberSaveable { mutableStateOf(!isNew) }
    var draft by rememberSaveable(stateSaver = VisibilityProfileSaver) {
        mutableStateOf<VisibilityProfile?>(null)
    }
    var loaded by rememberSaveable(profileId) { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showScreenPicker by remember { mutableStateOf(false) }
    var showEffectPicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showCooldownPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    // 胶囊 sheet 跨「挑点击动作」的选择页存活：回来时自动重开。一个状态表达两个方向，
    // 既省状态数（StateScatter 门禁）也不会同时开两个 sheet。
    var capsuleSheet by rememberSaveable { mutableStateOf<CapsuleSheetTarget?>(null) }

    LaunchedEffect(activeId, initial.buttonVisibility.profiles, persisted) {
        if (loaded) return@LaunchedEffect
        if (!persisted) {
            // 未落盘的新草稿：直接以空场景起稿，保存 / 添加动作时才写配置。
            draft = VisibilityProfile(id = activeId)
            loaded = true
            return@LaunchedEffect
        }
        val existing = initial.buttonVisibility.profiles.find { it.id == activeId }
        if (existing != null) {
            draft = existing
            loaded = true
        }
        // persisted 且还没在配置里出现：配置流尚未就绪，继续等下一帧。
    }

    val current = draft
    if (current == null) {
        // 配置未加载完靠上面 LaunchedEffect 的「继续等」规避；真正落到这里说明场景已被删。
        LunoPage(
            title = stringResource(
                if (isNew) R.string.button_visibility_new else R.string.button_visibility_edit,
            ),
            onBack = onBack,
        ) {
            list(state = rememberLazyListState()) {
                lazy {
                    item(key = "missing") {
                        EmptyState(
                            message = stringResource(R.string.button_visibility_missing),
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
        draft = current.copy(packageNames = result.packageNames.toSet())
    }

    // 胶囊点击动作回传：选择页是独立路由，结果写在当前 entry 的 savedStateHandle，
    // 回页消费一次；sheet 用 rememberSaveable，回来时自动重开。
    ConsumePickedAction(CAPSULE_ACTION_RESULT_ENTER) { action ->
        draft = current.copy(enterCapsule = current.enterCapsule?.copy(clickAction = action))
    }
    ConsumePickedAction(CAPSULE_ACTION_RESULT_EXIT) { action ->
        draft = current.copy(exitCapsule = current.exitCapsule?.copy(clickAction = action))
    }

    fun pickCapsuleAction(enter: Boolean) {
        onPickCapsuleAction(
            enter,
            UUID.randomUUID().toString(),
            if (enter) CAPSULE_ACTION_RESULT_ENTER else CAPSULE_ACTION_RESULT_EXIT,
        )
    }

    // 启用了胶囊就必须有文案：结果胶囊行只显示一行，空文案等于弹了个空白条。
    val capsuleValid = listOfNotNull(current.enterCapsule, current.exitCapsule)
        .all { it.text.isNotBlank() }

    /** 落盘当前草稿后执行 [onDone]；添加触发动作前也走这里，保证选择页写回能找到场景。 */
    fun persistDraft(onDone: () -> Unit) {
        val profile = current
        scope.launch {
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
            persisted = true
            onDone()
        }
    }

    fun save() {
        val hasCapsule = current.enterCapsule != null || current.exitCapsule != null
        persistDraft {
            onSaved(hasCapsule)
            onBack()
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

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.button_visibility_delete_title),
            text = stringResource(R.string.button_visibility_delete_text),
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
            if (isNew) R.string.button_visibility_new else R.string.button_visibility_edit,
        ),
        onBack = onBack,
        actions = {
            if (!isNew || persisted) {
                LunoIconButton(
                    icon = LunoIcons.Delete,
                    contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showDeleteConfirm = true },
                )
            }
            LunoIconButton(
                icon = LunoIcons.Check,
                contentDescription = stringResource(hunoia.luno.design.R.string.save),
                enabled = capsuleValid,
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
                    title = stringResource(R.string.button_visibility_screens),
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
                    title = stringResource(R.string.button_visibility_visible),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        // 三态：null = 本场景不改显隐（纯动作场景），true/false = 显示 / 隐藏。
                        val effects = listOf(
                            null to stringResource(R.string.button_visibility_effect_none),
                            true to stringResource(R.string.button_visibility_summary_show),
                            false to stringResource(R.string.button_visibility_summary_hide),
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
                    title = stringResource(R.string.button_visibility_trigger_cooldown),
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
            when (capsuleSheet) {
                CapsuleSheetTarget.ENTER -> VisibilityCapsuleSheet(
                    title = stringResource(R.string.button_visibility_capsule_enter),
                    capsule = current.enterCapsule,
                    actionLibraryEntries = librarySettings.entries,
                    onChange = { capsule -> draft = current.copy(enterCapsule = capsule) },
                    onPickClickAction = { pickCapsuleAction(enter = true) },
                    onDismissRequest = { capsuleSheet = null },
                )

                CapsuleSheetTarget.EXIT -> VisibilityCapsuleSheet(
                    title = stringResource(R.string.button_visibility_capsule_exit),
                    capsule = current.exitCapsule,
                    actionLibraryEntries = librarySettings.entries,
                    onChange = { capsule -> draft = current.copy(exitCapsule = capsule) },
                    onPickClickAction = { pickCapsuleAction(enter = false) },
                    onDismissRequest = { capsuleSheet = null },
                )

                null -> Unit
            }
        },
    ) {
        list(state = rememberLazyListState()) {
            lazy {
                item(key = "name") {
                    group {
                        inputRow(
                            label = stringResource(R.string.button_visibility_name),
                            value = current.name,
                            placeholder = stringResource(R.string.button_visibility_name_hint),
                            onValueChange = { draft = current.copy(name = it) },
                        )
                    }
                }
                item(key = "match") {
                    group(title = stringResource(R.string.button_visibility)) {
                        row(
                            title = stringResource(R.string.button_visibility_apps),
                            subtitle = if (current.packageNames.isEmpty()) {
                                stringResource(R.string.button_visibility_any_app)
                            } else {
                                pluralStringResource(R.plurals.button_visibility_apps_count, current.packageNames.size, current.packageNames.size)
                            },
                            onClick = { showAppPicker = true },
                        )
                        row(
                            title = stringResource(R.string.button_visibility_screens),
                            subtitle = if (current.screens.isEmpty()) {
                                stringResource(R.string.button_visibility_any_screen)
                            } else {
                                current.screens.map { it.label() }.joinToString(" / ")
                            },
                            onClick = { showScreenPicker = true },
                        )
                    }
                }
                item(key = "effect") {
                    group(title = stringResource(R.string.button_visibility_target)) {
                        row(
                            title = stringResource(R.string.button_visibility_visible),
                            subtitle = current.visible.label(),
                            onClick = { showEffectPicker = true },
                        )
                        row(
                            title = stringResource(R.string.button_visibility_target),
                            subtitle = ButtonVisibilityText.targetSummary(current),
                            onClick = { showTargetPicker = true },
                        )
                    }
                }
                item(key = "capsule") {
                    group(title = stringResource(R.string.button_visibility_capsule_group)) {
                        row(
                            icon = LunoIcons.Lightbulb,
                            title = stringResource(R.string.button_visibility_capsule_enter),
                            subtitle = capsuleSummary(current.enterCapsule),
                            onClick = { capsuleSheet = CapsuleSheetTarget.ENTER },
                        )
                        row(
                            icon = LunoIcons.Lightbulb,
                            title = stringResource(R.string.button_visibility_capsule_exit),
                            subtitle = capsuleSummary(current.exitCapsule),
                            onClick = { capsuleSheet = CapsuleSheetTarget.EXIT },
                        )
                    }
                }
                item(key = "trigger_enter") {
                    TriggerActionsGroup(
                        title = stringResource(R.string.button_visibility_trigger_enter),
                        actions = current.enterActions,
                        libraryEntries = librarySettings.entries,
                        onAdd = { persistDraft { onPickTriggerAction(current.id, true) } },
                        onDelete = { index ->
                            draft = current.copy(
                                enterActions = current.enterActions.filterIndexed { i, _ -> i != index },
                            )
                        },
                    )
                }
                item(key = "trigger_exit") {
                    TriggerActionsGroup(
                        title = stringResource(R.string.button_visibility_trigger_exit),
                        actions = current.exitActions,
                        libraryEntries = librarySettings.entries,
                        onAdd = { persistDraft { onPickTriggerAction(current.id, false) } },
                        onDelete = { index ->
                            draft = current.copy(
                                exitActions = current.exitActions.filterIndexed { i, _ -> i != index },
                            )
                        },
                    )
                }
                item(key = "trigger_cooldown") {
                    group(title = stringResource(R.string.button_visibility_trigger)) {
                        row(
                            title = stringResource(R.string.button_visibility_trigger_cooldown),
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
            title = stringResource(R.string.button_visibility_trigger_add),
            onClick = onAdd,
        )
    }
}

@Composable
private fun capsuleSummary(capsule: VisibilityCapsule?): String = when {
    capsule == null -> stringResource(R.string.button_visibility_capsule_off)
    capsule.text.isBlank() -> stringResource(R.string.button_visibility_capsule_off)
    else -> capsule.text
}

@Composable
private fun cooldownLabel(seconds: Int): String = when (seconds) {
    0 -> stringResource(R.string.button_visibility_trigger_cooldown_off)
    else -> stringResource(R.string.button_visibility_trigger_cooldown_seconds, seconds)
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
        title = stringResource(R.string.button_visibility_target),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
                VisibilityTargetMode.ALL to stringResource(R.string.button_visibility_target_all),
                VisibilityTargetMode.ONLY to stringResource(R.string.button_visibility_target_only),
                VisibilityTargetMode.EXCEPT to stringResource(R.string.button_visibility_target_except),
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
                            text = stringResource(R.string.button_visibility_target),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = PageGutter),
                        )
                    }
                    item(key = "float_ball") {
                        LunoSelectableRow(
                            title = stringResource(R.string.button_visibility_target_float_ball),
                            selected = VisibilityTargets.FLOAT_BALL in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(VisibilityTargets.FLOAT_BALL, checked)
                            },
                        )
                    }
                    item(key = "notification_capsule") {
                        LunoSelectableRow(
                            title = stringResource(R.string.button_visibility_target_notification_capsule),
                            selected = VisibilityTargets.NOTIFICATION_CAPSULE in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(VisibilityTargets.NOTIFICATION_CAPSULE, checked)
                            },
                        )
                    }
                    item(key = "result_capsule") {
                        LunoSelectableRow(
                            title = stringResource(R.string.button_visibility_target_result_capsule),
                            selected = VisibilityTargets.RESULT_CAPSULE in current.targetIds,
                            onSelectedChange = { checked ->
                                onTargetToggle(VisibilityTargets.RESULT_CAPSULE, checked)
                            },
                        )
                    }
                    item(key = "zones_title") {
                        Text(
                            text = stringResource(R.string.button_visibility_target_zones),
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

/** 胶囊 sheet 当前编辑方向；null = 未打开。 */
private enum class CapsuleSheetTarget { ENTER, EXIT }

/** 胶囊点击动作回传的 SavedStateHandle 键：进入 / 退出各用各的，避免串写。 */
private const val CAPSULE_ACTION_RESULT_ENTER = "capsule_action_result_enter"
private const val CAPSULE_ACTION_RESULT_EXIT = "capsule_action_result_exit"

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
