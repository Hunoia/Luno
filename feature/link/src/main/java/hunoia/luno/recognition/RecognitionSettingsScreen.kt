package hunoia.luno.recognition

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.system.ClipboardContent
import hunoia.luno.bridge.system.gotoAccessibilitySettings
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.recognition.LedgerDelivery
import hunoia.luno.config.model.recognition.LedgerTapAction
import hunoia.luno.config.model.recognition.LinkMissMode
import hunoia.luno.config.model.recognition.RecognitionBuiltin
import hunoia.luno.config.model.recognition.RecognitionDefaults
import hunoia.luno.config.model.recognition.RecognitionDisplay
import hunoia.luno.config.model.recognition.RecognitionMatch
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.recognition.RecognitionRule
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.config.model.recognition.SceneListMode
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.isCapturedInputText
import hunoia.luno.core.readBytesLimited
import hunoia.luno.facade.LocalFacades
import hunoia.luno.link.LinkPresets
import hunoia.luno.link.LinkTarget
import hunoia.luno.link.Links
import hunoia.luno.link.R
import hunoia.luno.link.missingSeedRules
import hunoia.luno.ui.component.DragReorderHandle
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.dragReorderPlacement
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.rememberDragReorderState
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.chunkedGroup
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberPackageIconBitmap
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 导入预览：解析好待并入的规则，确认后才写库。 */
private data class ImportPreview(val rules: List<RecognitionRule>)

/**
 * 分发规则页：**规则 → 输出**的唯一入口。
 *
 * 规则表只有一张：来源、匹配方式、输出、呈现档（直执行 / 显示胶囊）都写在一条规则里。
 * 这里按类型筛选不需要单独页面——规则行自己就写清了这四件事。
 */
@Composable
fun RecognitionSettingsScreen(
    onBack: () -> Unit,
    onEditRule: (String) -> Unit,
    onCreateRule: () -> Unit,
    onNavToSceneList: () -> Unit = {},
    onNavToResultCapsuleSettings: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val facades = LocalFacades.current
    val facade = facades.recognitionSettings
    val actionSettingsState = facade.actionSettings
        .collectAsStateWithLifecycle(initialValue = null as ActionSettings?)
    // 首帧（真实设置未到）不渲染列表：rememberLazyListState 的滚动恢复若对「默认初值的
    // 短规则表」执行，深 offset 会被夹到规则组标题；等真实规则就绪再组合，恢复才有完整内容。
    val actionSettings = actionSettingsState.value ?: return
    val settings = actionSettings.recognition
    // 情景识别靠无障碍服务读界面文本；没就绪时在组内提示一行。
    val shizukuStatus by facades.shizuku.statusFlow.collectAsStateWithLifecycle(
        initialValue = facades.shizuku.currentStatus(),
    )
    val listState = rememberLazyListState()
    var importPreview by remember { mutableStateOf<ImportPreview?>(null) }
    var showExportConfirm by remember { mutableStateOf(false) }

    fun update(transform: (RecognitionSettings) -> RecognitionSettings) {
        scope.launch { facade.updateRecognition(transform) }
    }
    fun parseImport(raw: String): ImportPreview? {
        if (raw.isEmpty()) {
            showToast(R.string.recognition_import_empty)
            return null
        }
        val imported = runCatching {
            JsonSerializer.decodeFromString<List<RecognitionRule>>(raw)
        }.getOrNull()
        if (imported.isNullOrEmpty()) {
            showToast(R.string.recognition_import_failed)
            return null
        }
        return ImportPreview(imported)
    }
    fun applyImport(preview: ImportPreview) {
        scope.launch {
            update { current ->
                val usedIds = current.rules.mapTo(mutableSetOf()) { it.id }
                val merged = preview.rules.map { rule ->
                    // id 撞已有时重发：规则按 id 匹配，重复 id 会错乱；导入文件内部的重复也要重发。
                    val id = if (rule.id in usedIds) UUID.randomUUID().toString() else rule.id
                    usedIds += id
                    if (id != rule.id) rule.copy(id = id) else rule
                }
                current.copy(rules = current.rules + merged)
            }
            showToast(R.string.recognition_import_done)
        }
    }
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytesLimited(RecognitionImportMaxBytes) }
                        ?.toString(Charsets.UTF_8)
                }.getOrNull()
            }?.trim().orEmpty()
            if (raw.isEmpty()) {
                showToast(R.string.recognition_import_file_empty)
                return@launch
            }
            parseImport(raw)?.let { importPreview = it }
        }
    }
    val fileExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val json = JsonSerializer.encodeToString(settings.rules)
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            showToast(if (ok) R.string.recognition_export_file_done else R.string.recognition_export_file_failed)
        }
    }
    // 规则顺序即优先级（第一条命中生效），所以必须能拖；草稿松手才落盘。
    val reorder = rememberDragReorderState<RecognitionRule>(
        current = { settings.rules },
        onCommit = { finalRules -> update { it.copy(rules = finalRules) } },
    )
    LaunchedEffect(settings.rules) { reorder.syncWithCurrent() }
    val rules = reorder.items

    LunoPage(
        title = stringResource(R.string.recognition_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = onCreateRule,
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(R.string.recognition_rule_add),
                )
            }
        },
        actions = {
            val menuState = rememberLunoMenuState()
            LunoMenuButton(state = menuState) {
                Icon(
                    imageVector = LunoIcons.MoreVert.vector,
                    contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                )
            }
            LunoDropdownMenu(state = menuState) {
                LunoDropdownMenuItem(
                    text = stringResource(R.string.recognition_export_file),
                    leadingIcon = { Icon(LunoIcons.FileDownload.vector, contentDescription = null) },
                    onClick = {
                        fileExportLauncher.launch("recognition-rules.json")
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(R.string.recognition_import_file),
                    leadingIcon = { Icon(LunoIcons.FileOpen.vector, contentDescription = null) },
                    onClick = {
                        importFileLauncher.launch(
                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                        )
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(R.string.recognition_export),
                    leadingIcon = { Icon(LunoIcons.ContentCopy.vector, contentDescription = null) },
                    onClick = {
                        showExportConfirm = true
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(R.string.recognition_import_presets),
                    leadingIcon = { Icon(LunoIcons.PlaylistAdd.vector, contentDescription = null) },
                    onClick = {
                        // 与首装 seed 同一候选集与判重口径：已有同 pattern / 同名的规则不再塞。
                        val candidates = missingSeedRules(
                            existing = settings.rules,
                            candidates = RecognitionDefaults.seedRules + LinkPresets.seedable(context),
                        )
                        if (candidates.isEmpty()) {
                            showToast(R.string.recognition_import_presets_none)
                        } else {
                            importPreview = ImportPreview(candidates)
                        }
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(R.string.recognition_import),
                    leadingIcon = { Icon(LunoIcons.ContentPaste.vector, contentDescription = null) },
                    onClick = {
                        scope.launch {
                            val text = runCatching {
                                (ClipboardCenter.read() as? ClipboardContent.Text)?.text
                            }.getOrNull().orEmpty().trim()
                            importPreview = parseImport(text)
                        }
                    },
                )
            }
        },
        dialogs = {
            importPreview?.let { preview ->
                ConfirmDialog(
                    title = stringResource(R.string.recognition_import_confirm_title),
                    text = pluralStringResource(
                        R.plurals.recognition_import_confirm_text,
                        preview.rules.size,
                        preview.rules.size,
                    ),
                    onDismissRequest = { importPreview = null },
                    onConfirm = {
                        importPreview = null
                        applyImport(preview)
                    },
                )
            }
            if (showExportConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.recognition_export_confirm_title),
                    text = pluralStringResource(
                        R.plurals.recognition_export_confirm_text,
                        settings.rules.size,
                        settings.rules.size,
                    ),
                    onDismissRequest = { showExportConfirm = false },
                    onConfirm = {
                        showExportConfirm = false
                        val json = JsonSerializer.encodeToString(settings.rules)
                        ClipboardCenter.writeTextImmediate(json, "luno-recognition-rules")
                        showToast(R.string.recognition_export_done)
                    },
                )
            }
        },
    ) {
        list(state = listState) {
            lazy {
                // 默认浏览器：只在 Luno 不是默认浏览器时才显示入口（已是默认就没必要再引导）。
                if (!isLunoDefaultBrowser(context)) {
                    item {
                        group(title = stringResource(R.string.recognition_browser_group)) {
                            row(
                                title = stringResource(R.string.recognition_default_browser),
                                onClick = {
                                    val launched = runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                    if (launched.isFailure) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_SETTINGS)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                // 识屏取字参数（OCR 文字体系 / 二维码 / 松手去向）已迁回屏幕识别设置页：
                // v6 单一模型覆盖 50 语言，文字体系无需在此选择。
                item {
                    // 浏览器候选只查一次：PM 查询是阻塞 binder，不跟每帧重组。
                    val browsers = remember { Links.browsers(context) }
                    val browserOptions = listOf(
                        stringResource(R.string.recognition_rule_browser_auto),
                    ) + browsers.map { it.label }
                    val browserIndex = browsers
                        .indexOfFirst { it.packageName == settings.browserPackage } + 1
                    group(title = stringResource(R.string.recognition_global_group)) {
                        dropdownRow(
                            title = stringResource(R.string.recognition_fallback),
                            subtitle = stringResource(R.string.recognition_fallback_hint),
                            options = listOf(
                                stringResource(R.string.recognition_miss_share),
                                stringResource(R.string.recognition_miss_browser),
                                stringResource(R.string.recognition_miss_picker),
                            ),
                            selectedIndex = when (settings.fallback) {
                                LinkMissMode.SHARE -> 0
                                LinkMissMode.BROWSER -> 1
                                LinkMissMode.PICKER -> 2
                            },
                            onSelect = { index ->
                                update {
                                    it.copy(
                                        fallback = when (index) {
                                            0 -> LinkMissMode.SHARE
                                            1 -> LinkMissMode.BROWSER
                                            else -> LinkMissMode.PICKER
                                        },
                                    )
                                }
                            },
                        )
                        dropdownRow(
                            title = stringResource(R.string.recognition_browser_choice),
                            subtitle = stringResource(R.string.recognition_browser_choice_hint),
                            options = browserOptions,
                            selectedIndex = browserIndex.coerceAtLeast(0),
                            onSelect = { index ->
                                update {
                                    it.copy(
                                        browserPackage =
                                        if (index == 0) "" else browsers[index - 1].packageName,
                                    )
                                }
                            },
                        )
                        dropdownRow(
                            title = stringResource(R.string.recognition_copy_clear_delay),
                            subtitle = stringResource(R.string.recognition_copy_clear_delay_hint),
                            options = RecognitionDefaults.COPY_CLEAR_DELAY_OPTIONS.map { seconds ->
                                if (seconds == 0) {
                                    stringResource(R.string.recognition_copy_clear_off)
                                } else {
                                    stringResource(R.string.recognition_copy_clear_seconds, seconds)
                                }
                            },
                            selectedIndex = RecognitionDefaults.COPY_CLEAR_DELAY_OPTIONS
                                .indexOf(settings.copyClearDelaySeconds).coerceAtLeast(0),
                            onSelect = { index ->
                                update {
                                    it.copy(
                                        copyClearDelaySeconds =
                                        RecognitionDefaults.COPY_CLEAR_DELAY_OPTIONS[index],
                                    )
                                }
                            },
                        )
                    }
                }
                // 结果胶囊是分发规则的“显示面”：入口放这里，不再在动作设置里重复一份。
                item(key = "capsule") {
                    group(title = stringResource(R.string.recognition_capsule_group)) {
                        row(
                            icon = LunoIcons.Lightbulb,
                            title = stringResource(R.string.recognition_capsule_entry),
                            subtitle = stringResource(R.string.recognition_capsule_entry_hint),
                            onClick = onNavToResultCapsuleSettings,
                        )
                    }
                }
                // 读取来源：这是「规则读不读这一路输入」的开关，与结果胶囊显示无关
                // （胶囊没有自己的开关，有胶囊档结果就会显示）。情景的开关与名单在下面一组。
                // 组里还带一个通知侧的显示开关（命中规则后要不要留在通知栏），它是「显示」不是「读取」，
                // 所以组副标题只讲读取，避免把两个轴混在一起。
                item {
                    group(
                        title = stringResource(R.string.recognition_read_group),
                        subtitle = stringResource(R.string.recognition_read_group_hint),
                    ) {
                        // 读取来源与「命中后隐藏系统通知」两组开关在同一组里。
                        switchRow(
                            title = stringResource(R.string.recognition_read_notification),
                            subtitle = stringResource(R.string.recognition_read_notification_hint),
                            checked = settings.notificationReadEnabled,
                            onCheckedChange = { checked ->
                                update { it.copy(notificationReadEnabled = checked) }
                            },
                        )
                        switchRow(
                            title = stringResource(R.string.recognition_hide_matched_notification),
                            subtitle = stringResource(R.string.recognition_hide_matched_notification_hint),
                            checked = settings.hideMatchedNotification,
                            onCheckedChange = { checked ->
                                update { it.copy(hideMatchedNotification = checked) }
                            },
                        )
                        switchRow(
                            title = stringResource(R.string.recognition_read_clipboard),
                            subtitle = stringResource(R.string.recognition_read_clipboard_hint),
                            checked = settings.clipboardReadEnabled,
                            onCheckedChange = { checked ->
                                update { it.copy(clipboardReadEnabled = checked) }
                            },
                        )
                        switchRow(
                            title = stringResource(R.string.recognition_direct_toast),
                            subtitle = stringResource(R.string.recognition_direct_toast_hint),
                            checked = settings.directToastEnabled,
                            onCheckedChange = { checked ->
                                update { it.copy(directToastEnabled = checked) }
                            },
                        )
                    }
                }
                // 情景识别：识别器的第五个输入源，开关与范围都在这里（不再挂在结果胶囊下）。
                item {
                    val sceneReady = sceneA11yEnabled(context)
                    val shizukuReady = shizukuStatus.isReady
                    val needsA11y = settings.sceneEnabled && !sceneReady
                    val needsShizuku = settings.sceneEnabled && !shizukuReady
                    group(
                        title = stringResource(R.string.recognition_scene_group),
                        subtitle = stringResource(R.string.recognition_scene_group_hint),
                    ) {
                        switchRow(
                            title = stringResource(R.string.recognition_scene_enabled),
                            subtitle = stringResource(R.string.recognition_scene_enabled_hint),
                            checked = settings.sceneEnabled,
                            onCheckedChange = { checked -> update { it.copy(sceneEnabled = checked) } },
                        )
                        dropdownRow(
                            title = stringResource(R.string.recognition_scene_list_mode),
                            subtitle = stringResource(R.string.recognition_scene_list_mode_hint),
                            options = listOf(
                                stringResource(R.string.recognition_scene_list_blocklist),
                                stringResource(R.string.recognition_scene_list_allowlist),
                            ),
                            selectedIndex = if (settings.sceneListMode == SceneListMode.Allowlist) 1 else 0,
                            onSelect = { index ->
                                update {
                                    it.copy(
                                        sceneListMode = if (index == 1) {
                                            SceneListMode.Allowlist
                                        } else {
                                            SceneListMode.Blocklist
                                        },
                                    )
                                }
                            },
                        )
                        row(
                            icon = LunoIcons.Block,
                            title = stringResource(R.string.recognition_scene_list),
                            subtitle = if (settings.scenePackages.isEmpty()) {
                                stringResource(R.string.recognition_scene_list_none)
                            } else {
                                pluralStringResource(
                                    R.plurals.recognition_scene_list_count,
                                    settings.scenePackages.size,
                                    settings.scenePackages.size,
                                )
                            },
                            onClick = onNavToSceneList,
                        )
                        if (needsA11y) {
                            row(
                                title = stringResource(R.string.recognition_scene_need_a11y),
                                subtitle = stringResource(R.string.recognition_scene_need_a11y_hint),
                                icon = LunoIcons.OpenInNew,
                                onClick = { context.gotoAccessibilitySettings() },
                            )
                        }
                        if (needsShizuku) {
                            row(
                                title = stringResource(R.string.recognition_scene_need_shizuku),
                                subtitle = stringResource(R.string.recognition_scene_need_shizuku_hint),
                                icon = LunoIcons.Link,
                                onClick = { scope.launch { facades.shizuku.autoRequestPermissionIfNeeded() } },
                            )
                        }
                    }
                }
                chunkedGroup(
                    rules,
                    "rules",
                    title = { stringResource(R.string.recognition_rules_group) },
                    subtitle = { stringResource(R.string.recognition_rules_order) },
                    emptyContent = {
                        group(
                            title = stringResource(R.string.recognition_rules_group),
                            subtitle = stringResource(R.string.recognition_rules_order),
                        ) {
                            item { _ ->
                                EmptyState(message = stringResource(R.string.recognition_rules_empty))
                            }
                        }
                    },
                ) { shape, globalIndex, rule ->
                    val iconPx = with(LocalDensity.current) { RowIconSize.toPx() }.toInt()
                    // key 必须带上目标应用/浏览器开关：改完目标返回列表时才能刷新副标题与图标。
                    val target by produceState(
                        initialValue = null as LinkTarget?,
                        rule.id,
                        rule.match,
                        settings.browserPackage,
                    ) {
                        val match = rule.match
                        value = if (match is RecognitionMatch.Link) {
                            Links.resolvedTargetOf(context, match, settings.browserPackage)
                        } else {
                            null
                        }
                    }
                    val targetIcon = target?.packageName?.takeIf { it.isNotEmpty() }
                        ?.let { rememberPackageIconBitmap(it, iconPx) }
                    LunoSettingsRow(
                        icon = when {
                            targetIcon != null -> null
                            rule.match is RecognitionMatch.Link -> LunoIcons.Link
                            rule.output is RecognitionOutput.Action -> LunoIcons.Android
                            else -> LunoIcons.Lightbulb
                        },
                        iconBitmap = targetIcon,
                        title = rule.name.ifBlank { rule.match.pattern.ifBlank { rule.id } },
                        subtitle = recognitionRuleSummary(rule, target?.label),
                        modifier = Modifier.dragReorderPlacement(reorder, globalIndex),
                        shape = shape,
                        // 关闭的规则仍要能点进编辑页（重新启用）；不可用 enabled 表达关闭态。
                        muted = !rule.enabled,
                        onClick = { onEditRule(rule.id) },
                        trailing = {
                            DragReorderHandle(
                                reorder,
                                globalIndex,
                                stringResource(R.string.recognition_rule_drag),
                                settings.rules,
                            )
                        },
                    )
                }
            }
        }
    }
}

/** 无障碍服务类的简单类名（`SideGestureService`）；与 `:app` 里的声明保持同步。 */
private const val SCENE_A11Y_SERVICE_CLASS = "SideGestureService"

private const val RecognitionImportMaxBytes = 2 * 1024 * 1024

/**
 * 情景识别靠无障碍服务读界面文本，设置页得告诉用户「服务没开」。
 *
 * 读不到服务连接状态：`SideGestureService` 在 `:service` 进程、设置页在主进程，跨进程的
 * 单例槽位在这里永远是 null。改查系统设置 —— `ENABLED_ACCESSIBILITY_SERVICES` 是进程无关的
 * 事实源，权限正常时不再误报「需要无障碍服务」。本模块不能反向依赖 `:app`，类名按字符串比对。
 */
private fun sceneA11yEnabled(context: Context): Boolean = hunoia.luno.bridge.system.AccessibilitySettings.enabledComponents(context).any { component ->
    component.packageName == context.packageName &&
        component.className.substringAfterLast('.') == SCENE_A11Y_SERVICE_CLASS
}

/**
 * Luno 是不是当前默认浏览器。
 *
 * 已是默认浏览器时页面不再显示「设为默认」入口（点了也没事做）。
 * 用浏览器角色判定（`RoleManager.ROLE_BROWSER`，API 29+），与文件里其它平台调用同一口径。
 */
private fun isLunoDefaultBrowser(context: Context): Boolean = context.getSystemService(RoleManager::class.java)
    ?.isRoleHeld(RoleManager.ROLE_BROWSER) ?: false

@Composable
internal fun recognitionRuleSummary(rule: RecognitionRule, targetLabel: String?): String {
    // 来源只露前两个并标「+N」：一行副标题塞五个来源会看不清匹配串本身。
    val labels = rule.sources.sortedBy { it.ordinal }.map { source -> stringResource(source.labelRes()) }
    val sources = if (labels.size > 2) {
        labels.take(2).joinToString("/") + "+${labels.size - 2}"
    } else {
        labels.joinToString("/")
    }
    val match = when (val m = rule.match) {
        is RecognitionMatch.Link -> {
            val typeLabel = stringResource(
                when (m.matchType) {
                    hunoia.luno.config.model.recognition.LinkMatchType.CONTAINS -> R.string.recognition_match_contains
                    hunoia.luno.config.model.recognition.LinkMatchType.DOMAIN -> R.string.recognition_match_domain
                    hunoia.luno.config.model.recognition.LinkMatchType.REGEX -> R.string.recognition_match_regex
                    hunoia.luno.config.model.recognition.LinkMatchType.EXACT -> R.string.recognition_match_exact
                },
            )
            "$typeLabel · ${m.pattern.ifBlank { "…" }}"
        }

        is RecognitionMatch.Text -> m.pattern
    }
    val output = when (val o = rule.output) {
        is RecognitionOutput.Builtin -> when (o.kind) {
            RecognitionBuiltin.Copy -> stringResource(R.string.recognition_output_copy)

            RecognitionBuiltin.CopyAndClear ->
                stringResource(R.string.recognition_output_copy_and_clear)

            RecognitionBuiltin.OpenLink -> if (targetLabel.isNullOrBlank()) {
                stringResource(R.string.recognition_output_open_link)
            } else {
                targetLabel
            }

            RecognitionBuiltin.Share -> stringResource(R.string.recognition_output_share)
        }

        is RecognitionOutput.Action -> if (o.action.isCapturedInputText()) {
            stringResource(R.string.recognition_output_input_text)
        } else {
            stringResource(R.string.recognition_output_action)
        }

        is RecognitionOutput.Notify -> stringResource(R.string.recognition_output_notify)

        is RecognitionOutput.Ledger -> stringResource(R.string.recognition_output_ledger)
    }
    val summary = stringResource(R.string.recognition_rule_summary, sources, match, output)
    val link = rule.match as? RecognitionMatch.Link
    // 直执行档在列表里必须一眼看得见：它与胶囊档的行为差得最远（点了才有 vs 命中就跑）。
    // 通知输出恒为直执行（effectiveDisplay），标签一并显示。
    val directTag = if (rule.effectiveDisplay == RecognitionDisplay.Direct) {
        stringResource(R.string.recognition_rule_direct_tag)
    } else {
        ""
    }
    val openEntryTag = (rule.output as? RecognitionOutput.Ledger)?.spec?.let { spec ->
        if (spec.delivery != LedgerDelivery.Direct && spec.tapAction == LedgerTapAction.OpenEntry) {
            stringResource(R.string.recognition_rule_open_entry_tag)
        } else {
            ""
        }
    }.orEmpty()
    // 关闭态靠行置灰 + 这条标签表达：置灰读屏听不出，副标题会被一并播报。
    val offTag = if (rule.enabled) "" else stringResource(R.string.recognition_rule_disabled_tag)
    return buildString {
        append(offTag)
        append(summary)
        append(openEntryTag)
        append(directTag)
        if (link?.resolveShortLink == true) {
            append(stringResource(R.string.recognition_rule_resolve_tag))
        }
    }
}

/** 识别来源的显示名资源。 */
internal fun hunoia.luno.config.model.recognition.RecognitionSource.labelRes(): Int = when (this) {
    hunoia.luno.config.model.recognition.RecognitionSource.Clipboard -> R.string.recognition_source_clipboard
    hunoia.luno.config.model.recognition.RecognitionSource.Notification -> R.string.recognition_source_notification
    hunoia.luno.config.model.recognition.RecognitionSource.ScreenPick -> R.string.recognition_source_screen_pick
    hunoia.luno.config.model.recognition.RecognitionSource.Scene -> R.string.recognition_source_scene
    hunoia.luno.config.model.recognition.RecognitionSource.ExternalIntent -> R.string.recognition_source_external
}
