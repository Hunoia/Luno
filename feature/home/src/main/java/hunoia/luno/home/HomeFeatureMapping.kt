package hunoia.luno.home

/**
 * 功能卡片的预览样式：各功能一种辨识度高的构图，不再统一用渐变。
 */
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

/**
 * 契约里的 `HomeCard.previewKey` → 预览构图。
 *
 * key 由所属模块声明，构图归 UI 层（`:core:extension` 不引 Compose）。
 */
private val previewKinds: Map<String, HomeFeaturePreviewKind> = mapOf(
    "paletteBand" to HomeFeaturePreviewKind.PaletteBand,
    "rippleRings" to HomeFeaturePreviewKind.RippleRings,
    "themeDots" to HomeFeaturePreviewKind.ThemeDots,
    "searchPill" to HomeFeaturePreviewKind.SearchPill,
    "dispatchFlow" to HomeFeaturePreviewKind.DispatchFlow,
    "clipboardLines" to HomeFeaturePreviewKind.ClipboardLines,
    "freezeBadge" to HomeFeaturePreviewKind.FreezeBadge,
)

/** 已实现的预览 key；门禁据此校验每张卡片声明的 key 都有人解释。 */
val knownPreviewKeys: Set<String> get() = previewKinds.keys

/** 未知 key 回落 [HomeFeaturePreviewKind.PaletteBand]：卡片照样能开，不会因为写错 key 变空白。 */
fun previewKindOf(key: String?): HomeFeaturePreviewKind = previewKinds[key] ?: HomeFeaturePreviewKind.PaletteBand
