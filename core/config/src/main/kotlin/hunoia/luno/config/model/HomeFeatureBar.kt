package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 主页「功能」区的卡片编排：顺序即展示顺序。
 *
 * 存的是模块声明的卡片 id（`HomeCard.id`，见 `FeatureCatalog`），不是某个中心枚举——
 * 加一张卡只需要模块自己声明，不必改这里。空列表 = 整区隐藏（合法的「我不用」选择），
 * 缺键才回落默认。
 */
@Serializable
@Keep
data class HomeFeatureBar(
    val items: List<String> = DEFAULT,
) {
    companion object {
        val DEFAULT: List<String> = listOf(AlertPalette, AlertEffect)
    }
}

/** 默认启用的两张卡（调色板 + 到达提示动效）：与旧配置 / 旧备份的默认行为一致。 */
private const val AlertPalette = "alert.palette"
private const val AlertEffect = "alert.effect"

private const val MaxFeatureCards = 8

/**
 * 旧版枚举名 → 卡片 id。
 *
 * 1.8 起卡片由模块声明（字符串 id），旧备份里的 `HomeFeature` 枚举名照样能读：
 * 解码成字符串不会失败，这里再归一成新 id。枚举已删除，故只保留这一张只读映射表。
 */
private val legacyCardIds: Map<String, String> = mapOf(
    "Palette" to AlertPalette,
    "AlertEffect" to AlertEffect,
    "Appearance" to "home.appearance",
    "SearchEngine" to "search.engine",
    "DispatchRules" to "recognition.dispatch",
    "Clipboard" to "clipboard",
    "AppFreeze" to "appcontrol",
)

/**
 * 解析前兜底：旧枚举名归一、去重（保留先出现的）、截到上限。
 *
 * 空列表保留为空（= 隐藏整区），不回默认——默认只由「缺键」的构造器给出，用户主动清空是显式选择。
 * 配置可能来自手改、旧备份或降级安装，不能在数据类 `init` 里 `require`；读侧统一过这里。
 * 未知 id 保留：卡片是否还存在由渲染侧按注册表过滤（模块被移除时不留空位靠的是那里）。
 */
fun HomeFeatureBar.sanitized(): HomeFeatureBar {
    val normalized = items.map { legacyCardIds[it] ?: it }
    return HomeFeatureBar(items = normalized.distinct().take(MaxFeatureCards))
}
