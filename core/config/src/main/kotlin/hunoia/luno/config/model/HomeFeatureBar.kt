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

/** 默认启用的两张卡（调色板 + 到达提示动效）。 */
private const val AlertPalette = "alert.palette"
private const val AlertEffect = "alert.effect"

private const val MaxFeatureCards = 8

/**
 * 解析前兜底：去重（保留先出现的）、截到上限。
 *
 * 空列表保留为空（= 隐藏整区），不回默认——默认只由「缺键」的构造器给出，用户主动清空是显式选择。
 * 配置可能来自手改 / 降级安装，不能在数据类 `init` 里 `require`；读侧统一过这里。
 * 未知 id 保留：卡片是否还存在由渲染侧按注册表过滤（模块被移除时不留空位靠的是那里）。
 */
fun HomeFeatureBar.sanitized(): HomeFeatureBar = HomeFeatureBar(items = items.distinct().take(MaxFeatureCards))
