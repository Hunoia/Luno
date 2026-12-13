package hunoia.luno.design.navigation

import androidx.navigation.NavController
import hunoia.luno.core.extension.PageCatalog
import hunoia.luno.core.extension.PageTarget

/**
 * 按页面 id 打开**另一个模块**声明的页面：跨 feature 导航不引入编译期依赖。
 *
 * 模块间直接 `import` 对方的 route 类型会把两个 feature 绑在一起（重则成环：
 * picker ↔ floatball、floatball ↔ link 都真实存在）。页面身份已在 `PageCatalog` 里，
 * 这里只解析 `PageTarget.Route`。
 *
 * 一级 tab / 自定义打开方式需要 `:app` 的组装根，仍走 `PageRouter`。
 * 参数化页面（需要带 id 进页）无法只靠 pageId，调用方只能直接持有 route 类型——
 * 这是有意保留的例外，规模小且方向单一。
 */
fun NavController.openPage(pageId: String) {
    // 与点击跳转同一把节流闸门：过渡期连点不应把同一页压两层。
    if (!pageTapGuard.tryAcquire()) return
    val target = PageCatalog.byId(pageId)?.target
    if (target is PageTarget.Route) navigate(target.route)
}

/** 页面 id 跳转共用一个闸门：窗口语义与 `rememberGuardedNavigate` 一致。 */
private val pageTapGuard = NavTapGuard()
