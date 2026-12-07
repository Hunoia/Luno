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
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.appearance.ThemeMode
import hunoia.luno.domain.tune.TuneConfig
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
