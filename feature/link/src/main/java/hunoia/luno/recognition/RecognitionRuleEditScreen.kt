package hunoia.luno.recognition

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.action.model.Action
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.actions.library.IconPickerSheet
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.recognition.LedgerDelivery
import hunoia.luno.config.model.recognition.LedgerTapAction
import hunoia.luno.config.model.recognition.LinkMatchType
import hunoia.luno.config.model.recognition.LinkMissMode
import hunoia.luno.config.model.recognition.RecognitionBuiltin
import hunoia.luno.config.model.recognition.RecognitionDisplay
import hunoia.luno.config.model.recognition.RecognitionLedgerSpec
import hunoia.luno.config.model.recognition.RecognitionMatch
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.recognition.RecognitionRule
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.config.model.recognition.RecognitionSource
import hunoia.luno.config.model.recognition.removeRule
import hunoia.luno.config.model.recognition.upsertRule
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.isCapturedInputText
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.link.Links
import hunoia.luno.link.R
import hunoia.luno.runtime.recognition.LinkUrls
import hunoia.luno.runtime.recognition.RecognitionInput
import hunoia.luno.runtime.recognition.RecognizedItem
import hunoia.luno.runtime.recognition.Recognizer
import hunoia.luno.runtime.recognition.parseLedgerAmountMinor
import hunoia.luno.ui.component.IconRasterizer
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.AppPickerRequest
import hunoia.luno.ui.component.sheet.AppPickerSlot
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.IconPacks
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.navigation.actions.ConsumeAppPickerResult
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 识别规则编辑页：ruleId 为空 = 新增。
 *
 * 一页写清三段：**输入（来源）→ 匹配（正则 / 链接）→ 输出（内置 / 动作）**。
 * 校验只认识别器自己的 [RecognitionRule.isValid] 与正则可编译性，不另写一套判定。
 */
@Composable
fun RecognitionRuleEditScreen(
    ruleId: String,
    prefillPattern: String = "",
    onBack: () -> Unit,
    /** 应用选择器由 `:app` 注入，避免识别器页面依赖搜索 / 权限模块。 */
    appPicker: AppPickerSlot? = null,
    /**
     * 动作选择器：起选择页并返回本次挑选的 token（null = 起不来）。
     * 选中结果由调用方经 [subscribePickedAction] 监听 token 对应的事件后回填。
     */
    actionPicker: ((Context) -> String?)? = null,
    /**
     * 订阅「本次挑选结果」的 Composable 钩子：由 `:app` 用 `Events.SubscribeEvent`
     * 实现（`feature:link` 不直接依赖事件总线与选择页 Activity）。
     */
    subscribePickedAction: (@Composable (token: String, onPicked: (StoredAction) -> Unit) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val facade = LocalFacades.current.recognitionSettings
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val notificationDisplay = advanced.notificationDisplay
    val ledgerConfig by LocalFacades.current.ledger.config.collectAsStateWithLifecycle(
        initialValue = LocalFacades.current.ledger.latest(),
    )
    val recognitionPlaceholders = RecognitionNotificationPlaceholders.placeholders
    val addMode = ruleId.isBlank()
    var snapshot by remember(ruleId) { mutableStateOf<RecognitionRule?>(null) }
    var missing by remember(ruleId) { mutableStateOf(false) }

    /**
     * 完整规则表：编辑页测试要按真实优先级跑整张表，而不是只跑当前草稿。
     * 走快照流而不是再存一份 remember 状态，避免页面状态继续发散。
     */
    val actionSettings by facade.actionSettings.collectAsStateWithLifecycle(initialValue = null)
    val allRules = actionSettings?.recognition?.rules.orEmpty()

    /** 全局浏览器偏好：不传的话「自动」解析可能与实际分发不一致。 */
    var browserPackage by remember(ruleId) { mutableStateOf("") }
    LaunchedEffect(ruleId) {
        val settings = facade.actionSettings.first()
        browserPackage = settings.recognition.browserPackage
        val existing = settings.recognition.rules.firstOrNull { it.id == ruleId }
        if (!addMode && existing == null) {
            missing = true
        } else {
            snapshot = existing ?: RecognitionRule(
                match = RecognitionMatch.Link(
                    matchType = LinkMatchType.CONTAINS,
                    pattern = prefillPattern,
                ),
                output = RecognitionOutput.Builtin(RecognitionBuiltin.OpenLink),
            )
        }
    }

    val initial = snapshot
    if (missing) {
        LunoPage(
            title = stringResource(R.string.recognition_rule_edit),
            onBack = onBack,
        ) {
            column {
                block {
                    EmptyState(message = stringResource(R.string.recognition_rule_missing))
                }
            }
        }
        return
    }
    if (initial == null) return

    var enabled by rememberSaveable(ruleId) { mutableStateOf(initial.enabled) }
    var name by rememberSaveable(ruleId) { mutableStateOf(initial.name) }
    var sources by rememberSaveable(ruleId, stateSaver = RecognitionSourcesSaver) {
        mutableStateOf(initial.sources)
    }
    var match by rememberSaveable(ruleId, stateSaver = RecognitionMatchSaver) {
        mutableStateOf(initial.match)
    }
    var output by rememberSaveable(ruleId, stateSaver = RecognitionOutputSaver) {
        mutableStateOf(initial.output)
    }
    var display by rememberSaveable(ruleId, stateSaver = RecognitionDisplaySaver) {
        mutableStateOf(initial.display)
    }
    var directPromptEnabled by rememberSaveable(ruleId, stateSaver = NullableBooleanSaver) {
        mutableStateOf(initial.directPromptEnabled)
    }
    var directPromptText by rememberSaveable(ruleId) { mutableStateOf(initial.directPromptText) }
    var directPromptIcon by rememberSaveable(ruleId, stateSaver = NullableStringSaver) {
        mutableStateOf(initial.directPromptIcon)
    }
    var titleInsert by remember(ruleId) { mutableStateOf<String?>(null) }
    var textInsert by remember(ruleId) { mutableStateOf<String?>(null) }
    var capsuleInsert by remember(ruleId) { mutableStateOf<String?>(null) }
    var promptInsert by remember(ruleId) { mutableStateOf<String?>(null) }
    var testText by rememberSaveable(ruleId) { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showIconPicker by remember { mutableStateOf(false) }

    // 应用选择器回传：选择器是独立导航路由（统一页面切换动画），push 时本页组合被销毁、
    // 草稿靠 rememberSaveable 存活；结果经本 entry 的 savedStateHandle 回传，回页时消费一次。
    ConsumeAppPickerResult { result ->
        val linkMatch = match as? RecognitionMatch.Link
        if (linkMatch != null) {
            match = linkMatch.copy(targetPackage = result.packageNames.firstOrNull().orEmpty())
        }
    }

    /** 本次「挑动作」的 token；非空时订阅事件回填 output。 */
    var pickedToken by remember(ruleId) { mutableStateOf<String?>(null) }

    val draft = initial.copy(
        enabled = enabled,
        name = name.trim(),
        sources = sources,
        match = match,
        output = output,
        display = display,
        directPromptEnabled = directPromptEnabled,
        directPromptText = directPromptText,
        directPromptIcon = directPromptIcon,
    )
    val regexError = when (val m = match) {
        is RecognitionMatch.Text -> m.pattern.isNotBlank() &&
            runCatching { Regex(m.pattern) }.isFailure

        is RecognitionMatch.Link ->
            m.matchType == LinkMatchType.REGEX &&
                m.pattern.isNotBlank() && runCatching { Regex(m.pattern) }.isFailure
    }
    val valid = !regexError && sources.isNotEmpty() && draft.isValid
    val dirty = draft != initial
    val guardedBack = { if (dirty) showDiscardConfirm = true else onBack() }

    fun save() {
        scope.launch {
            val iconPath = runCatching {
                withContext(Dispatchers.IO) {
                    resolvePromptIconPath(context, initial, draft)
                }
            }.getOrNull()
            if (draft.directPromptIcon?.isNotBlank() == true && iconPath == null) {
                showToast(R.string.recognition_rule_icon_failed)
            }
            val finalRule = draft.copy(directPromptIconPath = iconPath)
            facade.updateRecognition { it.upsertRule(finalRule) }
            if (initial.directPromptIconPath != null && initial.directPromptIconPath != iconPath) {
                withContext(Dispatchers.IO) {
                    RecognitionIconFiles.delete(initial.directPromptIconPath)
                }
            }
            onBack()
        }
    }

    // 挑动作的结果回填：token 隔离本次挑选，取到即清空，避免后面同 token 事件重复生效。
    val token = pickedToken
    if (token != null && subscribePickedAction != null) {
        subscribePickedAction(token) { picked ->
            output = RecognitionOutput.Action(picked)
            pickedToken = null
        }
    }

    LunoPage(
        title = stringResource(
            if (addMode) R.string.recognition_rule_add_title else R.string.recognition_rule_edit,
        ),
        onBack = guardedBack,
        actions = {
            if (!addMode) {
                PressIconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = LunoIcons.Delete.vector,
                        contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { if (valid) save() else showToast(R.string.recognition_rule_invalid) },
                    icon = LunoIcons.Save,
                    contentDescription = stringResource(hunoia.luno.design.R.string.save),
                    contentColor = if (valid) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        dialogs = {
            if (showDeleteConfirm) {
                ConfirmDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    title = stringResource(R.string.recognition_rule_delete_title),
                    text = stringResource(R.string.recognition_rule_delete_desc),
                    onConfirm = {
                        showDeleteConfirm = false
                        scope.launch {
                            facade.updateRecognition { it.removeRule(ruleId) }
                            withContext(Dispatchers.IO) {
                                RecognitionIconFiles.delete(initial.directPromptIconPath)
                            }
                            onBack()
                        }
                    },
                )
            }
            if (showDiscardConfirm) {
                ConfirmDialog(
                    onDismissRequest = { showDiscardConfirm = false },
                    title = stringResource(hunoia.luno.actions.R.string.action_library_discard_title),
                    text = stringResource(hunoia.luno.actions.R.string.action_library_discard_desc),
                    onConfirm = {
                        showDiscardConfirm = false
                        onBack()
                    },
                )
            }
        },
        sheets = {
            if (showIconPicker) {
                IconPickerSheet(
                    onDismissRequest = { showIconPicker = false },
                    onPick = { key ->
                        showIconPicker = false
                        directPromptIcon = key
                    },
                    currentKey = directPromptIcon,
                    defaultIcon = LunoIcons.Mark,
                )
            }
            if (showAppPicker) {
                val picker = appPicker
                val linkMatch = match as? RecognitionMatch.Link
                if (picker == null || linkMatch == null) {
                    showAppPicker = false
                } else {
                    picker(
                        AppPickerRequest(
                            selectedPackageNames = listOf(linkMatch.targetPackage),
                            selectedUserId = null,
                            onDismiss = { showAppPicker = false },
                            onConfirm = { packages ->
                                match = linkMatch.copy(
                                    targetPackage = packages.firstOrNull().orEmpty(),
                                )
                                showAppPicker = false
                            },
                            onSelect = null,
                        ),
                    )
                }
            }
        },
    ) {
        column {
            block {
                group {
                    switchRow(
                        title = stringResource(R.string.recognition_rule_enabled),
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                    )
                    inputRow(
                        label = stringResource(R.string.recognition_rule_name),
                        value = name,
                        onValueChange = { name = it },
                        placeholder = stringResource(R.string.recognition_rule_name_hint),
                    )
                }
            }
            block {
                group(
                    title = stringResource(R.string.recognition_rule_input_group),
                    subtitle = stringResource(R.string.recognition_rule_input_hint),
                ) {
                    item { _ ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val entries = RecognitionSource.entries
                            entries.chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { source ->
                                        PressFilterChip(
                                            selected = source in sources,
                                            onClick = {
                                                sources = if (source in sources) {
                                                    sources - source
                                                } else {
                                                    sources + source
                                                }
                                            },
                                            label = { Text(stringResource(source.labelRes())) },
                                        )
                                    }
                                }
                            }
                            // 快捷：按规则类型一键取默认（文本规则不含外部 Intent、链接规则不含通知），
                            // 或者全选。手点五个 chip 的体验没必要保留。
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val defaults = when (match) {
                                    is RecognitionMatch.Link -> RecognitionSource.LinkDefault
                                    is RecognitionMatch.Text -> RecognitionSource.TextDefault
                                }
                                TextAction(
                                    text = stringResource(R.string.recognition_source_defaults),
                                    enabled = sources != defaults,
                                    onClick = { sources = defaults },
                                )
                                TextAction(
                                    text = stringResource(R.string.recognition_source_all),
                                    enabled = sources != RecognitionSource.Default,
                                    onClick = { sources = RecognitionSource.Default },
                                )
                            }
                        }
                    }
                }
            }
            block {
                group(title = stringResource(R.string.recognition_rule_match_group)) {
                    val isLink = match is RecognitionMatch.Link
                    dropdownRow(
                        title = stringResource(R.string.recognition_rule_match_kind),
                        subtitle = stringResource(R.string.recognition_rule_match_kind_hint),
                        options = listOf(
                            stringResource(R.string.recognition_rule_match_kind_text),
                            stringResource(R.string.recognition_rule_match_kind_link),
                        ),
                        selectedIndex = if (isLink) 1 else 0,
                        onSelect = { index ->
                            match = when {
                                index == 1 && !isLink -> RecognitionMatch.Link()
                                index == 0 && isLink -> RecognitionMatch.Text()
                                else -> match
                            }
                        },
                    )
                    when (val m = match) {
                        is RecognitionMatch.Text -> item { shape ->
                            LunoCardInput(
                                value = m.pattern,
                                onValueChange = { match = m.copy(pattern = it) },
                                label = stringResource(R.string.recognition_rule_pattern),
                                placeholder = stringResource(R.string.recognition_rule_pattern_hint),
                                supportingText = if (regexError) {
                                    stringResource(R.string.recognition_rule_regex_invalid)
                                } else {
                                    ""
                                },
                                isError = m.pattern.isBlank() || regexError,
                                singleLine = false,
                                minLines = 2,
                                shape = shape,
                            )
                        }

                        is RecognitionMatch.Link -> {
                            val matchOptions = listOf(
                                LinkMatchType.CONTAINS to stringResource(R.string.recognition_match_contains),
                                LinkMatchType.DOMAIN to stringResource(R.string.recognition_match_domain),
                                LinkMatchType.REGEX to stringResource(R.string.recognition_match_regex),
                                LinkMatchType.EXACT to stringResource(R.string.recognition_match_exact),
                            )
                            dropdownRow(
                                title = stringResource(R.string.recognition_rule_match_type),
                                subtitle = stringResource(R.string.recognition_rule_match_type_hint),
                                options = matchOptions.map { it.second },
                                selectedIndex = matchOptions.indexOfFirst { it.first == m.matchType }
                                    .coerceAtLeast(0),
                                onSelect = { index -> match = m.copy(matchType = matchOptions[index].first) },
                            )
                            item { shape ->
                                LunoCardInput(
                                    value = m.pattern,
                                    onValueChange = { match = m.copy(pattern = it) },
                                    label = stringResource(R.string.recognition_rule_pattern),
                                    placeholder = stringResource(R.string.recognition_rule_link_pattern_hint),
                                    supportingText = if (regexError) {
                                        stringResource(R.string.recognition_rule_regex_invalid)
                                    } else {
                                        ""
                                    },
                                    isError = regexError,
                                    singleLine = false,
                                    minLines = 2,
                                    shape = shape,
                                )
                            }
                            switchRow(
                                title = stringResource(R.string.recognition_rule_bare_domains),
                                subtitle = stringResource(R.string.recognition_rule_bare_domains_hint),
                                checked = m.allowBareDomains,
                                onCheckedChange = { match = m.copy(allowBareDomains = it) },
                            )
                            item { shape ->
                                LunoCardInput(
                                    value = m.effectiveExcludes.joinToString("\n"),
                                    onValueChange = { text ->
                                        match = m.copy(
                                            excludes = text.split('\n', ',', '，', ' ')
                                                .map { it.trim() }
                                                .filter { it.isNotEmpty() },
                                        )
                                    },
                                    label = stringResource(R.string.recognition_rule_exclude),
                                    placeholder = stringResource(R.string.recognition_rule_exclude_hint),
                                    singleLine = false,
                                    minLines = 3,
                                    shape = shape,
                                )
                            }
                        }
                    }
                }
            }
            block {
                group(title = stringResource(R.string.recognition_rule_output_group)) {
                    // 通知是「命中的事」发生在后台，没有「先显示再点」这一档：隐藏显示档那一行。
                    // 记账输出有自己的「落地方式」（直接/胶囊/通知确认），同样不显示全局 display。
                    val showDisplay = output !is RecognitionOutput.Notify && output !is RecognitionOutput.Ledger
                    val outputOptions = listOf(
                        R.string.recognition_output_copy,
                        R.string.recognition_output_copy_and_clear,
                        R.string.recognition_output_open_link,
                        R.string.recognition_output_share,
                        R.string.recognition_output_input_text,
                        R.string.recognition_output_action,
                        R.string.recognition_output_notify,
                        R.string.recognition_output_ledger,
                    )
                    dropdownRow(
                        title = stringResource(R.string.recognition_rule_output_kind),
                        options = outputOptions.map { stringResource(it) },
                        selectedIndex = when (val o = output) {
                            is RecognitionOutput.Builtin -> when (o.kind) {
                                RecognitionBuiltin.Copy -> 0
                                RecognitionBuiltin.CopyAndClear -> 1
                                RecognitionBuiltin.OpenLink -> 2
                                RecognitionBuiltin.Share -> 3
                            }

                            is RecognitionOutput.Action ->
                                if (o.action.isCapturedInputText()) 4 else 5

                            is RecognitionOutput.Notify -> 6

                            is RecognitionOutput.Ledger -> 7
                        },
                        onSelect = { index ->
                            if (index == 7) {
                                // 切到记账：正则匹配是金额来源；默认只开通知/剪贴板，
                                // 情景识别误记风险高，必须用户显式勾选。
                                if (match !is RecognitionMatch.Text) {
                                    match = RecognitionMatch.Text()
                                }
                                if (output !is RecognitionOutput.Ledger) {
                                    sources = setOf(RecognitionSource.Notification, RecognitionSource.Clipboard)
                                }
                                val spec = (output as? RecognitionOutput.Ledger)?.spec
                                    ?: RecognitionLedgerSpec(
                                        categoryId = ledgerConfig
                                            .activeCategories(LedgerDirection.EXPENSE)
                                            .firstOrNull()?.id.orEmpty(),
                                        accountId = ledgerConfig.activeAccounts().firstOrNull()?.id.orEmpty(),
                                    )
                                output = RecognitionOutput.Ledger(spec)
                            } else {
                                output = when (index) {
                                    0 -> RecognitionOutput.Builtin(RecognitionBuiltin.Copy)

                                    1 -> RecognitionOutput.Builtin(RecognitionBuiltin.CopyAndClear)

                                    2 -> RecognitionOutput.Builtin(RecognitionBuiltin.OpenLink)

                                    3 -> RecognitionOutput.Builtin(RecognitionBuiltin.Share)

                                    // 「输入到输入框」= accessibility.inputText 的捕获值形态；库条目里的输入文本走「执行动作」。
                                    4 -> if ((output as? RecognitionOutput.Action)
                                            ?.action?.isCapturedInputText() == true
                                    ) {
                                        output
                                    } else {
                                        RecognitionOutput.Action(
                                            StoredAction.of(
                                                Action.InputText.TYPE_ID,
                                                "text" to "%q",
                                            ),
                                        )
                                    }

                                    5 -> (output as? RecognitionOutput.Action)
                                        ?.takeIf { !it.action.isCapturedInputText() }
                                        ?: RecognitionOutput.Action(StoredAction(typeId = ""))

                                    6 -> (output as? RecognitionOutput.Notify)
                                        ?: RecognitionOutput.Notify()

                                    else -> output
                                }
                            }
                        },
                    )
                    when (val o = output) {
                        is RecognitionOutput.Builtin -> item { shape ->
                            RecognitionHintRow(
                                text = stringResource(o.kind.hintRes()),
                                shape = shape,
                            )
                        }

                        is RecognitionOutput.Notify -> {
                            // 通知预设：跟随识别类型，或引用任意预设。预设是整套样式，
                            // 已删除时回退识别类型（不是 default）。
                            val selectedPreset = o.spec.presetId?.let(notificationDisplay::preset)
                            val followPreset = notificationDisplay.presetFor(NotificationKind.RECOGNITION)
                            val effectivePreset = selectedPreset ?: followPreset
                            val presetOptions = listOf(
                                stringResource(R.string.recognition_notify_preset_follow),
                            ) + notificationDisplay.presets.map { it.name }
                            val presetIndex = if (o.spec.presetId == null) {
                                0
                            } else {
                                notificationDisplay.presets
                                    .indexOfFirst { it.id == o.spec.presetId }
                                    .plus(1)
                                    .coerceAtLeast(0)
                            }
                            val presetSubtitle = when {
                                o.spec.presetId != null && selectedPreset == null ->
                                    stringResource(R.string.recognition_notify_preset_deleted)

                                o.spec.presetId == null -> stringResource(
                                    R.string.recognition_notify_preset_following,
                                    recognitionModeLabel(effectivePreset.style.mode),
                                    effectivePreset.name,
                                )

                                else -> stringResource(
                                    R.string.recognition_notify_preset_value,
                                    recognitionModeLabel(effectivePreset.style.mode),
                                    effectivePreset.name,
                                )
                            }
                            dropdownRow(
                                title = stringResource(R.string.recognition_notify_preset),
                                subtitle = presetSubtitle,
                                options = presetOptions,
                                selectedIndex = presetIndex,
                                onSelect = { index ->
                                    val newPresetId = if (index == 0) {
                                        null
                                    } else {
                                        notificationDisplay.presets.getOrNull(index - 1)?.id
                                    }
                                    output = RecognitionOutput.Notify(
                                        o.spec.copy(presetId = newPresetId),
                                    )
                                },
                            )
                            if (o.spec.presetId != null && selectedPreset?.style?.hasContentTemplates == true) {
                                item { shape ->
                                    RecognitionHintRow(
                                        text = stringResource(
                                            R.string.recognition_notify_preset_template_warning,
                                        ),
                                        shape = shape,
                                    )
                                }
                            }
                            inputRow(
                                label = stringResource(R.string.recognition_notify_title),
                                value = o.spec.title,
                                onValueChange = { title ->
                                    output = RecognitionOutput.Notify(o.spec.copy(title = title))
                                },
                                placeholder = stringResource(R.string.recognition_notify_title_placeholder),
                                trailing = {
                                    PlaceholderMenuButton(recognitionPlaceholders) {
                                        titleInsert = it.templateToken
                                    }
                                },
                                insertRequest = titleInsert,
                                onInsertRequestConsumed = { titleInsert = null },
                            )
                            item { shape ->
                                LunoCardInput(
                                    value = o.spec.text,
                                    onValueChange = { body ->
                                        output = RecognitionOutput.Notify(o.spec.copy(text = body))
                                    },
                                    label = stringResource(R.string.recognition_notify_text),
                                    placeholder = stringResource(R.string.recognition_notify_text_placeholder),
                                    singleLine = false,
                                    minLines = 2,
                                    shape = shape,
                                    trailing = {
                                        PlaceholderMenuButton(recognitionPlaceholders) {
                                            textInsert = it.templateToken
                                        }
                                    },
                                    insertRequest = textInsert,
                                    onInsertRequestConsumed = { textInsert = null },
                                )
                            }
                            inputRow(
                                label = stringResource(R.string.recognition_notify_capsule),
                                value = o.spec.capsuleText,
                                onValueChange = { capsule ->
                                    output = RecognitionOutput.Notify(
                                        o.spec.copy(capsuleText = capsule),
                                    )
                                },
                                placeholder = stringResource(
                                    R.string.recognition_notify_capsule_placeholder,
                                ),
                                trailing = {
                                    PlaceholderMenuButton(recognitionPlaceholders) {
                                        capsuleInsert = it.templateToken
                                    }
                                },
                                insertRequest = capsuleInsert,
                                onInsertRequestConsumed = { capsuleInsert = null },
                            )
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(R.string.recognition_notify_hint),
                                    shape = shape,
                                )
                            }
                        }

                        is RecognitionOutput.Ledger -> {
                            val spec = o.spec
                            fun update(newSpec: RecognitionLedgerSpec) {
                                output = RecognitionOutput.Ledger(newSpec)
                            }
                            val categories = ledgerConfig.activeCategories(spec.direction)
                            val accounts = ledgerConfig.activeAccounts()
                            val categoryMissing = spec.categoryId.isBlank() ||
                                categories.none { it.id == spec.categoryId }
                            val accountMissing = spec.accountId.isBlank() ||
                                accounts.none { it.id == spec.accountId }

                            dropdownRow(
                                title = stringResource(R.string.ledger_rule_direction),
                                options = listOf(
                                    stringResource(R.string.ledger_expense),
                                    stringResource(R.string.ledger_income),
                                ),
                                selectedIndex = if (spec.direction == LedgerDirection.INCOME) 1 else 0,
                                onSelect = { index ->
                                    update(
                                        spec.copy(
                                            direction = if (index == 1) LedgerDirection.INCOME else LedgerDirection.EXPENSE,
                                            categoryId = "",
                                        ),
                                    )
                                },
                            )
                            dropdownRow(
                                title = stringResource(R.string.ledger_rule_category),
                                subtitle = when {
                                    categoryMissing -> stringResource(R.string.ledger_rule_definition_missing)

                                    spec.categoryId.isBlank() && spec.writesEntry ->
                                        stringResource(R.string.ledger_rule_category_required)

                                    else -> null
                                },
                                options = listOf(stringResource(R.string.ledger_rule_unspecified)) +
                                    categories.map { it.name },
                                selectedIndex = categories.indexOfFirst { it.id == spec.categoryId }
                                    .takeIf { it >= 0 }
                                    ?.plus(1)
                                    ?: 0,
                                onSelect = { index ->
                                    if (index == 0) {
                                        update(spec.copy(categoryId = ""))
                                    } else {
                                        categories.getOrNull(index - 1)?.let { update(spec.copy(categoryId = it.id)) }
                                    }
                                },
                            )
                            dropdownRow(
                                title = stringResource(R.string.ledger_rule_account),
                                subtitle = when {
                                    accountMissing -> stringResource(R.string.ledger_rule_definition_missing)

                                    spec.accountId.isBlank() && spec.writesEntry ->
                                        stringResource(R.string.ledger_rule_account_required)

                                    else -> null
                                },
                                options = listOf(stringResource(R.string.ledger_rule_unspecified)) +
                                    accounts.map { it.name },
                                selectedIndex = accounts.indexOfFirst { it.id == spec.accountId }
                                    .takeIf { it >= 0 }
                                    ?.plus(1)
                                    ?: 0,
                                onSelect = { index ->
                                    if (index == 0) {
                                        update(spec.copy(accountId = ""))
                                    } else {
                                        accounts.getOrNull(index - 1)?.let { update(spec.copy(accountId = it.id)) }
                                    }
                                },
                            )
                            dropdownRow(
                                title = stringResource(R.string.ledger_rule_delivery),
                                options = listOf(
                                    stringResource(R.string.ledger_rule_delivery_direct),
                                    stringResource(R.string.ledger_rule_delivery_capsule),
                                    stringResource(R.string.ledger_rule_delivery_confirm),
                                ),
                                selectedIndex = when (spec.delivery) {
                                    LedgerDelivery.Direct -> 0
                                    LedgerDelivery.Capsule -> 1
                                    LedgerDelivery.NotifyConfirm -> 2
                                },
                                onSelect = { index ->
                                    val delivery = when (index) {
                                        0 -> LedgerDelivery.Direct
                                        1 -> LedgerDelivery.Capsule
                                        else -> LedgerDelivery.NotifyConfirm
                                    }
                                    update(
                                        spec.copy(
                                            delivery = delivery,
                                            // 直接写入没有点击动作，归一为 Write。
                                            tapAction = if (delivery == LedgerDelivery.Direct) {
                                                LedgerTapAction.Write
                                            } else {
                                                spec.tapAction
                                            },
                                        ),
                                    )
                                },
                            )
                            if (spec.delivery != LedgerDelivery.Direct) {
                                dropdownRow(
                                    title = stringResource(
                                        if (spec.delivery == LedgerDelivery.NotifyConfirm) {
                                            R.string.ledger_rule_confirm_action
                                        } else {
                                            R.string.ledger_rule_tap_action
                                        },
                                    ),
                                    subtitle = stringResource(R.string.ledger_rule_tap_action_hint),
                                    options = listOf(
                                        stringResource(R.string.ledger_rule_action_write),
                                        stringResource(R.string.ledger_rule_action_open_entry),
                                    ),
                                    selectedIndex = if (spec.tapAction == LedgerTapAction.OpenEntry) 1 else 0,
                                    onSelect = { index ->
                                        update(
                                            spec.copy(
                                                tapAction = if (index == 1) {
                                                    LedgerTapAction.OpenEntry
                                                } else {
                                                    LedgerTapAction.Write
                                                },
                                            ),
                                        )
                                    },
                                )
                            }
                            if (spec.delivery == LedgerDelivery.Direct) {
                                dropdownRow(
                                    title = stringResource(R.string.ledger_rule_notify_on_write),
                                    options = listOf(
                                        stringResource(R.string.ledger_rule_off),
                                        stringResource(R.string.ledger_rule_on),
                                    ),
                                    selectedIndex = if (spec.notifyOnWrite) 1 else 0,
                                    onSelect = { index -> update(spec.copy(notifyOnWrite = index == 1)) },
                                )
                            }
                            inputRow(
                                label = stringResource(R.string.ledger_rule_note_template),
                                value = spec.noteTemplate,
                                onValueChange = { update(spec.copy(noteTemplate = it)) },
                                placeholder = "{text} / {value} / {rule} / {1}…{9}",
                            )
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(
                                        if (spec.writesEntry) {
                                            R.string.ledger_rule_amount_hint
                                        } else {
                                            R.string.ledger_rule_amount_hint_open
                                        },
                                    ),
                                    shape = shape,
                                )
                            }
                            item { shape ->
                                LunoCardInput(
                                    value = testText,
                                    onValueChange = { testText = it },
                                    label = stringResource(R.string.ledger_rule_test),
                                    placeholder = stringResource(R.string.ledger_rule_test_placeholder),
                                    singleLine = false,
                                    minLines = 2,
                                    shape = shape,
                                )
                            }
                            val preview = runCatching {
                                val pattern = (match as? RecognitionMatch.Text)?.pattern.orEmpty()
                                if (pattern.isBlank() || testText.isBlank()) return@runCatching null
                                val hit = Regex(pattern).find(testText) ?: return@runCatching null
                                val value = hit.groups[1]?.value ?: hit.value
                                parseLedgerAmountMinor(value)
                            }.getOrNull()
                            if (testText.isNotBlank()) {
                                item { shape ->
                                    RecognitionHintRow(
                                        text = when {
                                            preview != null -> stringResource(
                                                R.string.ledger_rule_test_ok,
                                                preview / 100,
                                                preview % 100,
                                            )

                                            spec.writesEntry -> stringResource(R.string.ledger_rule_test_failed)

                                            else -> stringResource(R.string.ledger_rule_test_open)
                                        },
                                        shape = shape,
                                    )
                                }
                            }
                        }

                        is RecognitionOutput.Action -> {
                            // 「输入到输入框」是动作的语义化快捷项：只展示说明，不再让用户改动作，
                            // 想换动作就选上面的「执行动作」。
                            if (o.action.isCapturedInputText()) {
                                item { shape ->
                                    RecognitionHintRow(
                                        text = stringResource(R.string.recognition_output_input_text_hint),
                                        shape = shape,
                                    )
                                }
                            } else {
                                val actionLabel = if (o.action.typeId.isBlank()) {
                                    stringResource(R.string.recognition_rule_action_none)
                                } else {
                                    // 用动作库的显示名（含库引用 / 面板名解析），不露 typeId 给用户看。
                                    hunoia.luno.ui.component.actions.actionText(o.action)
                                }
                                row(
                                    title = stringResource(R.string.recognition_rule_action_pick),
                                    subtitle = actionLabel,
                                    enabled = actionPicker != null,
                                    onClick = {
                                        val token = actionPicker?.invoke(context)
                                        if (token != null) pickedToken = token
                                    },
                                )
                                item { shape ->
                                    RecognitionHintRow(
                                        text = stringResource(R.string.recognition_output_action_hint),
                                        shape = shape,
                                    )
                                }
                            }
                        }
                    }
                    // 呈现档：规则属性，不是输出属性。同一种输出两种呈现都可能有人要，
                    // 所以放在输出之后、单独一行，而不是塞进输出下拉里。
                    if (showDisplay) {
                        dropdownRow(
                            title = stringResource(R.string.recognition_rule_display),
                            subtitle = stringResource(R.string.recognition_rule_display_hint),
                            options = listOf(
                                stringResource(R.string.recognition_display_capsule),
                                stringResource(R.string.recognition_display_direct),
                            ),
                            selectedIndex = if (display == RecognitionDisplay.Direct) 1 else 0,
                            onSelect = { index ->
                                display = if (index == 1) {
                                    RecognitionDisplay.Direct
                                } else {
                                    RecognitionDisplay.Capsule
                                }
                            },
                        )
                    }
                }
            }
            if (output !is RecognitionOutput.Notify && output !is RecognitionOutput.Ledger && display == RecognitionDisplay.Direct) {
                section(
                    title = stringResource(R.string.recognition_rule_direct_prompt),
                    subtitle = stringResource(R.string.recognition_rule_direct_prompt_hint),
                ) {
                    val enabledOptions = listOf(null as Boolean?, true, false)
                    dropdownRow(
                        title = stringResource(R.string.recognition_rule_direct_prompt_enabled),
                        options = listOf(
                            stringResource(R.string.recognition_rule_direct_prompt_follow),
                            stringResource(R.string.recognition_rule_direct_prompt_on),
                            stringResource(R.string.recognition_rule_direct_prompt_off),
                        ),
                        selectedIndex = enabledOptions.indexOf(directPromptEnabled).coerceAtLeast(0),
                        onSelect = { index ->
                            directPromptEnabled = enabledOptions.getOrNull(index)
                        },
                    )
                    item { shape ->
                        LunoCardInput(
                            value = directPromptText,
                            onValueChange = { directPromptText = it },
                            label = stringResource(R.string.recognition_rule_prompt_text),
                            placeholder = stringResource(R.string.recognition_rule_prompt_text_placeholder),
                            singleLine = false,
                            minLines = 2,
                            shape = shape,
                            trailing = {
                                PlaceholderMenuButton(recognitionPlaceholders) {
                                    promptInsert = it.templateToken
                                }
                            },
                            insertRequest = promptInsert,
                            onInsertRequestConsumed = { promptInsert = null },
                        )
                    }
                    row(
                        title = stringResource(R.string.recognition_rule_prompt_icon),
                        subtitle = if (directPromptIcon.isNullOrBlank()) {
                            stringResource(R.string.recognition_rule_prompt_icon_default)
                        } else {
                            stringResource(R.string.recognition_rule_prompt_icon_custom)
                        },
                        leading = {
                            val icon = directPromptIcon?.let { IconPalette.byKey(it) }
                            when {
                                icon != null -> Icon(
                                    imageVector = icon.vector,
                                    contentDescription = null,
                                    modifier = Modifier.size(RowIconSize),
                                )

                                !directPromptIcon.isNullOrBlank() -> TextIconGlyph(
                                    text = directPromptIcon.orEmpty(),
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
                    if (!directPromptIcon.isNullOrBlank()) {
                        row(
                            title = stringResource(R.string.recognition_rule_prompt_icon_reset),
                            icon = LunoIcons.Refresh,
                            onClick = { directPromptIcon = null },
                        )
                    }
                    item { shape ->
                        RecognitionHintRow(
                            text = stringResource(R.string.recognition_rule_prompt_text_hint),
                            shape = shape,
                        )
                    }
                    item { shape ->
                        RecognitionHintRow(
                            text = stringResource(R.string.recognition_rule_prompt_icon_hint),
                            shape = shape,
                        )
                    }
                }
            }
            val linkMatch = match as? RecognitionMatch.Link
            if (linkMatch != null) {
                section(title = stringResource(R.string.recognition_rule_target_group)) {
                    val target = remember(linkMatch, browserPackage) {
                        Links.resolvedTargetOf(context, linkMatch, browserPackage)
                    }
                    val appLabel = target?.label
                    if (linkMatch.viaBrowser) {
                        // 浏览器目标只列真正的浏览器：用全应用选择器可能选到 B 站这类非浏览器目标。
                        val browsers = remember { Links.browsers(context) }
                        val options = listOf(stringResource(R.string.recognition_rule_browser_auto)) +
                            browsers.map { it.label }
                        val selectedIndex = browsers
                            .indexOfFirst { it.packageName == linkMatch.targetPackage } + 1
                        dropdownRow(
                            title = stringResource(R.string.recognition_rule_browser_target),
                            subtitle = if (linkMatch.targetPackage.isBlank()) {
                                stringResource(R.string.recognition_rule_browser_auto)
                            } else if (appLabel != null && appLabel != linkMatch.targetPackage) {
                                "$appLabel (${linkMatch.targetPackage})"
                            } else {
                                linkMatch.targetPackage
                            },
                            options = options,
                            selectedIndex = selectedIndex.coerceAtLeast(0),
                            onSelect = { index ->
                                match = linkMatch.copy(
                                    targetPackage = if (index == 0) "" else browsers[index - 1].packageName,
                                )
                            },
                        )
                    } else {
                        row(
                            title = stringResource(R.string.recognition_rule_target_app),
                            subtitle = when {
                                linkMatch.targetPackage.isBlank() ->
                                    stringResource(hunoia.luno.actions.R.string.action_param_unselected)

                                appLabel != null && appLabel != linkMatch.targetPackage ->
                                    "$appLabel (${linkMatch.targetPackage})"

                                else -> linkMatch.targetPackage
                            },
                            subtitleColor = if (linkMatch.targetPackage.isBlank()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            onClick = { showAppPicker = true },
                        )
                        item { shape ->
                            LunoCardInput(
                                value = linkMatch.targetActivity,
                                onValueChange = { match = linkMatch.copy(targetActivity = it) },
                                label = stringResource(R.string.recognition_rule_target_activity),
                                placeholder = stringResource(R.string.recognition_rule_target_activity_hint),
                                singleLine = false,
                                minLines = 2,
                                shape = shape,
                            )
                        }
                    }
                }
                section(title = stringResource(R.string.recognition_rule_advanced_group)) {
                    switchRow(
                        title = stringResource(R.string.recognition_rule_via_browser),
                        subtitle = stringResource(R.string.recognition_rule_via_browser_hint),
                        checked = linkMatch.viaBrowser,
                        onCheckedChange = { match = linkMatch.copy(viaBrowser = it) },
                    )
                    item { shape ->
                        LunoCardInput(
                            value = linkMatch.template,
                            onValueChange = { match = linkMatch.copy(template = it) },
                            label = stringResource(R.string.recognition_rule_template),
                            placeholder = stringResource(R.string.recognition_rule_template_hint),
                            singleLine = false,
                            minLines = 2,
                            shape = shape,
                        )
                    }
                    switchRow(
                        title = stringResource(R.string.recognition_rule_resolve),
                        subtitle = stringResource(R.string.recognition_rule_resolve_hint),
                        checked = linkMatch.resolveShortLink,
                        onCheckedChange = { match = linkMatch.copy(resolveShortLink = it) },
                    )
                    switchRow(
                        title = stringResource(R.string.recognition_rule_mini_window),
                        checked = linkMatch.miniWindow,
                        onCheckedChange = { match = linkMatch.copy(miniWindow = it) },
                    )
                    val missOptions = listOf(
                        null to stringResource(R.string.recognition_rule_miss_global),
                        LinkMissMode.SHARE to stringResource(R.string.recognition_rule_miss_share_short),
                        LinkMissMode.BROWSER to stringResource(
                            R.string.recognition_rule_miss_browser_short,
                        ),
                        LinkMissMode.PICKER to stringResource(
                            R.string.recognition_rule_miss_picker_short,
                        ),
                    )
                    dropdownRow(
                        title = stringResource(R.string.recognition_rule_miss),
                        subtitle = stringResource(R.string.recognition_rule_miss_hint),
                        options = missOptions.map { it.second },
                        selectedIndex = missOptions.indexOfFirst { it.first == linkMatch.missAction }
                            .coerceAtLeast(0),
                        onSelect = { index -> match = linkMatch.copy(missAction = missOptions[index].first) },
                    )
                }
            }
            block {
                group(
                    subtitle = stringResource(R.string.recognition_rule_test_hint),
                ) {
                    item { shape ->
                        LunoCardInput(
                            value = testText,
                            onValueChange = { testText = it },
                            label = stringResource(R.string.recognition_rule_test),
                            singleLine = false,
                            minLines = 2,
                            shape = shape,
                        )
                    }
                    val outcome = remember(testText, draft, allRules, regexError) {
                        computeRuleTest(testText, draft, allRules, regexError)
                    }
                    if (outcome != null) {
                        if (outcome.draftDisabled) {
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(R.string.recognition_rule_test_disabled),
                                    shape = shape,
                                )
                            }
                        }
                        outcome.miss?.let { miss ->
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(miss.labelRes()),
                                    shape = shape,
                                )
                            }
                        }
                        outcome.matches.take(RuleTestMaxMatches).forEachIndexed { index, hit ->
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(
                                        R.string.recognition_rule_test_hit,
                                        hit.ruleName.ifBlank { hit.ruleId },
                                        hit.value,
                                    ),
                                    shape = shape,
                                    highlight = index == 0,
                                )
                            }
                            if (hit.groups.size > 1) {
                                item { shape ->
                                    RecognitionHintRow(
                                        text = stringResource(
                                            R.string.recognition_rule_test_groups,
                                            hit.groups.mapIndexed { groupIndex, value ->
                                                "{${groupIndex + 1}}=$value"
                                            }.joinToString(" · "),
                                        ),
                                        shape = shape,
                                    )
                                }
                            }
                        }
                        val hidden = outcome.matches.size - RuleTestMaxMatches
                        if (hidden > 0) {
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(R.string.recognition_rule_test_more, hidden),
                                    shape = shape,
                                )
                            }
                        }
                        outcome.disabledPreview?.let { preview ->
                            item { shape ->
                                RecognitionHintRow(
                                    text = stringResource(
                                        R.string.recognition_rule_test_disabled_preview,
                                        preview.ruleName.ifBlank { preview.ruleId },
                                        preview.value,
                                    ),
                                    shape = shape,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 按规则草稿生成提示图标 PNG 路径（调用方保证在 IO 线程）。
 *
 * key 没变且旧文件还在 → 直接复用，不重复光栅化；key 变了 → 重新渲染并返回新路径，
 * 旧文件由保存方删除。渲染失败返回 null（渲染端回退默认 Luno 图标）。
 */
private fun resolvePromptIconPath(
    context: Context,
    initial: RecognitionRule,
    draft: RecognitionRule,
): String? {
    val key = draft.directPromptIcon?.trim().orEmpty()
    if (key.isEmpty()) return null
    val existing = initial.directPromptIconPath
    if (key == initial.directPromptIcon && existing != null && File(existing).isFile) {
        return existing
    }
    val bitmap = IconPalette.byKey(key)
        ?.let { IconRasterizer.vector(IconPacks.current(it)) }
        ?: IconRasterizer.text(key)
    return RecognitionIconFiles.save(context, bitmap, draft.id)
}

/** 组内的纯文字动作（快捷选择）：可点即用，不可点时降级为说明文字。 */
@Composable
private fun TextAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .padding(vertical = 4.dp),
    )
}

/** 编辑页测试最多列出的命中条数；超出时提示还有多少条。 */
private const val RuleTestMaxMatches = 5

private enum class RuleTestMiss {
    NoSources,
    InvalidRegex,
    InvalidOutput,
    NoMatch,
    LinkWithoutUrl,
}

private fun RuleTestMiss.labelRes(): Int = when (this) {
    RuleTestMiss.NoSources -> R.string.recognition_rule_test_no_sources
    RuleTestMiss.InvalidRegex -> R.string.recognition_rule_test_invalid_regex
    RuleTestMiss.InvalidOutput -> R.string.recognition_rule_test_invalid_output
    RuleTestMiss.NoMatch -> R.string.recognition_rule_test_miss
    RuleTestMiss.LinkWithoutUrl -> R.string.recognition_rule_test_link_no_url
}

private data class RuleTestOutcome(
    val matches: List<RecognizedItem> = emptyList(),
    val miss: RuleTestMiss? = null,
    val draftDisabled: Boolean = false,
    val disabledPreview: RecognizedItem? = null,
)

/**
 * 编辑页「测试匹配」：按真实规则表（含当前草稿）跑一遍，返回**所有**命中。
 *
 * 与生产同一条 `Recognizer`：禁用规则照常被跳过；草稿关闭时额外跑一次“若启用”预览，
 * 避免用户为了验证正则先打开开关。原因（未选来源 / 正则非法 / 输出不完整）单独返回，
 * 不再把所有失败都归成“未命中”。
 */
private fun computeRuleTest(
    testText: String,
    draft: RecognitionRule,
    allRules: List<RecognitionRule>,
    regexError: Boolean,
): RuleTestOutcome? {
    if (testText.isBlank()) return null
    if (regexError) return RuleTestOutcome(miss = RuleTestMiss.InvalidRegex)
    if (draft.sources.isEmpty()) return RuleTestOutcome(miss = RuleTestMiss.NoSources)
    if (!draft.match.isValid) return RuleTestOutcome(miss = RuleTestMiss.InvalidRegex)
    if (!draft.output.isValid) return RuleTestOutcome(miss = RuleTestMiss.InvalidOutput)

    val source = draft.sources.firstOrNull() ?: RecognitionSource.Clipboard
    val rules = if (allRules.any { it.id == draft.id }) {
        allRules.map { if (it.id == draft.id) draft else it }
    } else {
        allRules + draft
    }
    val matches = runCatching {
        Recognizer.compile(RecognitionSettings(rules = rules))
            .match(RecognitionInput(source, testText))
    }.getOrDefault(emptyList())

    val link = draft.match as? RecognitionMatch.Link
    val miss = when {
        matches.isNotEmpty() -> null

        link != null && LinkUrls.extractUrls(
            testText,
            allowBareDomains = link.allowBareDomains || LinkUrls.allowsBareDomains(source),
        ).isEmpty() -> RuleTestMiss.LinkWithoutUrl

        else -> RuleTestMiss.NoMatch
    }

    val disabledPreview = if (!draft.enabled) {
        runCatching {
            Recognizer.compile(RecognitionSettings(rules = listOf(draft.copy(enabled = true))))
                .match(RecognitionInput(source, testText))
                .firstOrNull()
        }.getOrNull()
    } else {
        null
    }

    return RuleTestOutcome(
        matches = matches,
        miss = miss,
        draftDisabled = !draft.enabled,
        disabledPreview = disabledPreview,
    )
}

@Composable
private fun RecognitionHintRow(
    text: String,
    shape: androidx.compose.ui.graphics.Shape,
    highlight: Boolean = false,
) {
    LunoGroupItem(shape = shape) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (highlight) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

private fun RecognitionBuiltin.hintRes(): Int = when (this) {
    RecognitionBuiltin.Copy -> R.string.recognition_output_copy_hint
    RecognitionBuiltin.CopyAndClear -> R.string.recognition_output_copy_and_clear_hint
    RecognitionBuiltin.OpenLink -> R.string.recognition_output_open_link_hint
    RecognitionBuiltin.Share -> R.string.recognition_output_share
}

@Composable
private fun recognitionModeLabel(mode: NotificationMode): String = stringResource(
    when (mode) {
        NotificationMode.STANDARD -> R.string.recognition_mode_standard
        NotificationMode.LIVE -> R.string.recognition_mode_live
        NotificationMode.ISLAND -> R.string.recognition_mode_island
        NotificationMode.TOAST -> R.string.recognition_mode_toast
    },
)

// ---------------------------------------------------------------------------
// 草稿的 rememberSaveable Savers：应用选择器是独立导航路由（统一页面切换动画），
// push 时本页组合被销毁，草稿靠这些 Saver 跨销毁存活；回页后经 ConsumeAppPickerResult 还原。
// ---------------------------------------------------------------------------

private val RecognitionSourcesSaver = listSaver<Set<RecognitionSource>, String>(
    save = { sources -> sources.map { it.name } },
    restore = { names -> names.map { RecognitionSource.valueOf(it) }.toSet() },
)

private val RecognitionMatchSaver = Saver<RecognitionMatch, String>(
    save = { JsonSerializer.encodeToString(it) },
    restore = { runCatching { JsonSerializer.decodeFromString<RecognitionMatch>(it) }.getOrNull() },
)

private val RecognitionOutputSaver = Saver<RecognitionOutput, String>(
    save = { JsonSerializer.encodeToString(it) },
    restore = { runCatching { JsonSerializer.decodeFromString<RecognitionOutput>(it) }.getOrNull() },
)

private val RecognitionDisplaySaver = Saver<RecognitionDisplay, String>(
    save = { it.name },
    restore = { RecognitionDisplay.valueOf(it) },
)

private val NullableBooleanSaver = Saver<Boolean?, String>(
    save = { it?.toString() ?: "" },
    restore = { if (it.isEmpty()) null else it.toBoolean() },
)

private val NullableStringSaver = Saver<String?, String>(
    save = { it ?: "" },
    restore = { it.ifEmpty { null } },
)
