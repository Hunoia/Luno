package hunoia.luno.records.record

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.records.R
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 记录项 CSV 导出 / 导入（纯函数见 [EntryCsv]）：SAF 免权限读写；导入先预览再确认写入。
 *
 * 入口是记录列表页顶栏菜单（[EntryDataTransferMenuItems]），确认弹层挂在页面 `dialogs` 槽。
 */
@Stable
class EntryDataTransfer internal constructor(
    val importPlan: MutableState<EntryImportPlan?>,
    internal val launchImport: () -> Unit,
    internal val launchExport: () -> Unit,
)

@Composable
fun rememberEntryDataTransfer(): EntryDataTransfer {
    val context = LocalContext.current
    val config by EntryCenter.config.collectAsStateWithLifecycle(
        initialValue = EntryCenter.latestConfig(),
    )
    val exportDoneText = stringResource(R.string.entry_export_done)
    val exportFailedText = stringResource(R.string.entry_export_failed)
    val importFailedText = stringResource(R.string.entry_import_failed)
    val plan = remember { mutableStateOf<EntryImportPlan?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            val text = encodeEntryCsv(config)
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    ?: error("open output failed")
            }.isSuccess
            showToast(if (ok) exportDoneText else exportFailedText)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            if (text == null) {
                showToast(importFailedText)
            } else {
                plan.value = parseEntryCsv(text, config)
            }
        }
    }

    return remember(importLauncher, exportLauncher) {
        EntryDataTransfer(
            importPlan = plan,
            launchImport = { importLauncher.launch("*/*") },
            launchExport = { exportLauncher.launch("luno_entries_${LocalDate.now()}.csv") },
        )
    }
}

@Composable
fun EntryDataTransferMenuItems(transfer: EntryDataTransfer) {
    LunoDropdownMenuItem(
        text = stringResource(R.string.entry_import),
        leadingIcon = { Icon(LunoIcons.FileOpen.vector, contentDescription = null) },
        onClick = transfer.launchImport,
    )
    LunoDropdownMenuItem(
        text = stringResource(R.string.entry_export),
        leadingIcon = { Icon(LunoIcons.FileDownload.vector, contentDescription = null) },
        onClick = transfer.launchExport,
    )
}

/** 导入预览确认：先展示将新增的记录项 / 事件 / 跳过行数，确认后事务落库。 */
@Composable
fun EntryDataTransferDialogs(transfer: EntryDataTransfer) {
    val scope = rememberCoroutineScope()
    val doneTemplate = stringResource(R.string.entry_import_done)
    transfer.importPlan.value?.let { plan ->
        val newEntries = plan.newEntries.size
        val newEvents = plan.events.size
        val skipped = plan.skippedRows
        ConfirmDialog(
            title = stringResource(R.string.entry_import_confirm_title),
            text = stringResource(
                R.string.entry_import_confirm_text,
                newEntries,
                newEvents,
                skipped,
            ),
            confirmLabel = stringResource(R.string.entry_import_confirm_action),
            onDismissRequest = { transfer.importPlan.value = null },
            onConfirm = {
                val doneMessage = String.format(java.util.Locale.ROOT, doneTemplate, newEntries, newEvents, skipped)
                scope.launch {
                    EntryCenter.importEntries(plan.newEntries, plan.events)
                    transfer.importPlan.value = null
                    showToast(doneMessage)
                }
            },
        )
    }
}
