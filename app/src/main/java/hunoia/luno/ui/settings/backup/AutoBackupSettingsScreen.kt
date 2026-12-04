package hunoia.luno.ui.settings.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.material3.MaterialTheme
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
import hunoia.luno.R
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.backup.AutoBackupFile
import hunoia.luno.config.backup.AutoBackupRepository
import hunoia.luno.config.backup.RestorePrecheckResult
import hunoia.luno.domain.backup.AutoBackupCenter
import hunoia.luno.domain.backup.labelRes
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.facade.LocalFacades
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val statusFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * 备份与恢复设置页：定时自动备份（开关、目录、状态、立即备份、从自动备份恢复），
 * 以及手动备份/从文件恢复；重置入口在右上角。
 *
 * 全部经 [AutoBackupCenter]（设备本地状态 + 调度）与 `AppGraph.backup`（打包/恢复），
 * 页面本身不碰 DataStore 与 SAF 细节。
 */
@Composable
fun AutoBackupSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val facades = LocalFacades.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by AutoBackupCenter.settings.collectAsStateWithLifecycle(initialValue = null)
    var treeName by remember { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf<List<AutoBackupFile>>(emptyList()) }
    var listFailed by remember { mutableStateOf(false) }

    /** 选目录的意图：true = 用户正在开开关，选完直接进开启态。 */
    var pendingEnable by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val appName = resources.getString(context.applicationInfo.labelRes)
    val dateStamp = java.time.LocalDateTime.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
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
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                facades.backup.precheckRestore(context, uri)
            }
            when (result) {
                RestorePrecheckResult.Passed -> {
                    pendingRestore = uri
                    showRestoreConfirm = true
                }

                is RestorePrecheckResult.Failed -> showToast(result.reason.stringRes)
            }
        }
    }

    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) {
            pendingEnable = false
            return@rememberLauncherForActivityResult
        }
        val enable = pendingEnable
        pendingEnable = false
        scope.launch {
            runCatching { AutoBackupCenter.adoptTree(context, uri, enable = enable) }
                .onFailure {
                    showToast(R.string.auto_backup_fail_create)
                }
        }
    }

    suspend fun refresh() {
        val uri = AutoBackupCenter.treeUri()
        // provider 不给显示名时退回 uri 尾段，别让「已选目录」显示成「未选择」。
        treeName = uri?.let { AutoBackupCenter.treeDisplayName(context, it) ?: it.lastPathSegment }
        val listed = runCatching { AutoBackupCenter.listBackups(context) }
        backups = listed.getOrDefault(emptyList())
        listFailed = uri != null && listed.isFailure
    }

    // 立即备份是异步入队：worker 写完文件后只更新 lastSuccess / lastFailure，备份目录
    // 没变。执行结果也进 key，任务落库后立刻重取列表——否则要等 ON_RESUME 才刷新。
    LaunchedEffect(
        settings?.treeUri,
        settings?.lastSuccessAtMs,
        settings?.lastFailureAtMs,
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
    val reasonText = failure?.let { stringResource(it.labelRes()) }.orEmpty()
    val current = settings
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
                    subtitle = stringResource(R.string.auto_backup_switch_hint),
                    checked = current?.enabled == true,
                    onCheckedChange = { want ->
                        if (!want) {
                            scope.launch { AutoBackupCenter.setEnabled(context, false) }
                            return@switchRow
                        }
                        scope.launch {
                            if (AutoBackupCenter.hasStoredTree(context)) {
                                AutoBackupCenter.setEnabled(context, true)
                            } else {
                                pendingEnable = true
                                treePicker.launch(null)
                            }
                        }
                    },
                )
                row(
                    title = stringResource(R.string.auto_backup_directory),
                    subtitle = treeName
                        ?: stringResource(R.string.auto_backup_directory_unset),
                    onClick = {
                        pendingEnable = false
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
                        AutoBackupCenter.runNow(context)
                        showToast(R.string.auto_backup_run_queued)
                    },
                )
            }
            section(title = stringResource(R.string.backup_manual_group)) {
                row(
                    title = stringResource(R.string.backup_to_file),
                    subtitle = stringResource(R.string.backup_to_file_hint),
                    onClick = { createFileLauncher.launch("${appName}_$dateStamp.zip") },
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
                                title = file.name,
                                subtitle = if (file.lastModifiedMs > 0) {
                                    formatStatusTime(file.lastModifiedMs)
                                } else {
                                    stringResource(R.string.auto_backup_restore_hint)
                                },
                                onClick = {
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            facades.backup.precheckRestore(context, file.uri)
                                        }
                                        when (result) {
                                            RestorePrecheckResult.Passed -> {
                                                pendingRestore = file.uri
                                                showRestoreConfirm = true
                                            }

                                            is RestorePrecheckResult.Failed -> showToast(result.reason.stringRes)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // 组合期捕获：确认时 onDismissRequest 已先清掉 pendingRestore。
    val restoreUri = pendingRestore
    if (showRestoreConfirm && restoreUri != null) {
        ConfirmDialog(
            title = stringResource(R.string.restore_confirm_title),
            text = stringResource(R.string.restore_confirm_desc),
            onDismissRequest = {
                showRestoreConfirm = false
                pendingRestore = null
            },
            onConfirm = {
                showRestoreConfirm = false
                pendingRestore = null
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) { facades.backup.restore(context, restoreUri) }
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

private fun formatStatusTime(epochMs: Long): String = statusFormatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
