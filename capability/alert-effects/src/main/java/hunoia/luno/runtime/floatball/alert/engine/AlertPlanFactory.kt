package hunoia.luno.runtime.floatball.alert.engine

import hunoia.luno.config.model.NotificationAlertSettings
import hunoia.luno.config.model.alert.AlertColorRef
import hunoia.luno.config.model.alert.AlertLayerCategory
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertPlaybackPolicy
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.AlertRandomPresetId
import hunoia.luno.config.model.alert.gradientEasingOf
import hunoia.luno.config.model.alert.paletteById
import hunoia.luno.core.effect.AlertConcurrency
import hunoia.luno.core.effect.AlertContent
import hunoia.luno.core.effect.AlertEffectRequest
import hunoia.luno.runtime.floatball.alert.AlertPaletteSpec
import hunoia.luno.runtime.floatball.alert.toSpec
import kotlin.random.Random

/**
 * 配置 → 渲染计划：**一个预设 → 各启用层** → [AlertRenderPlan]。
 *
 * 纯 JVM，可单测；不弹窗、不读渲染状态。通知到达、试播、外部调用、编辑器试播共用这一条路径：
 * 调用侧只负责给出 `appPackage / anchor / 档位`，其余都在这里决定。
 *
 * v5 起没有内置素材：可播的只有素材库里的用户预设。
 */
object AlertPlanFactory {

    /** 当前可用的全部预设：素材库里带层的用户预设。 */
    fun presets(library: AlertLibrary): Map<String, AlertPreset> {
        val map = LinkedHashMap<String, AlertPreset>()
        library.presets.filter { it.layers.isNotEmpty() }.forEach { map[it.id] = it }
        return map
    }

    /** 可供选择 / 编辑的预设。 */
    fun presetsForPicker(library: AlertLibrary): List<AlertPreset> = presets(library).values.filter { it.layers.isNotEmpty() }

    /** 随机挑一个预设（「随机预设」模式）：池为空返回 null = 本次不播。 */
    fun randomPreset(library: AlertLibrary, seed: Int = Random.nextInt()): AlertPreset? {
        val pool = presetsForPicker(library)
        if (pool.isEmpty()) return null
        return pool[Random(seed).nextInt(pool.size)]
    }

    /**
     * 选择值 → 预设：具体 id 查库，[AlertRandomPresetId] 走随机挑一个。
     *
     * 到达提示 / 动作动效 / 触钮动效共用；锁屏动画不走预设库，不使用这条路径。
     */
    fun resolvePreset(
        library: AlertLibrary,
        selectionId: String?,
        seed: Int = Random.nextInt(),
    ): AlertPreset? = if (selectionId == AlertRandomPresetId) {
        randomPreset(library, seed)
    } else {
        selectionId?.let { presets(library)[it] }
    }

    /**
     * 当前配置 → 渲染计划：总开关关闭 / 未选预设时返回空计划。
     *
     * @param tierFor 应用动效档位倍率（1 = 标准档），按层类别折叠进速度。
     */
    fun build(
        alert: NotificationAlertSettings,
        library: AlertLibrary,
        appPackage: String? = null,
        content: AlertContent? = null,
        tierFor: (AlertLayerCategory) -> Float = { 1f },
        seed: Int = 0,
    ): AlertRenderPlan {
        if (!alert.enabled) return AlertRenderPlan(layers = emptyList(), seed = seed)
        val preset = resolvePreset(library, alert.presetId, seed)
        val presetId = preset?.id ?: alert.presetId ?: ""
        return buildFromPreset(
            preset = preset,
            presetId = presetId,
            library = library,
            appPackage = appPackage,
            content = content,
            intensityScale = alert.intensityScale,
            speedScale = alert.speedScale,
            tierFor = tierFor,
            seed = seed,
        )
    }

    /** 外部请求 → 渲染计划（预设 id 由请求声明，层与宿主由预设决定）。 */
    fun buildFromRequest(
        request: AlertEffectRequest,
        library: AlertLibrary,
        appPackage: String? = null,
        tierFor: (AlertLayerCategory) -> Float = { 1f },
        seed: Int = request.seed ?: 0,
    ): AlertRenderPlan = buildFromPreset(
        preset = presets(library)[request.presetId],
        presetId = request.presetId,
        library = library,
        appPackage = appPackage,
        content = request.content,
        intensityScale = (request.intensity ?: 1f).coerceIn(0f, 2f),
        speedScale = request.speed,
        tierFor = tierFor,
        seed = seed,
        // 外部 API 的并发语义写在请求里（已发布契约），预设策略只作用于内部三条路径。
        playbackPolicy = when (request.concurrency) {
            AlertConcurrency.Reject -> AlertPlaybackPolicy.Skip
            AlertConcurrency.Replace -> AlertPlaybackPolicy.Replace
            AlertConcurrency.Queue -> AlertPlaybackPolicy.Queue
        },
    )

    /** 编辑器 / 试播：直接播一份（可能未落盘的）预设。 */
    fun buildFromPreset(
        preset: AlertPreset?,
        presetId: String,
        library: AlertLibrary,
        appPackage: String? = null,
        content: AlertContent? = null,
        intensityScale: Float = 1f,
        speedScale: Float = 1f,
        tierFor: (AlertLayerCategory) -> Float = { 1f },
        seed: Int = 0,
        playbackPolicy: AlertPlaybackPolicy = preset?.playbackPolicy ?: AlertPlaybackPolicy.Skip,
    ): AlertRenderPlan = AlertRenderPlanBuilder.build(
        preset = preset,
        presetId = presetId,
        paletteFor = paletteResolver(library),
        appPackage = appPackage,
        intensityScale = intensityScale,
        speedScale = speedScale,
        tierForKind = tierFor,
        seed = seed,
        content = content,
        playbackPolicy = playbackPolicy,
    )

    /** 颜色引用 → 渲染用调色板：逐色 > 素材库 / 内置调色板 > 跟随预设自身颜色。 */
    fun paletteResolver(library: AlertLibrary): (AlertColorRef) -> AlertPaletteSpec? = { ref ->
        when {
            ref.colors.isNotEmpty() -> AlertPaletteSpec(
                colors = ref.colors.take(hunoia.luno.config.model.alert.AlertLimits.MaxPaletteColors),
            )

            ref.paletteId != null -> ref.paletteId?.let { paletteId ->
                library.paletteById(paletteId)?.toSpec(library.gradientEasingOf(paletteId))
            }

            else -> null
        }
    }
}
