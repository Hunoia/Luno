package hunoia.luno.runtime.gesturepanel

/** 滑动指示绘制 / 手感的集中常数：避免同一口径散在几个函数里各自写一份。 */
internal object SwipeIndicatorDefaults {
    /** 波幅最多占当前凸起的比例。 */
    const val WaveAmplitudeBudget = 0.45f

    /** 纵向漂移会吃掉多少振幅预算。 */
    const val WaveDriftBudget = 0.25f

    /** 纵向漂移在中段额外顶起的比例。 */
    const val WaveDriftHump = 0.15f

    /** 相位 → 正弦角度的换算（秒 → 弧度）。 */
    const val WavePhaseRate = 2.6f

    /** 彗尾换向的切向速度阈值（px/s）。 */
    const val CometEnterThreshold = 0.6f
    const val CometExitThreshold = 0.05f

    /** 果冻挤压：速度归一化除数与最大挤压量。 */
    const val JellyStretchDivisor = 900f
    const val JellyStretchLimit = 0.35f
}
