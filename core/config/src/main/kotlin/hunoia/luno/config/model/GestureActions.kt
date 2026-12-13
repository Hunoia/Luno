package hunoia.luno.config.model

import androidx.annotation.Keep
import hunoia.luno.config.defaults.GestureSettingsDefaults
import hunoia.luno.config.defaults.InitialSettingsDefaults.GestureEnabled
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** 手势总开关（首次启动引导用）。 */
@Serializable
@Keep
data class InitialSettings(
    val gestureEnabled: Boolean = GestureEnabled,
    /** 识屏自身参数（OCR 文字体系）；触发方式在识别区配置里。 */
    val screenPick: ScreenPickSettings = ScreenPickSettings(),
    /** 触钮可见性场景：按应用 / 界面派生显隐，不写回按钮 enabled。 */
    val buttonVisibility: ButtonVisibilitySettings = ButtonVisibilitySettings(),
)

/** 滑动指示的五个渲染族：族内靠参数调出小类，不再为每个小类加枚举。 */
@Serializable
@Keep
enum class IndicatorFamily { Fluid, Wave, Glow, Ripple, Comet }

/**
 * 触钮滑动指示条（独立于预设动效的触摸反馈）。
 *
 * 与锁屏 Cover 一样是独立预设库：只有本页能新建 / 编辑指示预设。
 * 随机只从已保存预设里纯随机抽，允许连续抽中同一个；没有预设时开关可开但不可播。
 *
 * - 边 = 触钮所在边，DOWN 时固定；底座夹在安全区内；
 * - 滑过该触钮的 `slideTriggerDistance` 才淡入（轻点不闪）；
 * - 凸起量由 **DOWN 点 → 手指的总位移** 驱动，沿边滑动也会持续鼓起来；
 * - 沿边跨度拖尾覆盖 DOWN 点与当前点，快速滑动时像边被扯着走；
 * - 抬手只淡出，不做回抽抖动；
 * - 每个预设自带大小 / 描边 / 颜色 / 手感，切预设整体变。
 */
@Serializable
@Keep
data class SwipeIndicator(
    val enabled: Boolean = GestureSettingsDefaults.SwipeIndicatorEnabled,
    /** 当前编辑 / 非随机播放的预设；null = 未选，UI 取第一个。 */
    val presetId: String? = null,
    /** 每次 DOWN 从 [presets] 纯随机抽一个，锁定到本次手势结束。 */
    val randomize: Boolean = false,
    val presets: List<IndicatorPreset> = emptyList(),
) {
    val playablePresets: List<IndicatorPreset>
        get() = presets.filter { it.paramsMatchFamily() }

    val playable: Boolean
        get() = enabled && playablePresets.isNotEmpty()

    fun selectedPreset(): IndicatorPreset? {
        val pool = playablePresets
        if (pool.isEmpty()) return null
        return presetId?.let { id -> pool.firstOrNull { it.id == id } } ?: pool.first()
    }

    fun resolvePreset(seed: Int = Random.nextInt()): IndicatorPreset? {
        if (!playable) return null
        if (!randomize) return selectedPreset()
        val pool = playablePresets
        return pool[Random(seed).nextInt(pool.size)]
    }

    fun withoutPreset(id: String): SwipeIndicator {
        val remaining = presets.filterNot { it.id == id }
        val nextId = if (presetId == id) remaining.firstOrNull()?.id else presetId
        return copy(presets = remaining, presetId = nextId)
    }

    /** 调色板被删除：只摘引用，保留颜色快照，下次绘制回退到快照色。 */
    fun withoutPalette(id: String): SwipeIndicator = copy(
        presets = presets.map { preset ->
            if (preset.paletteId == id) preset.copy(paletteId = null) else preset
        },
    )
}

/** 一个可保存 / 可随机的滑动指示预设：外观与手感全部在预设里。 */
@Serializable
@Keep
data class IndicatorPreset(
    val id: String,
    val name: String,
    /** 预设级调色板；非空且能解析时覆盖颜色快照。 */
    val paletteId: String? = null,
    val family: IndicatorFamily = IndicatorFamily.Fluid,
    val fluid: FluidIndicator? = FluidIndicator(),
    val wave: WaveIndicator? = null,
    val glow: GlowIndicator? = null,
    val ripple: RippleIndicator? = null,
    val comet: CometIndicator? = null,
    val sizePercent: Int = GestureSettingsDefaults.SwipeIndicatorSizePercent,
    val opacityPercent: Int = 92,
    val color: ColorSpec = ColorSpec.Unset,
    val secondaryColor: ColorSpec = ColorSpec.Unset,
    val followButtonColor: Boolean = true,
    val strokeWidthDp: Int = GestureSettingsDefaults.SwipeIndicatorStrokeMinDp,
    val strokeColor: ColorSpec = ColorSpec.Unset,
    val maxDragDp: Int = GestureSettingsDefaults.SwipeIndicatorMaxDragDp,
    val revealInMs: Int = 180,
    val revealOutMs: Int = 150,
) {
    val effectiveSizePercent: Int
        get() =
            sizePercent.coerceIn(
                GestureSettingsDefaults.SwipeIndicatorSizeMinPercent,
                GestureSettingsDefaults.SwipeIndicatorSizeMaxPercent,
            )

    val effectiveOpacityPercent: Int
        get() = opacityPercent.coerceIn(20, 100)

    val effectiveStrokeWidthDp: Int
        get() =
            strokeWidthDp.coerceIn(
                GestureSettingsDefaults.SwipeIndicatorStrokeMinDp,
                GestureSettingsDefaults.SwipeIndicatorStrokeMaxDp,
            )

    val effectiveMaxDragDp: Int
        get() =
            maxDragDp.coerceIn(
                GestureSettingsDefaults.SwipeIndicatorMaxDragMinDp,
                GestureSettingsDefaults.SwipeIndicatorMaxDragMaxDp,
            )

    val effectiveRevealInMs: Int
        get() = revealInMs.coerceIn(0, 600)

    val effectiveRevealOutMs: Int
        get() = revealOutMs.coerceIn(0, 600)

    fun paramsMatchFamily(): Boolean = when (family) {
        IndicatorFamily.Fluid -> fluid != null
        IndicatorFamily.Wave -> wave != null
        IndicatorFamily.Glow -> glow != null
        IndicatorFamily.Ripple -> ripple != null
        IndicatorFamily.Comet -> comet != null
    }
}

/** 空预设：只保留当前族自己的参数块，其余为 null。 */
fun blankIndicatorPreset(
    family: IndicatorFamily,
    name: String,
    id: String,
): IndicatorPreset = IndicatorPreset(
    id = id,
    name = name,
    family = family,
    fluid = FluidIndicator().takeIf { family == IndicatorFamily.Fluid },
    wave = WaveIndicator().takeIf { family == IndicatorFamily.Wave },
    glow = GlowIndicator().takeIf { family == IndicatorFamily.Glow },
    ripple = RippleIndicator().takeIf { family == IndicatorFamily.Ripple },
    comet = CometIndicator().takeIf { family == IndicatorFamily.Comet },
)

/** 流体族：Pill / Droplet / Jelly（Jelly 走欠阻尼弹簧，凸起带过冲回弹 + 挤压变形）。 */
@Serializable
@Keep
data class FluidIndicator(
    /** 肩宽占基准半径的比例（0.1–1）。 */
    val shoulderPercent: Float = 0.62f,
    /** 尖端程度：0 = 平顶胶囊，1 = 收成水滴尖。 */
    val tipPercent: Float = 0f,
    /** 内侧圆角（0–1）。 */
    val cornerPercent: Float = 0.55f,
    /** 拖尾跨度倍率（0.3–2）。 */
    val spanPercent: Float = 1f,
    /** 凸起高度倍率（0.3–2）。 */
    val bulgePercent: Float = 1f,
    /** 呼吸脉冲幅度（0–0.5）。 */
    val pulsePercent: Float = 0f,
    /** 脉冲速度（0–3）。 */
    val pulseSpeed: Float = 1f,
    /** 弹簧刚度：Jelly 回弹速度（80–400）。 */
    val springStiffness: Float = 260f,
    /** 弹簧阻尼：越小过冲越大（4–30）。 */
    val springDamping: Float = 13f,
    /** 肩部挤压幅度倍率（0–2）。 */
    val stretchPercent: Float = 1f,
    /**
     * 弹簧回弹强度（0–1）。
     *
     * 0 = 纯线性凸起，不跑弹簧；1 = 完整过冲 + 挤压。默认 1 保留旧预设观感，
     * 快速配方里只有 Jelly 保持 1，其余 Fluid 配方设 0。
     */
    val bouncePercent: Float = 1f,
)

/**
 * 波浪族：Wave（贴边液面）/ Aurora（竖向光帘）。
 *
 * 极光（`verticalDrift > 0.25` 时走光帘绘制）复用同一组参数：
 * `layers` = 帘层数、`wavelengthPercent` = 光柱间距、`verticalDrift` = 向屏内渗透、
 * `secondaryMix` = 层间混色、`amplitudePercent` = 光柱亮度摆动、`flowSpeed` = 流速。
 */
@Serializable
@Keep
data class WaveIndicator(
    /** 波幅占半径的比例（0–0.5）。 */
    val amplitudePercent: Float = 0.16f,
    /** 波长倍率（0.5–4）。 */
    val wavelengthPercent: Float = 2f,
    /** 叠加层数（1–4）。 */
    val layers: Int = 1,
    /** 层间相位差（0–1）。 */
    val phaseSpread: Float = 0.33f,
    /** 每层透明度衰减（0–1）。 */
    val alphaFalloff: Float = 0.45f,
    /** 流动速度（0–3）。 */
    val flowSpeed: Float = 1f,
    /** 纵向漂移（0–1）。 */
    val verticalDrift: Float = 0f,
    /** 第二颜色混合比例（0–1）。 */
    val secondaryMix: Float = 0f,
    /** 波峰锐度：0 = 圆润正弦，1 = 尖峰。 */
    val crestPercent: Float = 0f,
    /** 左右不对称：-1..1，正 = 切向正侧更宽。 */
    val slantPercent: Float = 0f,
)

/** 光晕族：Glow / Neon / Blade（`taperPercent > 0` 走真刀形：刃尖 + 渐细刃尾）。 */
@Serializable
@Keep
data class GlowIndicator(
    /** 光晕半径倍率（0.5–3）。 */
    val haloRadiusPercent: Float = 1f,
    /** 光晕柔度（0–1）。 */
    val haloSoftness: Float = 0.55f,
    /** 核心宽度占半径的比例（0–1）。 */
    val coreWidthPercent: Float = 0f,
    /** 核心锐度（0–1）。 */
    val coreSharpness: Float = 0.5f,
    /** 额外描边层数（0–3）。 */
    val strokeLayers: Int = 0,
    /** 辉光透明度（0–1）。 */
    val glowAlpha: Float = 0.95f,
    /** 刃形收尖（0–1）。 */
    val taperPercent: Float = 0f,
    /** 第二颜色混合比例（0–1）。 */
    val secondaryMix: Float = 0f,
    /** 呼吸幅度（0–0.5）。 */
    val pulsePercent: Float = 0f,
    /** 呼吸速度（0–3）。 */
    val pulseSpeed: Float = 1f,
    /** 光束强度（0–1）：0 = 普通光晕 / 宽带，1 = 细亮光束。 */
    val beamPercent: Float = 0f,
)

/** 涟漪族。 */
@Serializable
@Keep
data class RippleIndicator(
    /** 同心环数量（1–5）。 */
    val ringCount: Int = 3,
    /** 环扩散速度（0–3）。 */
    val ringSpeed: Float = 0.9f,
    /** 环宽占半径的比例（0–0.3）。 */
    val ringWidthPercent: Float = 0.06f,
    /** 环间距（0.2–1）。 */
    val ringSpacing: Float = 0.33f,
    /** 本体透明度（0–1）。 */
    val bodyAlpha: Float = 0.42f,
    /** true = 从 DOWN 点起；false = 从手指当前位置起。 */
    val originAtDown: Boolean = true,
    /** 环淡出强度（0–1）。 */
    val ringFade: Float = 0.6f,
    /** 环随扩散变细（0–1）。 */
    val ringTaperPercent: Float = 0f,
)

/** 彗星族：尾巴跟随手指沿边的运动方向（带迟滞），头前尾后。 */
@Serializable
@Keep
data class CometIndicator(
    /** 尾长倍率（0.5–4）。 */
    val tailPercent: Float = 1.6f,
    /** 头部大小占半径的比例（0.2–2）。 */
    val headSizePercent: Float = 0.5f,
    /** 头部柔度（0–1）。 */
    val headSoftness: Float = 0.5f,
    /** 尾部淡出强度（0–1）。 */
    val tailFade: Float = 0.85f,
    /** 火花数量（0–30）。 */
    val sparkleCount: Int = 0,
    /** 火花寿命（0–1）。 */
    val sparkleLife: Float = 0.5f,
    /** 火花大小（0–1）。 */
    val sparkleSizePercent: Float = 0.3f,
    /** 流动速度（0–3）。 */
    val flowSpeed: Float = 1f,
    /** 头部呼吸幅度（0–0.5）。 */
    val headPulsePercent: Float = 0f,
    /** 尾根厚度相对凸起的比例（0.2–1.2）。 */
    val tailHeightPercent: Float = 1f,
)

/** 指针光标样式：圆环（默认）/ 圆环+点 / 准星 / 圆点 / 箭头。 */
enum class PointerCursorStyle { RING, RING_DOT, CROSSHAIR, DOT, ARROW }

/** 指针拖尾形态：丝带（默认）/ 光晕 / 圆点。 */
enum class PointerTrailStyle { RIBBON, GLOW, DOTS }

@Serializable
@Keep
data class GestureSettings(
    val actionPanelVibrate: Boolean = true,
    /**
     * 动作面板内按住多久结算为长按变体（ms）。
     * 也是「长按变体是面板时不必等抬手」的点火时间（见 `ActionPanelState`）。
     */
    val actionPanelLongPressMs: Long = GestureSettingsDefaults.ActionPanelLongPressMs,
    val pointer: Pointer = Pointer(),
    val swipeIndicator: SwipeIndicator = SwipeIndicator(),
) {
    /**
     * 指针（光标）手感与外观：移动映射（灵敏度/加速）、起始位置、光标绘制（样式/大小/透明度/颜色/描边）
     * 与拖尾（开关/形态/长度/粗细/透明度/颜色）。
     *
     * - [initialXRatio]/[initialYRatio]：不跟随时的初始落点，屏幕归一化比例。
     * - [followTrigger]：有触发点时从触点附近出现；抬手触发的入口用 overlay 首次点击。
     * - [followOffsetXRatio]/[followOffsetYRatio]：显示位置相对触发点的有符号偏移，
     *   以「左下分区」为存储基准，运行时按触发点所在半屏翻转对应轴（见 `followPoint`）。
     *   默认 (0, −10%)：下方触发时在手指上方，上方触发镜像到手指下方。
     */
    @Serializable
    @Keep
    data class Pointer(
        val sensitivityX: Float = GestureSettingsDefaults.PointerSensitivityX,
        val sensitivityY: Float = GestureSettingsDefaults.PointerSensitivityY,
        val acceleration: Float = GestureSettingsDefaults.PointerAcceleration,
        val followTrigger: Boolean = GestureSettingsDefaults.PointerFollowTrigger,
        val initialXRatio: Float = GestureSettingsDefaults.PointerInitialXRatio,
        val initialYRatio: Float = GestureSettingsDefaults.PointerInitialYRatio,
        val followOffsetXRatio: Float = GestureSettingsDefaults.PointerFollowOffsetXRatio,
        val followOffsetYRatio: Float = GestureSettingsDefaults.PointerFollowOffsetYRatio,
        /** 光标绘制样式；默认圆环，旧配置与旧备份缺省即按此值。 */
        val cursorStyle: PointerCursorStyle = PointerCursorStyle.RING,
        val cursorSizeDp: Int = GestureSettingsDefaults.PointerCursorSizeDp,
        val cursorAlpha: Float = GestureSettingsDefaults.PointerCursorAlpha,
        /** 光标颜色；未设置 = 跟随主题主色。 */
        val cursorColor: ColorSpec = ColorSpec.Unset,
        /** 高对比描边：在白色描边外再加一层深色外沿，亮色背景上仍能看清。 */
        val cursorContrast: Boolean = GestureSettingsDefaults.PointerCursorContrast,
        val trailEnabled: Boolean = GestureSettingsDefaults.PointerTrailEnabled,
        val trailStyle: PointerTrailStyle = PointerTrailStyle.RIBBON,
        /** 拖尾长度倍率：在「随光标尺寸推导的基准长度」上缩放。 */
        val trailLengthScale: Float = GestureSettingsDefaults.PointerTrailLengthScale,
        val trailWidthScale: Float = GestureSettingsDefaults.PointerTrailWidthScale,
        val trailAlpha: Float = GestureSettingsDefaults.PointerTrailAlpha,
        /** 拖尾颜色跟随光标；关闭时回退主题主色。 */
        val trailFollowCursorColor: Boolean = GestureSettingsDefaults.PointerTrailFollowCursorColor,
    )
}
