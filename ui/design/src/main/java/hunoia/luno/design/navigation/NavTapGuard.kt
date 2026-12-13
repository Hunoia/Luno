package hunoia.luno.design.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavController
import hunoia.luno.ui.theme.NavTapGuardMillis

/**
 * 点击跳转的节流闸门。
 *
 * 页面过渡（约 300ms）期间旧页仍在组合里、仍可点：连点会连续 `navigate` 两次，
 * 同一个二级页被压两层，返回要退两次。`LunoRow` 的按压缩放防抖只管动画，不管点击。
 *
 * 刻意用**时间窗口**而不是 `currentBackStackEntry.lifecycle` 判定：后者依赖 Navigation
 * 在过渡期把 entering entry 置为 STARTED、结束时才 RESUMED 的内部行为，版本一变就静默失效。
 *
 * 只拦「点击触发的跳转」；程序化一次性请求（跨进程 pending、通知点击）仍走裸 `navigate`，
 * 否则会被窗口吞掉。`popBackStack` 暂不纳入。
 *
 * 从 `:feature:actions` 下沉到 `:ui:design`：它是导航基础设施，每个模块的 `NavContributor`
 * 都要用它，不该让模块为了节流闸门去依赖动作库。
 */
class NavTapGuard(
    private val windowMillis: Long = NavTapGuardMillis,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    // 初值取「很久以前」而不是 0：注入时钟从 0 起算时，首次调用不能被自己拦掉。
    private var lastAt = Long.MIN_VALUE / 2

    fun tryAcquire(): Boolean {
        val now = clock()
        if (now - lastAt < windowMillis) return false
        lastAt = now
        return true
    }
}

/** 页面内的点击跳转入口：窗口内重复点击只放行第一次。 */
@Composable
fun rememberGuardedNavigate(
    navController: NavController,
    guard: NavTapGuard = remember { NavTapGuard() },
): (Any) -> Unit = remember(navController, guard) {
    { route -> if (guard.tryAcquire()) navController.navigate(route) }
}
