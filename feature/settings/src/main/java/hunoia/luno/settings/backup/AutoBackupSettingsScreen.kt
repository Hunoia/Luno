package hunoia.luno.settings.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.data.AutoBackupSettings
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.core.backup.AutoBackupFile
import hunoia.luno.core.backup.AutoBackupRepository
import hunoia.luno.core.backup.BackupFileNameTemplate
import hunoia.luno.core.backup.RestoreInspection
import hunoia.luno.facade.LocalFacades
import hunoia.luno.settings.R
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.SheetListMaxHeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val statusFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
private val shortTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/** 打开目录选择器的意图：选完目录后把对应开关一并打开。 */
private enum class TreeAction {
    /** 只换目录，不动开关。 */
    BROWSE,

    /** 「定时自动备份」开关触发：选完直接进开启态。 */
    ENABLE_SCHEDULE,

    /** 「应用更新时自动备份」开关触发：选完打开更新快照（不动定时开关）。 */
    ENABLE_UPGRADE,
}

/** 正在编辑的文件名模板。 */
private enum class FileNameKind {
    AUTO,
    MANUAL,
}

/** 恢复选域的进行态：已选文件、其包含的域、当前勾选。 */
private data class RestorePrompt(
    val uri: Uri,
    val inspection: RestoreInspection,
    val selected: Set<BackupDomain>,
)

/**
 * 备份与恢复设置页：定时自动备份（开关、时间、保留份数、更新快照、目录、状态、
 * 立即备份、从自动备份恢复）、备份文件名模板，以及手动备份/从文件恢复；重置入口在右上角。
 *
 * 全部经 `LocalFacades.backup`（自动备份状态 / 调度 + 打包恢复），
 * 页面本身不碰 DataStore、WorkManager 与 SAF 细节。
 */
@Composable
fun AutoBackupSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val facades = LocalFacades.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by facades.backup.autoBackupSettings.collectAsStateWithLifecycle(initialValue = null)
    var treeName by remember { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf<List<AutoBackupFile>>(emptyList()) }
    var listFailed by remember { mutableStateOf(false) }

    var treeAction by remember { mutableStateOf(TreeAction.BROWSE) }
    var keepDraft by remember { mutableStateOf<Float?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // 恢复选域：单个状态对象持有「已选文件 + 域清单 + 勾选」，收进一处，避免散成多个 remember。
    var restorePrompt by remember { mutableStateOf<RestorePrompt?>(null) }

    // 文件名模板编辑。
    var fileNameEdit by remember { mutableStateOf<FileNameKind?>(null) }

    suspend fun refresh() {
        val uri = facades.backup.autoBackupTreeUri()
        // provider 不给显示名时退回 uri 尾段，别让「已选目录」显示成「未选择」。
        treeName = uri?.let { facades.backup.autoBackupTreeDisplayName(context, it) ?: it.lastPathSegment }
        val listed = runCatching { facades.backup.listAutoBackups(context) }
        backups = listed.getOrDefault(emptyList())
        listFailed = uri != null && listed.isFailure
    }

    /** 读取备份包含的域并弹「选择要恢复的域」；读不了直接提示失败原因。 */
    suspend fun prepareRestore(uri: Uri) {
        val inspection = withContext(Dispatchers.IO) { facades.backup.inspectRestore(context, uri) }
        val failure = inspection.failure
        if (failure != null) {
            showToast(failure.stringRes)
            return
        }
        restorePrompt =
            RestorePrompt(
                uri = uri,
                inspection = inspection,
                selected = inspection.domains.filter { it.restorable }.map { it.domain }.toSet(),
            )
    }

    val appName = resources.getString(context.applicationInfo.labelRes)
    val createFileLauncher = rememberLauncherForActivityResult(
        contract = CreateDocument("application/zip"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { facades.backup.backup(context, uri) }
                showToast(R.string.backup_success)
            }.onFailure {
                showToast(R.string.backup_failed)
            }
        }
    }
    val getFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { prepareRestore(uri) }
    }

    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val action = treeAction
        treeAction = TreeAction.BROWSE
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                when (action) {
                    TreeAction.BROWSE -> facades.backup.adoptAutoBackupTree(context, uri, false)

                    TreeAction.ENABLE_SCHEDULE -> facades.backup.adoptAutoBackupTree(context, uri, true)

                    TreeAction.ENABLE_UPGRADE -> {
                        facades.backup.adoptAutoBackupTree(context, uri, false)
                        facades.backup.setAutoBackupOnUpgrade(context, true)
                    }
                }
            }.onFailure {
                showToast(R.string.auto_backup_fail_create)
            }
        }
    }

    // 立即备份是异步入队：worker 写完文件后只更新 lastSuccess / lastFailure，备份目录
    // 没变。执行结果也进 key，任务落库后立刻重取列表——否则要等 ON_RESUME 才刷新。
    LaunchedEffect(
        settings?.treeUri,
        settings?.lastSuccessAtMs,
        settings?.lastFailureAtMs,
        settings?.lastUpgradeBackupName,
    ) {
        refresh()
    }

    // 回到本页时重取：自动备份可能在后台跑完、目录可能被系统动过。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) scope.launch { refresh() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val failure = settings?.lastError
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { AutoBackupRepository.Failure.valueOf(it) }.getOrNull() }
    val reasonText = failure?.let { stringResource(labelRes(it)) }.orEmpty()
    val current = settings
    val timeOfDay = current?.timeOfDayMinutes ?: AutoBackupSettings.DEFAULT_TIME_OF_DAY_MINUTES
    val keepCount = current?.keepCount ?: AutoBackupSettings.DEFAULT_KEEP_COUNT
    val autoTemplate = current?.autoFileNameTemplate ?: AutoBackupSettings.DEFAULT_AUTO_FILE_NAME_TEMPLATE
    val manualTemplate = current?.manualFileNameTemplate ?: AutoBackupSettings.DEFAULT_MANUAL_FILE_NAME_TEMPLATE
    val statusText = when {
        current == null -> ""

        failure != null && current.lastFailureAtMs >= current.lastSuccessAtMs ->
            stringResource(
                R.string.auto_backup_status_failed,
                formatStatusTime(current.lastFailureAtMs),
                reasonText,
            )

        current.lastSuccessAtMs > 0 ->
            stringResource(R.string.auto_backup_status_success, formatStatusTime(current.lastSuccessAtMs))

        else -> stringResource(R.string.auto_backup_status_never)
    }

    LunoPage(
        title = stringResource(R.string.backup_settings_entry),
        onBack = onBack,
        actions = {
            LunoIconButton(
                icon = LunoIcons.RestartAlt,
                contentDescription = stringResource(hunoia.luno.design.R.string.reset),
                onClick = { showResetConfirm = true },
            )
        },
    ) {
        column {
            section(title = stringResource(R.string.auto_backup_switch)) {
                switchRow(
                    title = stringResource(R.string.auto_backup_switch),
                    subtitle = stringResource(
                        R.string.auto_backup_switch_hint,
                        formatTimeOfDay(timeOfDay),
                        keepCount,
                    ),
                    checked = current?.enabled == true,
                    onCheckedChange = { want ->
                        if (!want) {
                            scope.launch { facades.backup.setAutoBackupEnabled(context, false) }
                            return@switchRow
                        }
                        scope.launch {
                            if (facades.backup.hasAutoBackupTree(context)) {
                                facades.backup.setAutoBackupEnabled(context, true)
                            } else {
                                treeAction = TreeAction.ENABLE_SCHEDULE
                                treePicker.launch(null)
                            }
                        }
                    },
                )
                row(
                    title = stringResource(R.string.auto_backup_time),
                    subtitle = stringResource(R.string.auto_backup_time_hint, formatTimeOfDay(timeOfDay)),
                    onClick = { showTimePicker = true },
                )
                sliderRow(
                    value = keepDraft ?: keepCount.toFloat(),
                    onValueChange = { keepDraft = it },
                    onValueChangeFinished = {
                        val count = keepDraft?.roundToInt() ?: keepCount
                        keepDraft = null
                        scope.launch { facades.backup.setAutoBackupKeepCount(count) }
                    },
                    text = stringResource(R.string.auto_backup_keep_count),
                    valueRange = AutoBackupSettings.MIN_KEEP_COUNT.toFloat()..AutoBackupSettings.MAX_KEEP_COUNT.toFloat(),
                    steps = AutoBackupSettings.MAX_KEEP_COUNT - AutoBackupSettings.MIN_KEEP_COUNT - 1,
                    valueDisplay = {
                        resources.getString(R.string.auto_backup_keep_count_value, it.roundToInt())
                    },
                )
                switchRow(
                    title = stringResource(R.string.auto_backup_on_upgrade),
                    subtitle = stringResource(R.string.auto_backup_on_upgrade_hint),
                    checked = current?.backupOnUpgrade == true,
                    onCheckedChange = { want ->
                        scope.launch {
                            if (want && !facades.backup.hasAutoBackupTree(context)) {
                                treeAction = TreeAction.ENABLE_UPGRADE
                                treePicker.launch(null)
                            } else {
                                facades.backup.setAutoBackupOnUpgrade(context, want)
                            }
                        }
                    },
                )
                row(
                    title = stringResource(R.string.auto_backup_directory),
                    subtitle = treeName
                        ?: stringResource(R.string.auto_backup_directory_unset),
                    onClick = {
                        treeAction = TreeAction.BROWSE
                        treePicker.launch(null)
                    },
                )
                row(
                    title = stringResource(R.string.auto_backup_status),
                    subtitle = statusText,
                    subtitleColor = if (failure != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                row(
                    title = stringResource(R.string.auto_backup_run_now),
                    subtitle = stringResource(R.string.auto_backup_run_now_hint),
                    onClick = {
                        if (current?.hasTree() != true) {
                            showToast(R.string.auto_backup_run_need_directory)
                            return@row
                        }
                        facades.backup.runAutoBackupNow(context)
                        showToast(R.string.auto_backup_run_queued)
                    },
                )
            }
            section(title = stringResource(R.string.auto_backup_file_name_section)) {
                row(
                    title = stringResource(R.string.auto_backup_file_name_auto),
                    subtitle = BackupFileNameTemplate.render(autoTemplate, appName, System.currentTimeMillis()),
                    onClick = { fileNameEdit = FileNameKind.AUTO },
                )
                row(
                    title = stringResource(R.string.auto_backup_file_name_manual),
                    subtitle = BackupFileNameTemplate.render(manualTemplate, appName, System.currentTimeMillis()),
                    onClick = { fileNameEdit = FileNameKind.MANUAL },
                )
            }
            section(title = stringResource(R.string.backup_manual_group)) {
                row(
                    title = stringResource(R.string.backup_to_file),
                    subtitle = stringResource(R.string.backup_to_file_hint),
                    onClick = {
                        createFileLauncher.launch(
                            BackupFileNameTemplate.render(manualTemplate, appName, System.currentTimeMillis()),
                        )
                    },
                )
                row(
                    title = stringResource(R.string.restore_from_file),
                    subtitle = stringResource(R.string.restore_from_file_hint),
                    onClick = { getFileLauncher.launch("*/*") },
                )
            }
            block {
                group(title = stringResource(R.string.auto_backup_restore)) {
                    if (backups.isEmpty()) {
                        row(
                            title = stringResource(
                                if (listFailed) {
                                    R.string.auto_backup_restore_list_failed
                                } else {
                                    R.string.auto_backup_restore_empty
                                },
                            ),
                            subtitle = stringResource(R.string.auto_backup_restore_hint),
                        )
                    } else {
                        backups.forEach { file ->
                            row(
                                title = backupTitle(file),
                                subtitle = backupSubtitle(file, current?.lastUpgradeBackupName),
                                onClick = { scope.launch { prepareRestore(file.uri) } },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        AutoBackupTimePickerDialog(
            initialHour = timeOfDay / 60,
            initialMinute = timeOfDay % 60,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                showTimePicker = false
                scope.launch { facades.backup.setAutoBackupTimeOfDay(context, hour * 60 + minute) }
            },
        )
    }

    fileNameEdit?.let { kind ->
        FileNameTemplateDialog(
            titleRes = if (kind == FileNameKind.AUTO) {
                R.string.auto_backup_file_name_dialog_auto
            } else {
                R.string.auto_backup_file_name_dialog_manual
            },
            initial = if (kind == FileNameKind.AUTO) autoTemplate else manualTemplate,
            appName = appName,
            onDismiss = { fileNameEdit = null },
            onConfirm = { template ->
                fileNameEdit = null
                scope.launch {
                    if (kind == FileNameKind.AUTO) {
                        facades.backup.setAutoBackupFileNameTemplate(template)
                    } else {
                        facades.backup.setManualBackupFileNameTemplate(template)
                    }
                }
            },
        )
    }

    val prompt = restorePrompt
    if (prompt != null) {
        RestoreDomainDialog(
            inspection = prompt.inspection,
            selected = prompt.selected,
            onToggle = { domain, on ->
                restorePrompt =
                    prompt.copy(
                        selected = if (on) prompt.selected + domain else prompt.selected - domain,
                    )
            },
            onDismiss = { restorePrompt = null },
            onConfirm = {
                val domains = prompt.selected
                restorePrompt = null
                if (domains.isEmpty()) return@RestoreDomainDialog
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) { facades.backup.restoreSelected(context, prompt.uri, domains) }
                    }.onSuccess { outcome ->
                        if (outcome.isComplete) {
                            showToast(R.string.restore_success)
                        } else {
                            // 跳过的域必须说出来：备份里的那部分没有回来，不能报「恢复成功」。
                            val skipped = outcome.skipped.joinToString { resources.getString(it.domain.labelRes) }
                            showToast(resources.getString(R.string.restore_partial, skipped))
                        }
                        refresh()
                    }.onFailure {
                        showToast(R.string.restore_failed)
                    }
                }
            },
        )
    }

    if (showResetConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.reset_default_settings_warning),
            text = stringResource(R.string.reset_default_settings_warning_desc),
            destructive = true,
            onDismissRequest = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                scope.launch {
                    runCatching { facades.backup.resetAll() }
                        .onFailure {
                            showToast(R.string.restore_failed)
                        }
                }
            },
        )
    }
}

/** 恢复列表标题：去掉 `.zip` 后即用户自定义的文件名。 */
private fun backupTitle(file: AutoBackupFile): String = if (file.name.endsWith(".zip", ignoreCase = true)) file.name.dropLast(4) else file.name

/** 恢复列表的一行副标题：日期在前（保证不被长名字截断），再拼短标签。 */
@Composable
private fun backupSubtitle(
    file: AutoBackupFile,
    upgradeName: String?,
): String {
    val tag = when {
        file.isLegacy -> stringResource(R.string.auto_backup_tag_legacy)
        upgradeName != null && file.name == upgradeName -> stringResource(R.string.auto_backup_tag_upgrade)
        else -> stringResource(R.string.auto_backup_tag_auto)
    }
    val date = if (file.lastModifiedMs > 0) formatShortTime(file.lastModifiedMs) else ""
    return if (date.isNotEmpty()) "$date · $tag" else tag
}

/** 「选择要恢复的域」多选弹层。 */
@Composable
private fun RestoreDomainDialog(
    inspection: RestoreInspection,
    selected: Set<BackupDomain>,
    onToggle: (BackupDomain, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.restore_select_domains_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.restore_select_domains_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = androidx.compose.ui.Modifier
                .heightIn(max = SheetListMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            group {
                inspection.domains.forEach { option ->
                    val reason =
                        option.skipReason?.let { stringResource(skipReasonRes(it)) }.orEmpty()
                    switchRow(
                        title = stringResource(option.domain.labelRes),
                        subtitle = reason,
                        subtitleColor = MaterialTheme.colorScheme.error,
                        checked = option.domain in selected,
                        enabled = option.restorable,
                        onCheckedChange = { on -> onToggle(option.domain, on) },
                        key = option.domain,
                    )
                }
            }
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm()
                dismiss()
            },
            confirmEnabled = selected.isNotEmpty(),
        )
    }
}

/** 时间选择：M3 表盘装在底部锚定卡片里（ui-guidelines §4.4 禁止默认居中弹窗）。 */
@Composable
private fun AutoBackupTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val state = rememberLunoTimePickerState(initialHour, initialMinute)
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.auto_backup_time_dialog),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoTimePicker(state = state)
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(state.hour, state.minute)
                dismiss()
            },
        )
    }
}

private fun formatTimeOfDay(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun formatStatusTime(epochMs: Long): String = statusFormatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

private fun formatShortTime(epochMs: Long): String = shortTimeFormatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
