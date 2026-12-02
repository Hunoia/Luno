package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 主页「特色功能」区可展示的功能项。
 *
 * 只承载语义 id，图标 / 文案 / 跳转目标 / 预览样式都在 app 层映射（同 [HomeTab] 与 `toMainTab()`）。
 * 默认启用的就是原先设计确定的两项（调色板 + 到达提示动效），旧配置 / 旧备份缺键时保持原行为。
 */
@Serializable
@Keep
enum class HomeFeature {
    /** 调色板库：内置与自定义色卡浏览。 */
    Palette,

    /** 到达提示动效 / 预设库。 */
    AlertEffect,

    /** 主题外观：主题色、背景、圆角等。 */
    Appearance,

    /** 搜索引擎设置。 */
    SearchEngine,

    /** 链接分发规则。 */
    DispatchRules,

    /** 剪贴板记录与管理。 */
    Clipboard,

    /** 应用冻结。 */
    AppFreeze,
}

/**
 * 主页「特色功能」区的卡片编排：顺序即展示顺序。
 *
 * 数量可调（默认 2 张）；空列表 = 整区隐藏（合法的「我不用」选择），缺键才回落默认。
 * 不是固定两张——候选池里的功能可自由增删 / 排序。
 */
@Serializable
@Keep
data class HomeFeatureBar(
    val items: List<HomeFeature> = DEFAULT,
) {
    companion object {
        val DEFAULT: List<HomeFeature> = listOf(HomeFeature.Palette, HomeFeature.AlertEffect)
    }
}

private const val MaxFeatureCards = 8

/**
 * 解析前兜底：去重（保留先出现的）、截到上限。
 *
 * 空列表保留为空（= 隐藏整区），不回默认——默认只由「缺键」的构造器给出，用户主动清空是显式选择。
 * 配置可能来自手改、旧备份或降级安装，不能在数据类 `init` 里 `require`；读侧统一过这里。
 */
fun HomeFeatureBar.sanitized(): HomeFeatureBar {
    val cleaned = items.distinct().take(MaxFeatureCards)
    return HomeFeatureBar(items = cleaned)
}
