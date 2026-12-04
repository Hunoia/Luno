package hunoia.luno.runtime.floatball.alert.engine

import hunoia.luno.config.model.alert.CoverPreset
import hunoia.luno.runtime.floatball.alert.AlertLayerPlan
import hunoia.luno.runtime.floatball.alert.AlertPlayPlan
import hunoia.luno.runtime.floatball.alert.AlertRenderStyle
import hunoia.luno.runtime.floatball.alert.CoverSpec
import kotlin.math.roundToInt

/**
 * 锁屏 Cover 预设 → 播放计划。
 *
 * 与到达提示的 [AlertPlanFactory] 分开：Cover 不进配置层的 AlertFamily，
 * 这里直接构造 `AlertLayerPlan(style = Cover)`，复用舞台窗的 Cover 绘制器。
 * 锁屏 Cover 只画黑（没有配色 / 调色板），这是「黑色慢慢覆盖全屏」的硬口径。
 * 纯 JVM，可单测；锁屏、试播、服务未运行兜底共用这一条路径。
 */
internal object CoverPlanFactory {

    fun build(
        preset: CoverPreset,
        tier: Float = 1f,
        seed: Int = 0,
    ): AlertPlayPlan {
        val layer = buildLayer(preset, tier) ?: return AlertPlayPlan(layers = emptyList(), seed = seed)
        return AlertPlayPlan(layers = listOf(layer), seed = seed)
    }

    private fun buildLayer(
        preset: CoverPreset,
        tier: Float,
    ): AlertLayerPlan? {
        if (!preset.paramsMatchFamily()) return null
        val cycle = (preset.effectiveBaseMillis * tier / preset.speedScale)
            .roundToInt()
            .coerceAtLeast(1)
        val spec = CoverSpec(
            family = preset.family,
            amplitude = preset.amplitude.coerceIn(0f, 1f),
            curve = preset.curve.coerceIn(1f, 4f),
            radial = preset.radial,
            wipe = preset.wipe,
            bands = preset.bands,
            tiles = preset.tiles,
            shards = preset.shards,
        )
        return AlertLayerPlan(
            style = AlertRenderStyle.Cover,
            cycles = preset.effectiveCycles,
            cycleMillis = cycle,
            brightness = preset.intensityScale.coerceIn(0.02f, 2f),
            spec = spec,
            palette = null,
            presetId = preset.id,
            layerId = preset.id,
        )
    }
}
