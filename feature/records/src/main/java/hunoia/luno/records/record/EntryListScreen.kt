package hunoia.luno.records.record

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryInputMode
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.records.R
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch

/**
 * 记录项列表整页：记录中心「查看全部」的落点（统一列表）。
 *
 * 内容复用 [EntryListContent]（今日分组 + 各预设卡片 + 撤销口径单一实现），
 * 这里只补页面骨架、新建入口与记数录入弹层（复用记账数字键盘）。
 */
@Composable
fun EntryListScreen(
    onBack: () -> Unit,
    onOpenEntry: (entryId: String) -> Unit,
    onNewEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    var recordingId by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val recording = recordingId?.let { id -> config.entryById(id) }
    val menuState = rememberLunoMenuState()
    val transfer = rememberEntryDataTransfer()

    LunoPage(
        title = stringResource(R.string.entry_list_title),
        modifier = modifier,
        onBack = onBack,
        actions = {
            LunoMenuIconButton(
                state = menuState,
                icon = LunoIcons.MoreVert,
                contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
            )
            LunoDropdownMenu(state = menuState) {
                EntryDataTransferMenuItems(transfer)
            }
            PressIconButton(onClick = onNewEntry) {
                Icon(
                    imageVector = LunoIcons.Add.vector,
                    contentDescription = stringResource(R.string.entry_add),
                )
            }
        },
        dialogs = {
            EntryDataTransferDialogs(transfer)
        },
    ) {
        EntryListContent(
            onOpenEntry = onOpenEntry,
            onNewEntry = onNewEntry,
            onRecordNumber = { recordingId = it },
            state = rememberLazyListState(),
        )
    }

    if (recording != null) {
        EntryRecordDialog(
            entry = recording,
            onDismiss = { recordingId = null },
            onSave = { event ->
                scope.launch {
                    val ok = EntryCenter.addEvent(event)
                    if (!ok) showToast(R.string.trend_record_full)
                }
                recordingId = null
            },
        )
    }
}

/** 某记录项的「记一笔」入口（记录中心卡片 / 列表共用）。 */
internal fun Entry.quickRecordLabel(): Int = when (form) {
    EntryForm.CHECK -> R.string.entry_today_check_confirm_title

    EntryForm.COUNT -> if (inputMode == hunoia.luno.config.model.records.EntryInputMode.Step) {
        R.string.entry_today_check_confirm_action
    } else {
        R.string.entry_record_number
    }

    EntryForm.NOTE -> R.string.entry_note_add
}
