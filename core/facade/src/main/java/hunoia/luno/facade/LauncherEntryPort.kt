package hunoia.luno.facade

import android.content.Context
import android.content.Intent

/**
 * Luno 自身入口的 Intent 工厂（桌面快捷方式 / 图标别名用）。
 *
 * 启动 Activity 归 `:app`（Manifest 与进程入口都在那里），功能模块只描述「打开哪个
 * 入口」。快捷方式发布发生在 `App.onCreate` / 配置观察里，没有组合上下文，因此用
 * 进程级注入（与 `AppContext` 同形），而不是 `CompositionLocal`。
 */
interface LauncherEntryPort {
    /** 主界面入口：显式组件 + `ACTION_VIEW`（ShortcutService 要求 intent 带 action）。 */
    fun homeIntent(context: Context): Intent

    /** 快捷搜索入口（桌面快捷方式「搜索」用）。 */
    fun searchIntent(context: Context): Intent

    /** 动作深链入口：`ActionDeepLinkActivity` + data URI。 */
    fun actionDeepLinkIntent(
        context: Context,
        deepLinkUri: String,
    ): Intent
}

/** [LauncherEntryPort] 的进程级注入点；`:app` 在 `onCreate` 安装实现。 */
object LauncherEntry {
    @Volatile
    private var port: LauncherEntryPort? = null

    fun install(value: LauncherEntryPort) {
        port = value
    }

    fun homeIntent(context: Context): Intent = require().homeIntent(context)

    fun searchIntent(context: Context): Intent = require().searchIntent(context)

    fun actionDeepLinkIntent(
        context: Context,
        deepLinkUri: String,
    ): Intent = require().actionDeepLinkIntent(context, deepLinkUri)

    private fun require(): LauncherEntryPort = port ?: error("LauncherEntryPort 未安装：请在 :app 的 onCreate 注入")
}
