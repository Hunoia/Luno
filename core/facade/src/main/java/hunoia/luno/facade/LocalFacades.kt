package hunoia.luno.facade

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 门面注入点（architecture §8.4）。契约模块自带注入点，组件库 `:ui:design` 因此不必依赖门面层。
 *
 * 页面与状态持有者只读 [LocalFacades]，不直接引用 `:app` 的组装根；`:app` 在根部
 * `CompositionLocalProvider(LocalFacades provides AppGraph)` 注入实现。
 *
 * 用 `staticCompositionLocalOf`：值在进程内稳定，变化时整棵子树重建是可接受的代价。
 */
val LocalFacades = staticCompositionLocalOf<Facades> {
    FacadeHost.current()
}

/**
 * 进程级门面注入点：`App.onCreate` 安装 [AppGraph]，供没有组合上下文的代码以及
 * `:service` 进程里的浮层组合（悬浮窗 / 面板，不在 MainActivity 的 provider 子树下）兜底。
 */
object FacadeHost {
    @Volatile
    private var installed: Facades? = null

    fun install(facades: Facades) {
        installed = facades
    }

    fun current(): Facades = installed
        ?: error("LocalFacades 未注入：请在 root 用 CompositionLocalProvider 提供，或在 App.onCreate 安装 FacadeHost")
}
