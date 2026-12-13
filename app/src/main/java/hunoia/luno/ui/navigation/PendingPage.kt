package hunoia.luno.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 跨进程打开页面的 Intent 键：`:service` 只发 id，主进程解析成 [hunoia.luno.core.extension.PageTarget]。 */
object PageExtras {
    const val EXTRA_PAGE_ID: String = "luno.page.id"
}

/**
 * 待处理的页面请求：Activity 冷启动 / 热启动都只写这里，
 * 导航图就绪后由 `SideGestureApp` 消费一次。
 */
object PendingPage {

    private val state = MutableStateFlow<String?>(null)

    val requested: StateFlow<String?> = state

    fun request(pageId: String) {
        state.value = pageId
    }

    fun consume() {
        state.value = null
    }
}
