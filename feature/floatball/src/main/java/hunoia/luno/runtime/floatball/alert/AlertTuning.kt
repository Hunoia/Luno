package hunoia.luno.runtime.floatball.alert

import kotlin.math.pow

/**
 * 到达提示动效的**调校参数**（需求确认口径：每类目一个家族，类内各样式的单循环基准
 * 与曲线常量各按观感定值；类内通用旋钮见各类的设置块）。
 *
 * 这里只放「量的区间映射」之外的曲线形状常量（衰减 stop、层占比、缓动指数、辉光比例）
 * 与每样式的单循环基准；用户可调的旋钮区间在 `FloatBallDefaults` 里登记（滑杆约束与
 * 绘制映射同源），随 `AlertPlayPlan` / `AlertLayerPlan` / `AlertEffectSpec` 下发。
 * 所有 dp 值按 dp 语义命名，绘制处 `.dp.toPx()` 换算；改动任一值都应先试播确认观感。
 */

/**
 * 首尾淡入淡出包络占比：整段时长的这个比例内从 0 升到 1、再从 1 落到 0。
 * 所有「整段播完即止」的效果都乘这个包络，避免最后一帧还在全亮就戛然而止。
 */
internal const val AlertEnvelopeShare = 0.10f

/**
 * 屏幕边缘呼吸光（AGSL 距离场）：辉光沿圆角屏缘按距离指数衰减，alpha 按 sin 包络呼吸。
 * 强度映射 alpha 峰值；光带宽度（衰减尺度）、屏缘圆角、衰减硬度是用户旋钮。
 */
internal object EdgeGlowTuning {
    /** alpha 峰值下/上限：亮度旋钮的映射区间（sin 包络的乘数）。 */
    const val PeakAlphaMin = 0.25f
    const val PeakAlphaMax = 0.8f

    /** 外侧衰减（px）：圆角裁掉的区域外辉光快速收尾，避免角外残留硬边。 */
    const val OuterFalloffDp = 12f
}

/**
 * 胶囊本体脉冲：沿胶囊轮廓叠 3 层嵌套描边辉光（核心描边 + 两层逐级加宽减淡的光晕），
 * 亮度按 sin 包络呼吸。辉光宽度 / 光晕强度是用户旋钮（[PulseSpec]）。
 */
internal object PulseTuning {
    /** 光晕层宽度倍数（由内到外）。 */
    const val GlowWidthScale1 = 2.4f
    const val GlowWidthScale2 = 4f

    /** 光晕层 alpha 占峰值增量的比例（由内到外）。 */
    const val GlowAlphaFraction1 = 0.45f
    const val GlowAlphaFraction2 = 0.18f

    /** 峰值增量下/上限：亮度旋钮的映射区间（呼吸顶点的描边亮度增量）。 */
    const val BoostMin = 0.3f
    const val BoostMax = 0.8f
}

/**
 * 胶囊边框流光：一道亮带沿边框自左向右扫过，主带后随一道更宽更暗的拖尾，
 * 扫动位置缓出（收尾减速）。主带宽度 / 拖尾宽度 / 拖尾浓度 / 方向是用户旋钮（[ShimmerSpec]）。
 */
internal object ShimmerTuning {
    /** 扫动位置缓出指数：1 = 匀速，>1 起步快、收尾减速。 */
    const val SweepEaseExp = 1.35f

    /** 主带 alpha 峰值下/上限：亮度旋钮的映射区间。 */
    const val PeakAlphaMin = 0.35f
    const val PeakAlphaMax = 0.9f

    /** 沿轮廓扫光的分段数：主带 / 拖尾各按小段绘制（沿线渐变，不掉角）。 */
    const val BandSlices = 12
    const val TrailSlices = 8
}

/** 屏缘采样内缩（dp）：边缘效果都贴屏缘画，取一个统一内缩量，避免被裁切。 */
internal object EdgeFrameTuning {
    const val InsetDp = 6f
}

/** 量 0..1 → 区间 [min, max] 线性映射（各效果共用此小工具，不共用观感量本身）。 */
internal fun Float.lerpInRange(min: Float, max: Float): Float = min + (max - min) * this

/** 量 0..1 → 缓出曲线：k = 1 退化为线性，k > 1 起步快、收尾减速。 */
internal fun Float.easedOut(exp: Float): Float = 1f - (1f - this).pow(exp)
