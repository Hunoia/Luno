package hunoia.luno.core.extension

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.Flow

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
 * 功能身份：功能开关、进程归属都从这里读。
 *
 * [iconId] 是 `LunoIcons.id`（与动作库 iconKey 同一命名空间）；契约层不引 Compose。
 */
data class FeatureEntry(
    val id: String,
    val label: String,
    val iconId: String,
    val process: FeatureProcess = FeatureProcess.BOTH,
)

/** 首页「功能」区的一张卡片；预览样式由 `previewKey` 交给 UI 层解释。 */
data class HomeCard(
    /** 持久化 id：`HomeFeatureBar.items` 存的就是它，改名 = 丢用户编排。 */
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val iconId: String,
    /** 打开哪个页面（`PageCatalog` 的 Route 页 id）。 */
    val pageId: String,
    /** 预览构图；UI 侧按 key 解释，未知 key 回落默认构图。 */
    val previewKey: String,
)

/** 设置页的分组；顺序即渲染顺序（见 [SettingsGroup] 的声明顺序）。 */
enum class SettingsGroup { FEATURES, EFFECTS, EXTERNAL_LINK, ACTIONS, SYSTEM }

/**
 * 设置页里的一条功能入口。
 *
 * [pageId] 必须是 `PageCatalog` 里的 Route 页：行点击 = `openPage(pageId)`，
 * 因此入口与页面注册同源，不再靠 `:feature:home` 手抄回调。
 * [duplicateOfCard] 非空时，该卡片出现在主页功能区就隐藏本行（同一入口不重复）。
 * [liveSubtitle] 给需要实时状态的副标题（计数 / 授权状态）：模块自己订阅配置，
 * UI 只负责收集并解析，`liveSubtitle` 优先于 [subtitleRes]。
 */
data class SettingsEntry(
    val id: String,
    val group: SettingsGroup,
    /** 组内顺序；留空档（10 / 20 / 30）便于插行。 */
    val order: Int,
    @StringRes val labelRes: Int,
    val iconId: String,
    val pageId: String,
    @StringRes val subtitleRes: Int? = null,
    val liveSubtitle: Flow<SettingsSubtitle>? = null,
    val duplicateOfCard: String? = null,
)

/** 设置行副标题的两种形态：普通字符串 / 复数（数量）。由 UI 侧解析成文案。 */
sealed interface SettingsSubtitle {
    data class Text(
        @StringRes val res: Int,
        val args: List<Any> = emptyList(),
    ) : SettingsSubtitle

    data class Plural(
        @PluralsRes val res: Int,
        val count: Int,
    ) : SettingsSubtitle
}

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

/** 设置页入口：模块声明自己的行，`:feature:home` 只按 [SettingsGroup] 聚合渲染。 */
interface SettingsContributor : FeatureContributor {
    val entries: List<SettingsEntry>
}

/** 首页功能区卡片：模块声明自己的卡，`:feature:home` 只按用户编排排序渲染。 */
interface HomeContributor : FeatureContributor {
    val cards: List<HomeCard>
}
