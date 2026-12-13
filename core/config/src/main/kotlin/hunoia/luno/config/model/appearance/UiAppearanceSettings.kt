package hunoia.luno.config.model.appearance

import androidx.annotation.Keep
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.config.model.alert.CapsuleShape
import kotlinx.serialization.Serializable

/**
 * 用户可调的外观（ui-guidelines §2.5「可调外观白名单」）。
 *
 * 分组按**组件族**而不是形状角色：同一个 `LargeShape` 以前同时盖住 44dp 工具条、
 * 48dp 菜单项、56dp 行 / FAB、112dp 卡，一组半径会被最矮的容器卡死。拆细后每组
 * 只覆盖同一高度族的容器，默认值全部等于原来的固定 token（不动设置 = 视觉不变）。
 *
 * 几何约束见 [hunoia.luno.ui.theme.UiAppearance]：半径档位按组预算（该组最矮容器高）
 * 过滤，切换形态后越界会被明确改到该形态的最大合法档，不做静默 clamp。
 */
@Serializable
@Keep
data class UiAppearanceSettings(
    /** 列表与卡：行、组卡、分段组、输入框、空态、横幅（原 `LargeShape`）。 */
    val list: ShapeSetting = ShapeSetting(radiusDp = 16),
    /** 菜单项、sheet 按钮与标注页工具条（48dp 同族，共用一个设置）。 */
    val menu: ShapeSetting = ShapeSetting(radiusDp = 16),
    /** 小元件：图标底、缩略图、图标格、badge（原 `SmallShape`，中档 = 小档 + 4）。 */
    val compact: ShapeSetting = ShapeSetting(radiusDp = 8),
    /** 弹层与大卡：sheet、dialog、anchored dialog、OCR 卡（原 `ExtraLargeShape`）。 */
    val sheet: ShapeSetting = ShapeSetting(radiusDp = 32),
    /** 胶囊：悬浮底栏、指示 pill、chip、按钮胶囊、模糊胶囊（原 `CapsuleShape`）。 */
    val capsule: ShapeModeSetting = ShapeModeSetting(),
    /** 顶栏模糊：模糊与收起后的底色不透明度。 */
    val topBarBlur: BlurSetting = BlurSetting(blurDp = 40, alpha = 0.70f),
    /** 顶栏动作胶囊模糊：收起后返回键 / 动作组胶囊的模糊与不透明度（参考底栏悬浮模糊，独立于整条顶栏模糊）。 */
    val topBarCapsuleBlur: BlurSetting = BlurSetting(blurDp = 25, alpha = 0.65f),
    /** 悬浮模糊：底栏 / 搜索 / 模糊胶囊的模糊、不透明度与阴影。 */
    val floatingBlur: BlurSetting =
        BlurSetting(
            blurDp = 25,
            alpha = 0.65f,
            shadow = ShadowStrength.Subtle,
        ),
    /** 页面边距与列表间距。 */
    val spacing: SpacingSetting = SpacingSetting(),
    /** 亮色模式下的容器色阶 5 层覆盖（页面 / 卡片 / 抬升 / 轨道 / 次级）；暗色见 [layerColorsDark]。 */
    val layerColors: LayerColorsSetting = LayerColorsSetting(),
    /**
     * 暗色模式下的容器色阶覆盖，与 [layerColors] 各自独立。
     *
     * 外观设置页按当前亮暗态只编辑对应的一份：亮色下改的是 [layerColors]，暗色下改的是
     * 这份。缺省（默认映射）不会互相牵连；旧版本只有一份 `layerColors`，升级后继续作为
     * 亮色配置，暗色从默认阶梯起步。
     */
    val layerColorsDark: LayerColorsSetting = LayerColorsSetting(),
    /** 主题色：跟随系统动态取色，或选一套色板。 */
    val theme: ThemePaletteSetting = ThemePaletteSetting(),
    /** 全站页面背景：纯色 / 渐变 / 图片（ui-guidelines §2.5「页面背景」）。 */
    val background: PageBackgroundSettings = PageBackgroundSettings(),
    /** 图标风格：全站单色 UI 图标取自哪套图标包（ui-guidelines §2.5「图标风格」）。 */
    val iconPack: IconPackId = IconPackId.Material,
    /** 应用图标包：Luno 内其他 App 的图标来源（ui-guidelines §2.5「应用图标包」）。 */
    val appIconPack: AppIconPackSettings = AppIconPackSettings(),
    /** Luno 自己的桌面图标（主 / 次 alias 入口 + 长按快捷方式 + pin 自定义入口，ui-guidelines §2.5「桌面图标」）。 */
    val launcherIcon: LauncherIconSettings = LauncherIconSettings(),
)

/**
 * 应用图标包设置：全局包 + 单 App 覆盖。
 *
 * 只读系统里已安装的图标包 APK（ADW / Nova / GO / Apex 兼容格式），不导入本地文件。
 * 覆盖按包名生效（分身与主应用共享），存的是「哪个包的哪个 drawable」，切全局包不影响
 * 已有覆盖；覆盖指向的包被卸载时回退全局包，再回退系统图标。
 */
@Serializable
@Keep
data class AppIconPackSettings(
    /** 全局图标包包名；null = 系统图标。 */
    val packPackage: String? = null,
    /** 单 App 覆盖；key = packageName。无条目 = 跟随全局包。 */
    val overrides: Map<String, AppIconOverride> = emptyMap(),
) {
    /** 单 App 显式「系统图标」也占一条覆盖（[AppIconOverride.packPackage] 为 null）。 */
    fun overrideOf(packageName: String): AppIconOverride? = overrides[packageName]
}

/** 单 App 的图标来源覆盖。 */
@Serializable
@Keep
data class AppIconOverride(
    /** null = 系统图标；非空 = 从该包取 [drawableName]。 */
    val packPackage: String? = null,
    val drawableName: String? = null,
)

/** Luno 自己的桌面图标变体（对应 manifest 里的 activity-alias 资源）。 */
@Serializable
@Keep
enum class LauncherIconVariant {
    /** Material You 动态渐变底 + 白色标记（现有默认）。 */
    Dynamic,

    /** 浅色白底黑标 / 深色黑底白标（values-night 自适应）。 */
    System,

    /** 透明底 + 单色填充标记（配合 Android 13 主题图标）。 */
    Mono,

    /** 透明底 + 细线描边标记。 */
    Thin,

    /** 主题主色纯色底 + 白色标记。 */
    Solid,

    /** secondary → tertiary 动态渐变底 + 白色标记（与 Dynamic 反向配色）。 */
    Reverse,
}

/** 桌面图标下方的应用名（alias 的 android:label，只支持预置项）。 */
@Serializable
@Keep
enum class LauncherLabel {
    Luno,
    Tools,
    Settings,
}

/** 一组预置 alias 桌面入口（变体 × 名称）。 */
@Serializable
@Keep
data class LauncherEntry(
    val icon: LauncherIconVariant,
    val label: LauncherLabel,
)

/** 长按桌面图标的内置快捷方式。 */
@Serializable
@Keep
enum class LauncherShortcutPreset {
    Search,
    Settings,
    ScreenPick,
}

/**
 * 长按快捷方式的一个槽位：内置项或动作库条目。
 *
 * [entryId] 指向 `ActionLibraryEntry.id`（名字与动作都按 id 现取，动作删除时槽位跳过，
 * 不在这里冗余存动作内容）。
 */
@Serializable
@Keep
data class LauncherShortcutSlot(
    /** 非空 = 内置快捷方式；null = 自定义动作（取 [entryId]）。 */
    val preset: LauncherShortcutPreset? = null,
    val entryId: String? = null,
)

/**
 * 自定义桌面入口（pin 快捷方式）：alias 矩阵之外的图标样式与任意名称。
 *
 * pin 只能由用户手势发起（系统确认弹窗）；本设置是「已建入口」的事实源，改名 / 换图经
 * `updateShortcuts` 静默更新。[packPackage] + [drawableName] 指向图标包内 drawable，
 * 包被卸载或取不到时回退默认 Mark 位图。
 */
@Serializable
@Keep
data class LauncherPinSettings(
    val name: String,
    val packPackage: String? = null,
    val drawableName: String? = null,
)

/** Luno 桌面图标设置：主 / 次入口 + 隐藏 + 长按快捷方式 + 自定义 pin 入口。 */
@Serializable
@Keep
data class LauncherIconSettings(
    val icon: LauncherIconVariant = LauncherIconVariant.Dynamic,
    val label: LauncherLabel = LauncherLabel.Luno,
    /** 第二桌面入口：非空时与主入口并存；与主入口相同则自动清空。 */
    val secondary: LauncherEntry? = null,
    /** true = 禁用全部 launcher alias，桌面不显示 Luno。 */
    val hidden: Boolean = false,
    /** true = 长按桌面图标显示快捷方式（内容见 [shortcutSlots]）。 */
    val showShortcuts: Boolean = true,
    /** 长按快捷方式槽位（发布上限 4 个）。空 = 内置三件套（搜索 / 设置 / 识屏）。 */
    val shortcutSlots: List<LauncherShortcutSlot> = emptyList(),
    /** 自定义桌面入口（pin 快捷方式）。null = 未创建。 */
    val pin: LauncherPinSettings? = null,
) {
    /** 当前启用的 alias 组合（隐藏 = 空；次入口与主入口相同则只留主入口）。 */
    fun enabledEntries(): List<LauncherEntry> = if (hidden) {
        emptyList()
    } else {
        val main = LauncherEntry(icon, label)
        listOf(main, secondary?.takeIf { it != main }).filterNotNull()
    }
}

/**
 * 图标包（ui-guidelines §2.5「图标风格」）。
 *
 * 枚举名进配置文件 / 备份，重命名需迁移。Material 四种形态直接取 `material-icons-extended`；
 * Lucide / Tabler 由 `scripts/gen-icon-pack.py` 从 SVG 源生成（见 `icon-packs/README.md`）。
 */
@Serializable
@Keep
enum class IconPackId {
    /** Material 填充（默认，改造前的唯一形态）。 */
    Material,

    /** Material 线性。 */
    MaterialOutlined,

    /** Material 圆角。 */
    MaterialRounded,

    /** Material 直角。 */
    MaterialSharp,

    /** Lucide 细线（stroke 1.0）。 */
    LucideThin,

    /** Lucide 标准（stroke 2.0）。 */
    Lucide,

    /** Lucide 粗线（stroke 2.5）。 */
    LucideBold,

    /** Tabler 线性。 */
    Tabler,
}

/**
 * 容器色阶一层的覆盖（ui-guidelines §2.2 / §2.5）。
 *
 * [spec] 为 null = 跟随默认映射；非空时按 `ColorSpec.toColor(ColorScheme)` 解析。
 * [toneOffset] 在解析结果（默认或覆盖）上做 HCT 明度偏移，写入前由设置页夹取。
 */
@Serializable
@Keep
data class LayerColorSetting(
    val spec: ColorSpec? = null,
    val toneOffset: Int = 0,
)

/** 容器色阶 5 层：页面 / 卡片 / 抬升（sheet、菜单、顶栏收起底、dialog、浮层胶囊）/ 轨道 / 次级。 */
@Serializable
@Keep
data class LayerColorsSetting(
    val page: LayerColorSetting = LayerColorSetting(),
    val card: LayerColorSetting = LayerColorSetting(),
    val raised: LayerColorSetting = LayerColorSetting(),
    val track: LayerColorSetting = LayerColorSetting(),
    val subtle: LayerColorSetting = LayerColorSetting(),
)

/** 当前亮暗态对应的容器色阶覆盖（亮色 = [UiAppearanceSettings.layerColors]，暗色 = `layerColorsDark`）。 */
fun UiAppearanceSettings.layerColorsFor(dark: Boolean): LayerColorsSetting = if (dark) layerColorsDark else layerColors

/** 按亮暗态写回容器色阶覆盖，另一态保持不动。 */
fun UiAppearanceSettings.withLayerColors(
    dark: Boolean,
    colors: LayerColorsSetting,
): UiAppearanceSettings = if (dark) copy(layerColorsDark = colors) else copy(layerColors = colors)

/** 主题色模式：系统动态 / 选定色板。 */
@Serializable
@Keep
enum class ThemeMode {
    /** 跟随系统 Material You 动态取色（默认）。 */
    System,

    /** 使用 [ThemePaletteSetting.paletteId] 指向的内置或自定义色板。 */
    Palette,
}

/**
 * M3 动态配色风格（materialkolor `Variant` 的配置侧镜像）。
 * 枚举名进配置文件 / 备份，重命名需迁移。
 */
@Serializable
@Keep
enum class ThemeVariant {
    /** 经典（Material You 默认）：温和的 tonal spot。 */
    TonalSpot,

    /** 鲜活：主调饱和度拉满。 */
    Vibrant,

    /** 表现：seed 色相不直接出现在主题里。 */
    Expressive,

    /** 中性：低饱和灰调。 */
    Neutral,

    /** 保真：seed 进 primaryContainer。 */
    Fidelity,

    /** 内容：tertiary = seed 旋转 60°。 */
    Content,

    /** 彩虹：三调全取 seed 色相。 */
    Rainbow,

    /** 果味：seed + 90° 双调。 */
    FruitSalad,

    /** 单色：无彩色。 */
    Monochrome,

    /** 双色（SPEC_2026）：主色 + 色板环上下 一色（首尾回绕）定 tertiary。 */
    Cmf,
}

/** 主题对比度（`contrastLevel` 三档）。 */
@Serializable
@Keep
enum class ThemeContrast(val level: Double) {
    Standard(0.0),
    Medium(0.5),
    High(1.0),
}

/**
 * 主题色板选择。
 *
 * [paletteId] 指向 `BuiltinAlertPalettes` 或到达提示素材库里的用户自定义色板；
 * 找不到时回退 [ThemeMode.System]，不空主题、不崩。
 *
 * [seedIndex] 取色板第几色作 seed（越界由生成器 clamp）；[variant] 与 [contrast]
 * 是全局一套，作用于当前选中色板。
 */
@Serializable
@Keep
data class ThemePaletteSetting(
    val mode: ThemeMode = ThemeMode.System,
    val paletteId: String? = null,
    val seedIndex: Int = 0,
    val variant: ThemeVariant = ThemeVariant.TonalSpot,
    val contrast: ThemeContrast = ThemeContrast.Standard,
)

/** 圆角形态：连续曲率（squircle）/ 标准圆弧（round rect）。 */
@Serializable
@Keep
enum class ShapeMode {
    /** 连续曲率：容器 0.48、胶囊 0.2（默认，形状语言与改造前一致）。 */
    Continuous,

    /** 标准圆弧：平滑度 0，端部是圆弧，几何上限放宽到 r ≤ h/2。 */
    Standard,
}

/** 一组容器的圆角设置（形态 + 档位）。 */
@Serializable
@Keep
data class ShapeSetting(
    val mode: ShapeMode = ShapeMode.Continuous,
    val radiusDp: Int,
)

/** 胶囊只有形态（半径是百分比，随高度自适应）。 */
@Serializable
@Keep
data class ShapeModeSetting(
    val mode: ShapeMode = ShapeMode.Continuous,
)

/** 模糊面：模糊半径、底色不透明度、阴影强度。 */
@Serializable
@Keep
data class BlurSetting(
    val blurDp: Int,
    val alpha: Float,
    val shadow: ShadowStrength = ShadowStrength.None,
)

/** 模糊阴影三档。 */
@Serializable
@Keep
enum class ShadowStrength {
    None,
    Subtle,
    Strong,
}

/** 页面级间距。 */
@Serializable
@Keep
data class SpacingSetting(
    val pageGutterDp: Int = 16,
    val listSpacingDp: Int = 16,
)

/** 半径档位的可选值（设置页与几何门禁共用一份）。 */
object UiAppearancePresets {
    val ContinuousRadius = listOf(8, 12, 16, 18, 20, 24, 28, 32, 36)
    val StandardRadius = listOf(8, 12, 16, 20, 24, 28, 32, 36, 40)
    val PageGutter = listOf(12, 16, 20, 24)
    val ListSpacing = listOf(8, 12, 16, 20)
    val BlurDp = 0..40

    /** 容器色阶明度偏移（HCT tone ±），设置页滑杆与解析 clamp 共用。 */
    val LayerToneOffset = -12..12
}
