package hunoia.luno.design.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController

/**
 * 页面级导航控制器。`:app` 与 `:service` 的页面宿主各自提供；
 * 默认缺省抛错，避免静默拿空控制器。
 *
 * 从 `:feature:actions` 下沉到 `:ui:design`：它是导航基础设施，不属于动作库。
 */
val LocalNavController = staticCompositionLocalOf<NavController> { error("No NavController provided") }
