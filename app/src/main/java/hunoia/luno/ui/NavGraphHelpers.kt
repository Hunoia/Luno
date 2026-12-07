package hunoia.luno.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.appearance.ThemeMode
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.page.pageCoverExit
import hunoia.luno.ui.component.page.pageCoverPopEnter
import hunoia.luno.ui.component.page.pagePopEnter
import hunoia.luno.ui.component.page.pagePushExit
import hunoia.luno.ui.navigation.Home
import hunoia.luno.ui.navigation.LedgerAssets
import hunoia.luno.ui.theme.pageSurfaceColor
import kotlin.reflect.KType

/**
 * 导航图的公共助手（原先内联在 `SideGestureApp`，按文件体量门禁拆出）。
 */

/**
 * 二级页目的地：强制铺页面底色（`Surface`），进出场默认由调用方给（见 NavHost 的 pagePush*）。
 */
internal inline fun <reified T : Any> NavGraphBuilder.myComposable(
    typeMap: Map<KType, @JvmSuppressWildcards NavType<*>> = emptyMap(),
    deepLinks: List<NavDeepLink> = emptyList(),
    noinline enterTransition: (
        AnimatedContentTransitionScope<NavBackStackEntry>.() -> @JvmSuppressWildcards
        EnterTransition?
    )? =
        null,
    noinline exitTransition: (
        AnimatedContentTransitionScope<NavBackStackEntry>.() -> @JvmSuppressWildcards
        ExitTransition?
    )? =
        null,
    noinline popEnterTransition: (
        AnimatedContentTransitionScope<NavBackStackEntry>.() -> @JvmSuppressWildcards
        EnterTransition?
    )? =
        enterTransition,
    noinline popExitTransition: (
        AnimatedContentTransitionScope<NavBackStackEntry>.() -> @JvmSuppressWildcards
        ExitTransition?
    )? =
        exitTransition,
    noinline sizeTransform: (
        AnimatedContentTransitionScope<NavBackStackEntry>.() -> @JvmSuppressWildcards
        SizeTransform?
    )? =
        null,
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        typeMap = typeMap,
        deepLinks = deepLinks,
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition,
        sizeTransform = sizeTransform,
    ) { navBackStackEntry ->
        Surface(modifier = Modifier.fillMaxSize(), color = pageSurfaceColor()) {
            content(navBackStackEntry)
        }
    }
}

/**
 * 主页目的地：默认 push 转场之上叠加唯一的覆盖边——记账页左滑进资产（ui-guidelines §5.1）。
 *
 * 覆盖式转场只按路由分流，不在此写裸 `Transition.None`：原地不动走
 * [hunoia.luno.ui.component.page.pageCoverExit] / [hunoia.luno.ui.component.page.pageCoverPopEnter]。
 */
internal fun NavGraphBuilder.homeDestination(
    pageDirection: Float,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    myComposable<Home>(
        exitTransition = {
            if (targetState.destination.hasRoute<hunoia.luno.ui.navigation.LedgerAssets>()) {
                pageCoverExit()
            } else {
                pagePushExit(pageDirection)
            }
        },
        popEnterTransition = {
            if (initialState.destination.hasRoute<hunoia.luno.ui.navigation.LedgerAssets>()) {
                pageCoverPopEnter()
            } else {
                pagePopEnter(pageDirection)
            }
        },
        content = content,
    )
}

/** 把主题切到某套调色板：库卡片与查看页菜单共用同一份写入。 */
internal suspend fun applyPaletteTheme(paletteId: String) {
    val current = TuneConfig.latestAdvanced().ui.theme
    TuneConfig.updateAdvanced { advanced ->
        advanced.copy(
            ui = advanced.ui.copy(
                theme = current.copy(
                    mode = ThemeMode.Palette,
                    paletteId = paletteId,
                    seedIndex = current.seedIndex.coerceIn(
                        0,
                        AlertLimits.MaxPaletteColors - 1,
                    ),
                ),
            ),
        )
    }
}
