package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 锁屏时刻动效：自包含的一份全屏覆盖（Cover）。
 *
 * 不再引用预设库：形态 / 幅度 / 曲线 / 时长 / 循环 / 颜色 / 强度 / 速度都在本数据里。
 * 旧配置的 `presetId` / `randomize` 只用于识别并重置（见 [hasLegacyBinding]），不参与播放。
 */
@Serializable
@Keep
data class MomentAlertSettings(
    val enabled: Boolean = false,
    /** 全屏覆盖参数：遮罩 / 峰值不透明度 / 节奏 + 各形态自己的参数。 */
    val cover: CoverParams = CoverParams(),
    /** 单循环时长（ms），读时夹到 [BaseMillisMin]..[BaseMillisMax]。 */
    val baseMillis: Int = BaseMillisDefault,
    /** 循环次数，读时夹到 [CyclesMin]..[CyclesMax]。 */
    val cycles: Int = CyclesDefault,
    /** 颜色引用：调色板优先；空 = 跟随主题主色。 */
    val color: AlertColorRef = AlertColorRef(),
    /** 强度（50–200，UI 下限）：乘进覆盖的 alpha。 */
    val intensityPercent: Int = 100,
    /** 速度（25–400）：缩放单循环与总时长。 */
    val speedPercent: Int = 100,
    /** 旧锁屏预设绑定：仅用于识别并重置，不迁移、不播放。 */
    @SerialName("presetId")
    val legacyPresetId: String? = null,
    /** 旧「随机预设」开关：仅用于识别并重置。 */
    @SerialName("randomize")
    val legacyRandomize: Boolean = false,
) {
    val intensityScale: Float
        get() =
            intensityPercent.coerceIn(
                AlertLimits.IntensityMin,
                AlertLimits.IntensityMax,
            ) / 100f

    val speedScale: Float
        get() = speedPercent.coerceIn(AlertLimits.SpeedMin, AlertLimits.SpeedMax) / 100f

    val effectiveBaseMillis: Int
        get() = baseMillis.coerceIn(BaseMillisMin, BaseMillisMax)

    val effectiveCycles: Int
        get() = cycles.coerceIn(CyclesMin, CyclesMax)

    /** 旧配置是否还带着已废弃的锁屏预设 / 随机绑定。 */
    val hasLegacyBinding: Boolean
        get() = legacyPresetId != null || legacyRandomize

    /** 开关打开且没有待清理的旧绑定时才播。 */
    val playable: Boolean
        get() = enabled && !hasLegacyBinding

    /** 丢弃旧绑定并关掉开关；新配置原样返回。 */
    fun withoutLegacy(): MomentAlertSettings = if (!hasLegacyBinding) {
        this
    } else {
        copy(enabled = false, legacyPresetId = null, legacyRandomize = false)
    }

    companion object {
        const val BaseMillisDefault = 1_000
        const val BaseMillisMin = 200
        const val BaseMillisMax = 4_000
        const val CyclesDefault = 1
        const val CyclesMin = 1
        const val CyclesMax = 10
    }
}

private const val LockAlertPresetId = "__lock_alert__"
private const val LockAlertLayerId = "__lock_cover__"

/**
 * 锁屏配置 → 单层 Cover 预设（播放与试播共用同一条构造）。
 *
 * [fallbackColor] 只在没选调色板时注入：试播走服务侧舞台，舞台的兜底色是「到达提示颜色」，
 * 锁屏页的「跟随主题主色」需要把主题色显式带进层里才不会试播成别的颜色。
 */
fun MomentAlertSettings.toAlertPreset(fallbackColor: Int? = null): AlertPreset {
    val layerColor = if (
        color.paletteId == null &&
        color.colors.isEmpty() &&
        fallbackColor != null
    ) {
        color.copy(colors = listOf(fallbackColor))
    } else {
        color
    }
    return AlertPreset(
        id = LockAlertPresetId,
        name = "",
        layers = listOf(
            AlertLayer(
                id = LockAlertLayerId,
                enabled = true,
                family = AlertFamily.Cover,
                timing = AlertTiming(
                    baseMillis = effectiveBaseMillis,
                    cycles = effectiveCycles,
                ),
                color = layerColor,
                opacity = 1f,
                cover = cover,
            ),
        ),
    )
}

/**
 * 触钮动效：按下即播；每个触钮单独绑一个预设（镜像钮共用源钮 id）。
 *
 * 绑定值可以是 [AlertRandomPresetId]（每次按下随机挑一个）。
 * 强度 / 速度是触钮这一类的独立一套，与锁屏 / 到达 / 动作互不影响。
 */
@Serializable
@Keep
data class TouchButtonAlertSettings(
    val enabled: Boolean = false,
    val intensityPercent: Int = 100,
    val speedPercent: Int = 100,
    val bindings: Map<String, String> = emptyMap(),
) {
    val intensityScale: Float
        get() =
            intensityPercent.coerceIn(
                AlertLimits.IntensityMin,
                AlertLimits.IntensityMax,
            ) / 100f

    val speedScale: Float
        get() = speedPercent.coerceIn(AlertLimits.SpeedMin, AlertLimits.SpeedMax) / 100f

    fun presetFor(buttonId: String): String? = bindings[buttonId]

    fun withBinding(
        buttonId: String,
        presetId: String?,
    ): TouchButtonAlertSettings {
        val next = bindings.toMutableMap()
        if (presetId == null) next.remove(buttonId) else next[buttonId] = presetId
        return copy(bindings = next)
    }

    fun withoutPreset(presetId: String): TouchButtonAlertSettings = copy(bindings = bindings.filterValues { it != presetId })

    /** 删触钮 / 清理孤儿时摘掉不再存在的按钮绑定。 */
    fun retainButtons(buttonIds: Set<String>): TouchButtonAlertSettings = copy(bindings = bindings.filterKeys { it in buttonIds })
}
