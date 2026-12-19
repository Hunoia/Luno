package hunoia.luno.ui.component.page

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import hunoia.luno.design.R
import hunoia.luno.ui.component.sheet.ConfirmDialog

/**
 * 显式保存编辑页的草稿状态。
 *
 * 字段交互只改 [draft]；是否写盘由页面在保存回调里判断，不要在 UI 回调里直接落库。
 * [dirty] 与 [initial] 做结构相等比较；[commit] 在保存成功且仍停留在本页时对齐基线。
 */
@Stable
class EditDraftState<T> internal constructor(initial: T, initialDraft: T = initial) {
    var initial by mutableStateOf(initial)
        private set
    var draft by mutableStateOf(initialDraft)
        private set

    val dirty: Boolean get() = draft != initial

    fun update(transform: (T) -> T) {
        draft = transform(draft)
    }

    fun set(value: T) {
        draft = value
    }

    fun reset() {
        draft = initial
    }

    /** 保存成功后对齐基线（离开页面时无需调用，防止返回动画期间又被判脏）。 */
    fun commit() {
        initial = draft
    }
}

/**
 * 可保存草稿状态；[saver] 负责把草稿值转成 saveable（默认仅内存，不跨进程恢复）。
 */
@Composable
fun <T> rememberEditDraft(
    vararg inputs: Any?,
    saver: Saver<T, Any>? = null,
    init: () -> T,
): EditDraftState<T> {
    if (saver == null) {
        return remember(*inputs) { EditDraftState(init()) }
    }
    return rememberSaveable(*inputs, saver = editDraftSaver(saver)) { EditDraftState(init()) }
}

private fun <T> editDraftSaver(itemSaver: Saver<T, Any>): Saver<EditDraftState<T>, Any> = Saver(
    save = { state ->
        val initial = with(itemSaver) { save(state.initial) }
        val draft = with(itemSaver) { save(state.draft) }
        if (initial == null || draft == null) null else arrayListOf(initial, draft)
    },
    restore = { saved ->
        val values = saved as? List<*> ?: return@Saver null
        val initialValue = values.getOrNull(0)
        val draftValue = values.getOrNull(1) ?: initialValue
        if (initialValue == null || draftValue == null) return@Saver null
        val initial = itemSaver.restore(initialValue) ?: return@Saver null
        val draft = itemSaver.restore(draftValue) ?: initial
        EditDraftState(initial, draft)
    },
)

/**
 * 显式保存编辑页的返回守卫：dirty 时先确认放弃，无改动直接返回；[enabled] = false 时忽略返回
 * （例如保存进行中）。系统返回与顶栏返回共用 [guardedBack]。
 */
@Stable
class EditPageGuardState internal constructor() {
    internal var dirty by mutableStateOf(false)
    internal var enabled by mutableStateOf(true)
    internal var onBack: () -> Unit = {}
    internal var onDiscard: () -> Unit = {}
    var showDiscard by mutableStateOf(false)
        private set

    val guardedBack: () -> Unit = {
        if (enabled) {
            if (dirty) showDiscard = true else onBack()
        }
    }

    fun dismissDiscard() {
        showDiscard = false
    }

    fun confirmDiscard() {
        if (!showDiscard) return
        showDiscard = false
        onDiscard()
    }
}

@Composable
fun rememberEditPageGuard(
    dirty: Boolean,
    enabled: Boolean = true,
    onBack: () -> Unit,
    onDiscard: (() -> Unit)? = null,
): EditPageGuardState {
    val state = remember { EditPageGuardState() }
    state.dirty = dirty
    state.enabled = enabled
    state.onBack = onBack
    state.onDiscard = onDiscard ?: onBack
    BackHandler(enabled = enabled && !state.showDiscard) { state.guardedBack() }
    return state
}

/** 编辑页放弃修改确认弹层，放进 `LunoPage(dialogs = { ... })`。 */
@Composable
fun EditDiscardDialog(guard: EditPageGuardState) {
    if (guard.showDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.discard_unsaved_title),
            text = stringResource(R.string.discard_unsaved_desc),
            confirmLabel = stringResource(R.string.discard_changes),
            onDismissRequest = guard::dismissDiscard,
            onConfirm = guard::confirmDiscard,
        )
    }
}
