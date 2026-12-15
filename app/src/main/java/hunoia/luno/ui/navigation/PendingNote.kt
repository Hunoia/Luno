package hunoia.luno.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 待处理的「从快速搜索打开笔记」请求（主进程内）。
 *
 * 快搜面板是 `:service` 的独立窗口，只能带 Intent extra 拉起主界面；
 * Activity 收到后写入这里，导航图消费一次即清空（与 [PendingHabitDetail] 同型）。
 */
object PendingNote {
    private val _noteId = MutableStateFlow<String?>(null)
    val noteId: StateFlow<String?> = _noteId.asStateFlow()

    fun request(value: String) {
        _noteId.value = value.takeIf { it.isNotBlank() }
    }

    fun consume() {
        _noteId.value = null
    }
}
