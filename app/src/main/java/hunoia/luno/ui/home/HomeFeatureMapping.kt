package hunoia.luno.ui.home

import hunoia.luno.R
import hunoia.luno.config.model.HomeFeature
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/** 特色功能卡片的预览样式：各功能一种辨识度高的构图，不再统一用渐变。 */
enum class HomeFeaturePreviewKind {
    /** 取一套内置调色板的真实色带。 */
    PaletteBand,

    /** 同心涟漪环（到达提示的「扩散」感）。 */
    RippleRings,

    /** 明暗对半底 + 一排主题色圆点。 */
    ThemeDots,

    /** 胶囊搜索框 mock。 */
    SearchPill,

    /** 两个 chip 之间一个箭头（分发）。 */
    DispatchFlow,

    /** 数条递减宽度的圆角条（剪贴板内容）。 */
    ClipboardLines,

    /** 冷色底 + 大雪花图标（冻结）。 */
    FreezeBadge,
}

/** 一个特色功能卡片的展示元数据（不含跳转：跳转由 [HomeScreen] 按 feature 分发到现有回调）。 */
data class HomeFeatureSpec(
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: LunoIcon,
    val preview: HomeFeaturePreviewKind,
)

/** 语义 id → 展示元数据；与 `MainTab.contentDescriptionRes` 同一套「枚举在 domain、投影在 app」做法。 */
fun HomeFeature.spec(): HomeFeatureSpec = when (this) {
    HomeFeature.Palette -> HomeFeatureSpec(
        titleRes = R.string.home_feature_palette,
        subtitleRes = R.string.home_feature_palette_hint,
        icon = LunoIcons.Palette,
        preview = HomeFeaturePreviewKind.PaletteBand,
    )

    HomeFeature.AlertEffect -> HomeFeatureSpec(
        titleRes = R.string.home_feature_alert,
        subtitleRes = R.string.home_feature_alert_hint,
        icon = LunoIcons.AutoAwesome,
        preview = HomeFeaturePreviewKind.RippleRings,
    )

    HomeFeature.Appearance -> HomeFeatureSpec(
        titleRes = R.string.home_feature_appearance,
        subtitleRes = R.string.home_feature_appearance_hint,
        icon = LunoIcons.Brush,
        preview = HomeFeaturePreviewKind.ThemeDots,
    )

    HomeFeature.SearchEngine -> HomeFeatureSpec(
        titleRes = R.string.home_feature_search,
        subtitleRes = R.string.home_feature_search_hint,
        icon = LunoIcons.Search,
        preview = HomeFeaturePreviewKind.SearchPill,
    )

    HomeFeature.DispatchRules -> HomeFeatureSpec(
        titleRes = R.string.home_feature_dispatch,
        subtitleRes = R.string.home_feature_dispatch_hint,
        icon = LunoIcons.Link,
        preview = HomeFeaturePreviewKind.DispatchFlow,
    )

    HomeFeature.Clipboard -> HomeFeatureSpec(
        titleRes = R.string.clipboard_settings_entry,
        subtitleRes = R.string.home_feature_clipboard_hint,
        icon = LunoIcons.ContentPaste,
        preview = HomeFeaturePreviewKind.ClipboardLines,
    )

    HomeFeature.AppFreeze -> HomeFeatureSpec(
        titleRes = R.string.app_control_settings_entry,
        subtitleRes = R.string.home_feature_appfreeze_hint,
        icon = LunoIcons.AcUnit,
        preview = HomeFeaturePreviewKind.FreezeBadge,
    )
}
