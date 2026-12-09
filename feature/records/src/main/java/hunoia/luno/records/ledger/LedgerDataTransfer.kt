package hunoia.luno.records.ledger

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 账单导入 / 导出（CSV，SAF 免权限）的 UI 侧状态与弹层。
 *
 * 入口是记账页顶栏 `⋮`（[LedgerDataTransferMenuItems]），确认弹层挂在页面的 `dialogs` 槽
 * （[LedgerDataTransferDialogs]）。解析 / 编码本身仍是 `:feature:records` 的纯函数
 * （[parseLedgerCsv] / [encodeLedgerCsv]），这里只做文件读写与写库编排。
 */
@Stable
class LedgerDataTransfer internal constructor(
    /** 待确认的导入计划；null = 没有进行中的导入。 */
    val importPlan: MutableState<LedgerImportPlan?>,
    internal val launchImport: () -> Unit,
    internal val launchExport: () -> Unit,
)

/**
 * 记住一份导入 / 导出会话：SAF 启动器与文件读写都在这里，页面只负责放菜单项和弹层。
 *
 * 字符串与配置在组合期先取好，协程里不再碰 `stringResource` / `collect`。
 */
@Composable
fun rememberLedgerDataTransfer(): LedgerDataTransfer {
    val context = LocalContext.current
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val exportDoneText = stringResource(R.string.ledger_export_done)
    val exportFailedText = stringResource(R.string.ledger_export_failed)
    val importFailedText = stringResource(R.string.ledger_import_failed)
    val plan = remember { mutableStateOf<LedgerImportPlan?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            val text = encodeLedgerCsv(config)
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
                plan.value = parseLedgerCsv(text, config)
            }
        }
    }

    return remember(importLauncher, exportLauncher) {
        LedgerDataTransfer(
            importPlan = plan,
            launchImport = { importLauncher.launch("*/*") },
            launchExport = { exportLauncher.launch("luno_ledger_${LocalDate.now()}.csv") },
        )
    }
}

/** 顶栏 `⋮` 菜单里的两条数据项：导入 / 导出。 */
@Composable
fun LedgerDataTransferMenuItems(transfer: LedgerDataTransfer) {
    LunoDropdownMenuItem(
        text = stringResource(R.string.ledger_import),
        leadingIcon = { Icon(LunoIcons.FileOpen.vector, contentDescription = null) },
        onClick = transfer.launchImport,
    )
    LunoDropdownMenuItem(
        text = stringResource(R.string.ledger_export),
        leadingIcon = { Icon(LunoIcons.FileDownload.vector, contentDescription = null) },
        onClick = transfer.launchExport,
    )
}

/** 导入预览确认：先给出将写入 / 跳过的数量，确认后才落库。 */
@Composable
fun LedgerDataTransferDialogs(transfer: LedgerDataTransfer) {
    val scope = rememberCoroutineScope()
    val doneTemplate = stringResource(R.string.ledger_import_done)
    transfer.importPlan.value?.let { plan ->
        val importedCount = plan.entries.size
        val skippedCount = plan.skippedRows
        val newCategoryCount = plan.newDefinitions.count { it.isCategory }
        val newAccountCount = plan.newDefinitions.count { it.isAccount }
        ConfirmDialog(
            title = stringResource(R.string.ledger_import_confirm_title),
            text = pluralStringResource(
                R.plurals.ledger_import_confirm_text,
                importedCount,
                importedCount,
                skippedCount,
                newCategoryCount,
                newAccountCount,
            ),
            confirmLabel = stringResource(R.string.ledger_import_confirm_action),
            onDismissRequest = { transfer.importPlan.value = null },
            onConfirm = {
                val doneMessage = String.format(java.util.Locale.ROOT, doneTemplate, importedCount, skippedCount)
                scope.launch {
                    plan.newDefinitions.forEach { LedgerCenter.upsertDefinition(it) }
                    plan.entries.forEach { LedgerCenter.addEntry(it) }
                    transfer.importPlan.value = null
                    showToast(doneMessage)
                }
            },
        )
    }
}
