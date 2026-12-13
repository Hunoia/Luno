package hunoia.luno.ui.navigation

import androidx.navigation.NavHostController
import hunoia.luno.core.extension.PageCatalog
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.home.MainTab
import hunoia.luno.home.PendingHomeTab

/**
 * 页面路由：把 `PageCatalog` 里的 [PageTarget] 落成一次真实导航。
 *
 * 这是 `internal.openPage` 的主进程终点，也是 `:service` 与 UI 之间唯一的页面入口。
 * 页面清单来自模块声明（`PageContributor`），这里不再按 `pageId` 写 `when`。
 */
object PageRouter {

    private val customOpeners = LinkedHashMap<String, (NavHostController) -> Unit>()

    /** 模块自定义打开方式（`PageTarget.Custom`）；`:app` 组装时注册。 */
    fun registerCustom(key: String, opener: (NavHostController) -> Unit) {
        customOpeners[key] = opener
    }

    fun open(nav: NavHostController, pageId: String) {
        when (val target = PageCatalog.byId(pageId)?.target) {
            is PageTarget.Tab -> MainTab.fromSavedName(target.tabId)?.let(PendingHomeTab::request)
            is PageTarget.Route -> nav.navigate(target.route)
            is PageTarget.Custom -> customOpeners[target.key]?.invoke(nav)
            null -> Unit
        }
    }
}
