package hunoia.luno.floatball.settings.alert

import hunoia.luno.config.model.alert.AlertColorRef
import hunoia.luno.config.model.alert.AlertFamily
import hunoia.luno.config.model.alert.AlertLayer
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertLimit
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.AlertPresetKind
import hunoia.luno.config.model.alert.AlertTiming
import hunoia.luno.config.model.alert.CapsuleParams
import hunoia.luno.config.model.alert.EdgeParams
import hunoia.luno.config.model.alert.ParticleEmitter
import hunoia.luno.config.model.alert.ParticleLook
import hunoia.luno.config.model.alert.ParticleMotion
import hunoia.luno.config.model.alert.ParticleParams
import hunoia.luno.config.model.alert.RevealParams
import hunoia.luno.config.model.alert.RingParams
import hunoia.luno.config.model.alert.WashParams
import hunoia.luno.config.model.alert.allPalettes
import java.util.UUID

/**
 * 预设 / 层编辑的纯数据操作（无 Compose、可单测）。
 *
 * 复制层时复制参数并可记 [AlertLayer.sourcePresetId]（旧内置素材快照口径的遗留字段，
 * 仅展示，播放不依赖）。
 */

/** 把 [layer] 追加到预设末尾（调用方负责先判 [AlertPreset.addBlockedBy]）。 */
internal fun AlertPreset.withAddedLayer(layer: AlertLayer): AlertPreset = copy(
    layers = layers + layer,
    kind = if (layers.isEmpty()) AlertPresetKind.Single else AlertPresetKind.Combo,
)

/** 替换同 id 的层；id 不存在时原样返回（不偷偷追加）。 */
internal fun AlertPreset.withReplacedLayer(layer: AlertLayer): AlertPreset = copy(layers = layers.map { if (it.id == layer.id) layer else it })

internal fun AlertPreset.withoutLayer(layerId: String): AlertPreset = copy(layers = layers.filterNot { it.id == layerId })

/** 改绘制顺序：[-1] 上移、[+1] 下移；越界时原样返回。 */
internal fun AlertPreset.withMovedLayer(layerId: String, delta: Int): AlertPreset {
    val index = layers.indexOfFirst { it.id == layerId }
    if (index < 0) return this
    val target = (index + delta).coerceIn(0, layers.lastIndex)
    if (target == index) return this
    val mutable = layers.toMutableList()
    val layer = mutable.removeAt(index)
    mutable.add(target, layer)
    return copy(layers = mutable)
}

/** 复制一层（新 id，名称加「副本」后缀由 UI 负责传递）。 */
internal fun AlertLayer.duplicated(): AlertLayer = copy(id = newLayerId())

internal fun newUserPresetId(): String = "user_${UUID.randomUUID()}"

/** 新建预设：一个默认屏缘层，打开就能播，不等用户先拼。 */
internal fun newUserPreset(name: String): AlertPreset = AlertPreset(
    id = newUserPresetId(),
    name = name,
    kind = AlertPresetKind.Single,
    layers = listOf(blankLayer(AlertFamily.Edge, newLayerId())),
)

/** 空白层：按族给一份能直接播的默认参数（不是全零，否则加完像没加）。 */
internal fun blankLayer(family: AlertFamily, id: String = newLayerId()): AlertLayer {
    val base = AlertLayer(
        id = id,
        enabled = true,
        family = family,
        timing = AlertTiming(baseMillis = 1000),
        color = AlertColorRef(),
    )
    return when (family) {
        AlertFamily.Edge -> base.copy(edge = EdgeParams())

        AlertFamily.Ring -> base.copy(ring = RingParams())

        AlertFamily.Capsule -> base.copy(capsule = CapsuleParams())

        AlertFamily.Wash -> base.copy(wash = WashParams())

        AlertFamily.Particles -> base.copy(
            particle = ParticleParams(
                emitter = ParticleEmitter(count = 40),
                motion = ParticleMotion(),
                look = ParticleLook(),
            ),
        )

        AlertFamily.Reveal -> base.copy(reveal = RevealParams())
    }
}

/** 素材库里的全部调色板候选（含内置，按 [AlertLibrary.allPalettes][hunoia.luno.config.model.alert.allPalettes] 口径取）。 */
internal fun AlertLibrary.paletteChoices(): List<hunoia.luno.config.model.alert.AlertPalette> = allPalettes()

/** 该预设还能不能再加一层；不能时返回原因（UI 显示禁用状态）。 */
internal fun AlertPreset.addBlockedReason(family: AlertFamily): AlertLimit? = addBlockedBy(family)

/** 重名避让：base、base (2)、base (3)…（素材库 / 导入共用）。 */
internal fun uniquePresetName(base: String, existing: Collection<String>): String {
    val trimmed = base.trim().ifBlank { "效果" }
    if (trimmed !in existing) return trimmed
    var index = 2
    while ("$trimmed ($index)" in existing) index++
    return "$trimmed ($index)"
}

/** 预设（组合）最多 5 层，编辑器文案用。 */
internal const val MaxEnabledLayers = AlertLimits.MaxEnabledLayers
// ---------------------------------------------------------------- 层参数替换助手

internal fun AlertLayer.withLook(look: hunoia.luno.config.model.alert.ParticleLook): AlertLayer = copy(particle = particle?.copy(look = look))

internal fun AlertLayer.withMotion(motion: hunoia.luno.config.model.alert.ParticleMotion): AlertLayer = copy(particle = particle?.copy(motion = motion))

internal fun AlertLayer.withReveal(reveal: hunoia.luno.config.model.alert.RevealParams): AlertLayer = copy(reveal = reveal)
