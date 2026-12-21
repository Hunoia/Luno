package hunoia.luno.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.materialkolor.hct.Hct
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeBlurStyleScope
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.appearance.LayerColorSetting
import hunoia.luno.config.model.appearance.LayerColorsSetting
import hunoia.luno.config.model.appearance.ShadowStrength
import hunoia.luno.config.model.appearance.layerColorsFor
import hunoia.luno.ui.theme.CapsuleShape

val HazeBlurRadius: Dp get() = UiAppearance.floatingBlur

/**
 * 顶栏专用模糊半径 / 底色透明度：比悬浮胶囊更实，滚动内容几乎看不清，贴近 FlClash 模糊
 * 顶栏（ui-guidelines §4.7 顶栏条目）。胶囊族仍用 [HazeBlurRadius] / [CapsuleHazeAlpha]。
 * 三个值都可被用户覆盖（§2.5 模糊组）。
 */
val TopBarBlurRadius: Dp get() = UiAppearance.topBarBlur
val TopBarHazeAlpha: Float get() = UiAppearance.topBarAlpha

/** 顶栏动作胶囊专用模糊半径 / 底色透明度：独立于整条顶栏模糊（§4.7 顶栏条目）。 */
val TopBarCapsuleBlurRadius: Dp get() = UiAppearance.topBarCapsuleBlur
val TopBarCapsuleHazeAlpha: Float get() = UiAppearance.topBarCapsuleAlpha

/** 屏幕级 Haze 状态：内容层 hazeSource，TopBar/底栏 hazeEffect，共用同一实例。 */
@Composable
fun rememberAppHazeState(): HazeState = rememberHazeState()

fun Modifier.appHazeSource(state: HazeState): Modifier = hazeSource(state)

/**
 * 悬浮胶囊/顶栏的背后模糊：只做 blur + 半透明底 + 可选羽化，
 * 无 lens/vibrancy/highlight。
 *
 * [progressive] 只羽 blur 强度，[mask] 才羽整个 effect（含底色）。
 *
 * **0 档 = 关闭**：外观页的模糊滑杆左端是 0dp，此时**不组合 haze**，改画
 * [solidBackground] 实色底（不叠 mask）。半透明底离开模糊就是「糊没关、反而更花」，
 * 所以关闭态必须不透明；实色由调用方给（顶栏按收拢比例淡入、悬浮胶囊恒不透明）。
 */
fun Modifier.appHazeEffect(
    state: HazeState?,
    background: Color,
    blurRadius: Dp = HazeBlurRadius,
    progressive: HazeProgressive? = null,
    mask: Brush? = null,
    solidBackground: Color? = null,
): Modifier {
    if (state == null) return this
    if (blurRadius <= 0.dp) {
        // 实色条不需要羽化：硬边正是「关掉模糊」后 M3 顶栏该有的样子。
        return this.background(solidBackground ?: background)
    }
    // Haze 2.x：effect 由「输入 + 模糊样式」组成，Backdrop 表示采当前窗口的 source 快照。
    // 样式 scope 里 blurRadius / backgroundColor / progressive / mask 都是函数，
    // 与入参同名，先取到局部值避免调用歧义。
    val radius = blurRadius
    val tint = background
    val blend = progressive
    val brush = mask
    return hazeBlur(
        HazeInput.Sources(state),
        HazeBlurStyle {
            blurRadius(radius)
            backgroundColor(tint)
            // 关掉 haze 2.1 默认的噪点（noiseFactor）：项目模糊只做 blur + 半透明底 + 羽化，
            // 不留颗粒；否则顶栏未收起（blur=0、底 alpha=0）时仍有一层颗粒。
            noiseFactor(0f)
            progressive(blend)
            mask(brush)
        },
    )
}

/**
 * 动态态 Haze：样式 lambda 在 Haze 的 snapshot 观察回调里执行，滚动进度 / 动画值等高频状态
 * 在 lambda 内读取即可跟手更新，不进入 Composable 组合（ui-guidelines §5.1 高频状态不进组合）。
 * 0 档由调用方在 style 里用 `blurEnabled(false)` 关掉模糊，不再组合期按值分支。
 */
fun Modifier.dynamicHazeEffect(
    state: HazeState?,
    mask: Brush? = null,
    progressive: HazeProgressive? = null,
    style: HazeBlurStyleScope.() -> Unit,
): Modifier {
    if (state == null) return this
    val brush = mask
    val blend = progressive
    return hazeBlur(
        HazeInput.Sources(state),
        HazeBlurStyle {
            noiseFactor(0f)
            if (brush != null) mask(brush)
            if (blend != null) progressive(blend)
            style()
        },
    )
}

/** 模糊胶囊底色透明度：悬浮胶囊共用（与主页悬浮底栏同一套，自身不再叠底色，双层会发白）。 */
val CapsuleHazeAlpha: Float get() = UiAppearance.floatingAlpha

/** 模糊阴影强度 → 阴影参数（§2.5 悬浮模糊组的「阴影」档）。 */
private fun ShadowStrength.shadowRadius(): Dp = when (this) {
    ShadowStrength.None -> 0.dp
    ShadowStrength.Subtle -> TileInnerPadding * 1.5f
    ShadowStrength.Strong -> TileInnerPadding * 3f
}

private fun ShadowStrength.shadowAlpha(dark: Boolean): Float = when (this) {
    ShadowStrength.None -> 0f
    ShadowStrength.Subtle -> if (dark) 0.12f else 0.06f
    ShadowStrength.Strong -> if (dark) 0.24f else 0.14f
}

/**
 * 悬浮模糊胶囊**装饰背景层**（连续曲率）：阴影 + 裁形 + 毛模糊 + 发丝描边，**不含内容与内边距**。
 * 供内容需要溢出不裁切的场景（如底栏内嵌索引条，其按压气泡朝上溢出胶囊）：
 * 背景层负责裁切与模糊视觉，内容层叠加其上且不被裁。
 * [blurCapsule] 委托本函数 + 内边距；调用 [blurCapsule] 即内容可裁的常规场景。
 */
@Composable
fun Modifier.blurCapsuleBackground(hazeState: HazeState?): Modifier {
    val capsuleShape = CapsuleShape
    val shadow = UiAppearance.floatingShadow
    val dark = isSystemInDarkTheme()
    return dropShadow(
        shape = capsuleShape,
        shadow = Shadow(
            radius = shadow.shadowRadius(),
            color = Color.Black,
            alpha = shadow.shadowAlpha(dark),
        ),
    )
        // clip 在 haze 之外：方形糊输出裁成连续曲率胶囊（只裁绘制，不影响采样）。
        .clip(capsuleShape)
        // 底色对齐 FlClash 浮动层（= 抬升层 `surfaceContainerHigh`，两态同名角色）：底栏胶囊
        // 与列表行同一层灰，看起来是列表的一部分而不是另一张浮卡；不描边（边缘靠阴影与底色差表达）。
        .appHazeEffect(
            hazeState,
            floatingSurfaceColor().copy(alpha = CapsuleHazeAlpha),
            solidBackground = floatingSurfaceColor(),
        )
}

/**
 * 悬浮模糊胶囊容器（连续曲率）：阴影 + 裁形 + 毛模糊 + 发丝描边 + 内边距一条龙。
 * hazeEffect 必须画在 hazeSource 的**兄弟**节点上（调用方保证层级，见 ui-guidelines §5）。
 * 动作选择页底栏与页面级悬浮搜索胶囊共用，两处观感由同一份代码渲染。
 * 内容需要溢出不裁切时（底栏内嵌索引条）改用 [blurCapsuleBackground] 作背景层、
 * 内容层单独叠加；否则调用本函数即可。
 */
@Composable
fun Modifier.blurCapsule(hazeState: HazeState?): Modifier = blurCapsuleBackground(hazeState).padding(TileInnerPadding)

/** 底部羽化蒙版：糊＋底一起从顶部全显渐隐到底部透明。 */
@Composable
fun topBarMask(): Brush {
    val fade = remember {
        listOf(Color.White, Color.White.copy(alpha = 0f))
    }
    return remember(fade) {
        Brush.verticalGradient(colors = fade)
    }
}

/**
 * Sheet 顶栏底的羽化带：顶栏（手柄 + 工具行）自己的模糊与底色在**下半段**渐隐到透明，
 * 内容从顶栏下方穿过时是糊的、越往下越清晰（FlClash `FloatingHeader` 同款：上半实、下半透）。
 *
 * 渐隐起点 50%：FlClash `FloatingHeader` 的 `fadeStart = 0.5`——上半段压得住底，下缘才化开。
 * 羽化只作用于**效果**（模糊 + 底色），标题与按钮画在效果之上，不被吃掉。
 */
@Composable
fun sheetTopBarMask(): Brush = remember {
    Brush.verticalGradient(
        0f to Color.White,
        0.5f to Color.White,
        1f to Color.Transparent,
    )
}

/**
 * 容器色阶梯（ui-guidelines §2.2「容器色阶」）：页 → 卡 → 抬升 → 浮层。
 * 所有层级都从主题色板取，不新增色值；页面与 feature 只读 token，不直读
 * `colorScheme.surface*`（门禁 `raw-surface-color`）。
 *
 * 两态语义对称：**页面恒为基色 `surface`**，容器族（卡 / 抬升）在它之上「高一行」——
 * 亮色 `surface` 近白，容器向下走一档（`surfaceContainer` → `surfaceContainerHigh`）读作浮出；
 * 暗色 `surface` 最暗，容器向上走一档读作提亮。默认映射与亮暗无关（两态同名角色）。
 *
 * 历史：亮色侧曾把页面压到 `surfaceContainer`（94）、卡与抬升都挤到 `surfaceBright`（98），
 * 为的是「让卡片比页面亮」；代价是页面穿上容器色、内容穿上高亮色，语义反了，且 card 与
 * raised 同档导致亮色下 sheet / 菜单和列表卡片撞色。现统一为「页面基色 + container 族」。
 * 每层可被用户覆盖（§2.5 容器色阶，[UiAppearance.settings.layerColors]）。
 */

/**
 * 页面内容里「列表卡片半透明」的当前不透明度（0..1，默认 1 = 完全不透明）。
 *
 * 只由 `LunoPage` 在内容槽里按 `UiAppearance.settings.background.listOpacity` 提供，因此只
 * 作用于页面内的组卡 / 行；sheet / dialog / 面板 / 悬浮窗等不经过页面内容槽，读到默认 1f
 * 恒不透明——`listOpacity` 仅页面级（ui-guidelines §2.5）。
 */
val LocalPageCardOpacity = compositionLocalOf { 1f }

/**
 * 当前 AppTheme 是否为暗色。容器色阶的覆盖分亮/暗两份（[UiAppearance.settings] 的
 * `layerColors` / `layerColorsDark`），这里只负责告诉 token 该读哪一份；由 `AppTheme`
 * 用真实的 `darkTheme` 参数下发，不靠 scheme 颜色反推（页面色可能被用户覆盖成任意色）。
 */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** 页面层：内容页底、Scaffold 容器，以及滑上来的全屏内容面（sheet / dialog）。两态恒为基色 `surface`。 */
@Composable
@ReadOnlyComposable
fun pageSurfaceColor(): Color = layerColor(ContainerLayer.Page, UiAppearance.settings.layerColorsFor(LocalDarkTheme.current).page)

/** 卡片层：组卡 / 行 / 空态 / 卡内输入底。页面内容里按 [LocalPageCardOpacity] 半透明。 */
@Composable
@ReadOnlyComposable
fun cardSurfaceColor(): Color {
    val base = layerColor(ContainerLayer.Card, UiAppearance.settings.layerColorsFor(LocalDarkTheme.current).card)
    return base.copy(alpha = base.alpha * LocalPageCardOpacity.current)
}

/**
 * 抬升层：顶栏收起底、顶栏图标胶囊、下拉菜单、面板。**不含 sheet / dialog**——那两个是
 * 滑上来的全屏内容面（= 一个 page），走 [pageSurfaceColor]，不与这类小浮标同层。
 *
 * 两态同为 `surfaceContainerHigh`（比卡片层 `surfaceContainer` 再高一行）。曾用
 * `surfaceContainerLowest`（tone 100 纯白，死白被否）、又曾与卡片同挤 `surfaceBright`，
 * 都已废弃。
 */
@Composable
@ReadOnlyComposable
fun raisedSurfaceColor(): Color = layerColor(ContainerLayer.Raised, UiAppearance.settings.layerColorsFor(LocalDarkTheme.current).raised)

/**
 * 浮层：底栏胶囊 / 搜索胶囊 / 面板底栏。几何与 [raisedSurfaceColor] 同层，
 * 区别只在模糊 alpha（[CapsuleHazeAlpha]）与阴影；0 档模糊时用不透明版本。
 */
@Composable
@ReadOnlyComposable
fun floatingSurfaceColor(): Color = raisedSurfaceColor()

/**
 * 窗口级模糊（快速搜索窗、浮卡）的底色：与 [floatingSurfaceColor] 同层。
 * 模糊开着时按模糊 alpha 半透明（透出窗口背后），0 档关闭时直接不透明 ——
 * 半透明 + 不模糊会让窗口变成一层灰雾。
 */
@Composable
@ReadOnlyComposable
fun overlayBlurColor(): Color = if (HazeBlurRadius > 0.dp) {
    floatingSurfaceColor().copy(alpha = CapsuleHazeAlpha)
} else {
    floatingSurfaceColor()
}

/** 轨道层：进度轨、chip 底、图表网格。 */
@Composable
@ReadOnlyComposable
fun trackSurfaceColor(): Color = layerColor(ContainerLayer.Track, UiAppearance.settings.layerColorsFor(LocalDarkTheme.current).track)

/** 次级层：图标占位、徽标底。 */
@Composable
@ReadOnlyComposable
fun subtleSurfaceColor(): Color = layerColor(ContainerLayer.Subtle, UiAppearance.settings.layerColorsFor(LocalDarkTheme.current).subtle)

/** 容器色阶的 5 层（ui-guidelines §2.2）：默认映射与设置页共用一份。 */
enum class ContainerLayer { Page, Card, Raised, Track, Subtle }

/**
 * 该层默认映射对应的主题角色：供选色器首次打开预选「对应的表面色 / 中层表面…」，
 * 与 [defaultLayerColor] 一一对应（Track 用 `SurfaceContainerHighest`）。
 */
fun ContainerLayer.defaultThemeKey(): ThemeColorKey = when (this) {
    ContainerLayer.Page -> ThemeColorKey.Surface
    ContainerLayer.Card -> ThemeColorKey.SurfaceContainer
    ContainerLayer.Raised -> ThemeColorKey.SurfaceContainerHigh
    ContainerLayer.Track -> ThemeColorKey.SurfaceContainerHighest
    ContainerLayer.Subtle -> ThemeColorKey.SurfaceVariant
}

/** 层的默认映射（§2.2 色阶表；两态同名角色，与亮暗无关）。 */
fun defaultLayerColor(layer: ContainerLayer, scheme: ColorScheme): Color = when (layer) {
    // 页面层两态都钉在基色 `surface`：它是全站背景的语义基线，亮暗对称（此前亮色用
    // `surfaceContainer`、暗色用 `surface`，同一个「页面」跨态换角色，是历史为「让卡片比页面
    // 亮」硬挪的产物）。卡片改由 container 族与页面拉开，不再依赖「比页面亮」。
    ContainerLayer.Page -> scheme.surface

    // 卡片层走 container 族：亮色比页面（surface，近白）暗一档浮出，暗色比页面亮一档浮出
    // —— 两态都是「容器比页面高一档」，只是亮色向下、暗色向上（M3 tonal 常规）。
    ContainerLayer.Card -> scheme.surfaceContainer

    // 抬升层（下拉菜单 / 顶栏胶囊 / 面板）比卡片再高一档，两态同为 `surfaceContainerHigh`。
    ContainerLayer.Raised -> scheme.surfaceContainerHigh

    ContainerLayer.Track -> scheme.surfaceContainerHighest

    ContainerLayer.Subtle -> scheme.surfaceVariant
}

/** 一层在当前用户覆盖下的最终颜色：默认映射 → 覆盖 → 明度偏移。 */
fun layerColor(
    layer: ContainerLayer,
    setting: LayerColorSetting,
    scheme: ColorScheme,
): Color = (setting.spec?.toColor(scheme) ?: defaultLayerColor(layer, scheme))
    .shiftTone(setting.toneOffset)

/** Compose 便捷入口：读当前 [ColorScheme]。 */
@Composable
@ReadOnlyComposable
fun layerColor(layer: ContainerLayer, setting: LayerColorSetting): Color = layerColor(
    layer,
    setting,
    scheme = MaterialTheme.colorScheme,
)

/** [UiAppearanceSettings.layerColors] 按层取值。 */
fun LayerColorsSetting.settingOf(layer: ContainerLayer): LayerColorSetting = when (layer) {
    ContainerLayer.Page -> page
    ContainerLayer.Card -> card
    ContainerLayer.Raised -> raised
    ContainerLayer.Track -> track
    ContainerLayer.Subtle -> subtle
}

/** 按层写回，返回新 [LayerColorsSetting]。 */
fun LayerColorsSetting.withLayer(
    layer: ContainerLayer,
    setting: LayerColorSetting,
): LayerColorsSetting = when (layer) {
    ContainerLayer.Page -> copy(page = setting)
    ContainerLayer.Card -> copy(card = setting)
    ContainerLayer.Raised -> copy(raised = setting)
    ContainerLayer.Track -> copy(track = setting)
    ContainerLayer.Subtle -> copy(subtle = setting)
}

/** HCT 明度偏移：tone 夹在 0..100（设置页滑杆范围 ±12）。 */
fun Color.shiftTone(offset: Int): Color {
    if (offset == 0) return this
    val hct = Hct.fromInt(toArgb())
    val tone = (hct.tone + offset).coerceIn(0.0, 100.0)
    return Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
}

/**
 * 菜单条目的按下块（ui-guidelines §4.4.1）：亮色 40% 黑、暗色 25% 白，叠在抬升层上
 * 是中性灰块——与 FlClash 菜单的按下灰块同档，不用 ripple、也不加行内缩放的底色。
 */
@Composable
@ReadOnlyComposable
fun menuItemPressedColor(): Color = MaterialTheme.colorScheme.onSurface.copy(
    alpha = if (isSystemInDarkTheme()) 0.25f else 0.40f,
)

@Composable
@ReadOnlyComposable
fun hazeSurfaceColor(alpha: Float = TopBarHazeAlpha): Color = raisedSurfaceColor().copy(alpha = alpha)
