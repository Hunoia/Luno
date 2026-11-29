package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * 锁屏时刻动效：自包含的全屏覆盖（Cover）预设库。
 *
 * 与到达提示的通用预设库完全独立：只有锁屏页能新建 / 编辑 Cover。
 * 随机只从已保存预设里纯随机抽，允许连续抽中同一个；没有预设时开关可开但不可播。
 */
@Serializable
@Keep
data class MomentAlertSettings(
    val enabled: Boolean = false,
    /** 当前编辑 / 非随机播放的预设；null = 未选，UI 取第一个。 */
    val presetId: String? = null,
    /** 每次锁屏从 [presets] 纯随机抽一个；只影响播放，不影响本页编辑对象。 */
    val randomize: Boolean = false,
    val presets: List<CoverPreset> = emptyList(),
) {
    /** 过滤参数块与族不自洽的脏预设（旧数据 / 手改 JSON）。 */
    val playablePresets: List<CoverPreset>
        get() = presets.filter { it.paramsMatchFamily() }

    /** 开关打开且有可播预设才真的播；空库 / 脏数据都静默跳过。 */
    val playable: Boolean
        get() = enabled && playablePresets.isNotEmpty()

    /** 当前编辑 / 非随机播放的预设：指定 id 缺失时回落到第一个。 */
    fun selectedPreset(): CoverPreset? {
        val pool = playablePresets
        if (pool.isEmpty()) return null
        return presetId?.let { id -> pool.firstOrNull { it.id == id } } ?: pool.first()
    }

    /** 播放时解析成具体预设：随机开就抽一个，否则用当前选中。 */
    fun resolvePreset(seed: Int = Random.nextInt()): CoverPreset? {
        if (!playable) return null
        if (!randomize) return selectedPreset()
        val pool = playablePresets
        return pool[Random(seed).nextInt(pool.size)]
    }

    /** 删除一个预设；删的是当前选中时按列表顺序补一个。 */
    fun withoutPreset(id: String): MomentAlertSettings {
        val remaining = presets.filterNot { it.id == id }
        val nextId = if (presetId == id) remaining.firstOrNull()?.id else presetId
        return copy(presets = remaining, presetId = nextId)
    }
}

/** Cover 的五个渲染族：族内靠参数调出小类，不再为每个小类加枚举。 */
@Serializable
@Keep
enum class CoverFamily { Radial, Wipe, Bands, Tiles, Shards }

/** 一个可保存 / 可随机的锁屏 Cover 预设：所有参数都在这里，不依赖全局旋钮。 */
@Serializable
@Keep
data class CoverPreset(
    val id: String,
    val name: String,
    val family: CoverFamily = CoverFamily.Radial,
    val radial: RadialCover? = RadialCover(),
    val wipe: WipeCover? = null,
    val bands: BandsCover? = null,
    val tiles: TilesCover? = null,
    val shards: ShardsCover? = null,
    /** 单循环时长（ms），读时夹到 [BaseMillisMin]..[BaseMillisMax]。 */
    val baseMillis: Int = BaseMillisDefault,
    /** 循环次数，读时夹到 [CyclesMin]..[CyclesMax]。 */
    val cycles: Int = CyclesDefault,
    /** 颜色引用：调色板优先；空 = 跟随主题主色。 */
    val color: AlertColorRef = AlertColorRef(),
    /** 峰值不透明度。 */
    val amplitude: Float = 1f,
    /** 覆盖进度曲线指数（越大越后段发力）。 */
    val curve: Float = 2f,
    /** 强度（50–200）：乘进覆盖的 alpha。 */
    val intensityPercent: Int = 100,
    /** 速度（25–400）：缩放单循环与总时长。 */
    val speedPercent: Int = 100,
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

    /** 当前族是否有参数块；其余族允许保留，切回时恢复原参数。 */
    fun paramsMatchFamily(): Boolean = when (family) {
        CoverFamily.Radial -> radial != null
        CoverFamily.Wipe -> wipe != null
        CoverFamily.Bands -> bands != null
        CoverFamily.Tiles -> tiles != null
        CoverFamily.Shards -> shards != null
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

/** 空预设：只保留当前族自己的参数块，其余为 null。 */
fun blankCoverPreset(
    family: CoverFamily,
    name: String,
    id: String,
): CoverPreset = CoverPreset(
    id = id,
    name = name,
    family = family,
    radial = RadialCover().takeIf { family == CoverFamily.Radial },
    wipe = WipeCover().takeIf { family == CoverFamily.Wipe },
    bands = BandsCover().takeIf { family == CoverFamily.Bands },
    tiles = TilesCover().takeIf { family == CoverFamily.Tiles },
    shards = ShardsCover().takeIf { family == CoverFamily.Shards },
)

/** 径向族：圆盘 / 圆瞳 / 时钟 / 螺旋共用同一套极坐标遮罩。 */
@Serializable
@Keep
data class RadialCover(
    val originX: Float = 0.5f,
    val originY: Float = 0.5f,
    /** 边缘羽化（0–1）。 */
    val softness: Float = 0.5f,
    /** 起始内孔半径（0 = 圆盘；>0 = 圆瞳收孔）。 */
    val innerRadius: Float = 0f,
    val startAngleDeg: Float = 0f,
    /** 扫过角：360 = 整圆；<360 = 时钟扫过。 */
    val sweepDeg: Float = 360f,
    val clockwise: Boolean = true,
    /** 螺旋圈数：0 = 纯径向；>0 = 旋转螺旋。 */
    val spiralTurns: Float = 0f,
    /** 螺旋臂数。 */
    val arms: Int = 1,
    /** 横纵比（1 = 正圆；>1 椭圆）。 */
    val aspect: Float = 1f,
    /** 内孔边缘强调描边（dp）。 */
    val rimDp: Float = 0f,
    val rimAlpha: Float = 0.8f,
)

/** 线性擦除族：亮缝 / 幕布 / 斜扫 / 对角共用一套沿轴推进的遮罩。 */
@Serializable
@Keep
data class WipeCover(
    /** 推进轴角度（度）；0 = 水平，90 = 垂直。 */
    val angleDeg: Float = 0f,
    /** true = 两侧向中间合拢；false = 单侧扫过。 */
    val twoSided: Boolean = true,
    /** 单侧扫过时的方向。 */
    val reverse: Boolean = false,
    /** 分界线的中心偏移（-0.5..0.5）。 */
    val offset: Float = 0f,
    /** 边缘羽化（0–1）。 */
    val softness: Float = 0.12f,
    /** 亮缝厚度（dp）；0 = 无亮缝。 */
    val seamDp: Float = 10f,
    /** 亮缝强度（0–1）。 */
    val seamGlow: Float = 0.9f,
)

/** 条带族：百叶 / 棋盘条带。 */
@Serializable
@Keep
data class BandsCover(
    val count: Int = 7,
    /** 条带方向（度）。 */
    val angleDeg: Float = 0f,
    /** 奇偶条带的相位差（0–1）。 */
    val stagger: Float = 0.45f,
    /** 单条带占比（0.1–1）。 */
    val bandRatio: Float = 0.75f,
    /** true = 从中心向两侧展开；false = 从两侧向中心合拢。 */
    val fromCenter: Boolean = false,
    /** 奇偶条带反向。 */
    val alternate: Boolean = true,
    /** 条带边缘羽化（0–1）。 */
    val softness: Float = 0.1f,
    /** 整体相位偏移（0–1）。 */
    val offset: Float = 0f,
)

/** 像素格的出现顺序（参数，不是族）。 */
@Serializable
@Keep
enum class TileOrder { Center, Random, RowMajor, ColumnMajor, Diagonal }

/** 网格族：像素格 / 马赛克 / 溶解。 */
@Serializable
@Keep
data class TilesCover(
    val columns: Int = 8,
    val rows: Int = 16,
    val order: TileOrder = TileOrder.Center,
    val originX: Float = 0.5f,
    val originY: Float = 0.5f,
    /** 每个格子的随机延迟（0–1）。 */
    val jitter: Float = 0.2f,
    /** 格子间隙占比（0–0.5）。 */
    val gap: Float = 0.08f,
    /** 边缘羽化（0–1）。 */
    val softness: Float = 0.1f,
    val rotationDeg: Float = 0f,
)

/** 碎片的填充顺序（参数，不是族）。 */
@Serializable
@Keep
enum class ShardFill { Center, Diagonal, Random }

/** 碎片族：碎片压黑 / 对角裂纹。 */
@Serializable
@Keep
data class ShardsCover(
    val count: Int = 16,
    val softness: Float = 0.5f,
    val originX: Float = 0.5f,
    val originY: Float = 0.5f,
    val rotationDeg: Float = 0f,
    /** 碎片扩散范围（0–1）。 */
    val spread: Float = 0.6f,
    /** 放射裂纹线数；0 = 不画裂纹。 */
    val crackLines: Int = 8,
    val crackWidthDp: Float = 1.5f,
    val fill: ShardFill = ShardFill.Center,
    /** 碎片大小 / 延迟抖动（0–1）。 */
    val jitter: Float = 0.3f,
)
