package hunoia.luno.core.extension

/**
 * 插件贡献者标记：功能模块向系统声明「我贡献了什么」的唯一入口。
 *
 * 一个模块对象可以同时实现多个贡献接口（页面 / 动作 / 设置 / 首页卡片）。
 * 只做标记，不携带字段：携带全部字段的「上帝接口」会把所有模块拖进所有依赖。
 */
interface FeatureContributor {
    /** 功能身份；不声明 = 只贡献扩展点、不参与首页/设置/开关。 */
    val entry: FeatureEntry? get() = null
}

/** 插件运行在哪个进程；`:service` 只实例化非 MAIN 的插件。 */
enum class FeatureProcess { MAIN, SERVICE, BOTH }

/**
 * 功能身份：首页卡片、设置入口、功能开关、进程归属都从这里读。
 *
 * [iconId] 是 `LunoIcons.id`（与动作库 iconKey 同一命名空间）；契约层不引 Compose。
 */
data class FeatureEntry(
    val id: String,
    val label: String,
    val iconId: String,
    val process: FeatureProcess = FeatureProcess.BOTH,
    val homeCard: HomeCard? = null,
    val settingsPageId: String? = null,
)

/** 首页「功能」区的一张卡片；预览样式由 `previewKey` 交给 UI 层解释。 */
data class HomeCard(
    val title: String,
    val subtitle: String,
    val iconId: String,
    val previewKey: String? = null,
)

/** 设置页里的一条功能入口。 */
data class SettingsEntry(
    val id: String,
    val label: String,
    val iconId: String,
    val pageId: String? = null,
)

/**
 * 一个可被动作 / 搜索 / 首页 / 手势直达的页面。
 *
 * [target] 决定怎么打开：切一级 tab、走类型安全路由、或交给 `:app` 注册的自定义 opener。
 */
data class PageEntry(
    val id: String,
    val label: String,
    val iconId: String,
    val target: PageTarget,
)

sealed interface PageTarget {
    /** 切到主页一级 tab（`MainTab` 的 id）。 */
    data class Tab(val tabId: String) : PageTarget

    /** 类型安全路由对象，由所属模块自行声明并标注序列化。 */
    data class Route(val route: Any) : PageTarget

    /** 模块自定义打开方式，`:app` 按 key 注册 opener。 */
    data class Custom(val key: String) : PageTarget
}

interface PageContributor : FeatureContributor {
    val pages: List<PageEntry>
}

interface SettingsContributor : FeatureContributor {
    val entries: List<SettingsEntry>
}

interface HomeContributor : FeatureContributor {
    val cards: List<HomeCard>
}
