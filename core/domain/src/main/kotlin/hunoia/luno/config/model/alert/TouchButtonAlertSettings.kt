package hunoia.luno.config.model.alert

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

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
