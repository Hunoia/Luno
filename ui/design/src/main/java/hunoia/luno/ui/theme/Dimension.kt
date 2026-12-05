package hunoia.luno.ui.theme

import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.theme.ContainerSmoothing
import sv.lib.squircleshape.CornerSmoothing

// Component sizes
val MarkColorSize = 20.dp

// 设置页调色板预览：色点直径与彩虹条高度。两者都不随字体缩放（纯色块/色条），是固定尺寸语义。
val PaletteDotSize = 18.dp
val PalettePreviewHeight = 24.dp

/** 调色板预览里相邻色点的间距。 */
val PaletteDotSpacing = 4.dp

/** 调色板色条内相邻色块之间的硬分段缝（与列表的 [SegmentedGap] 无关，色块边界语义）。 */
val PaletteColorGap = 2.dp

/**
 * 调色板色点的命中区（设置页「主色 seed」直选行）。
 *
 * 18dp 的可视色点套 36dp 命中区：这是 §1 第 6 条允许下调的情形（外部几何压死 —— 5 列换行、
 * 相邻命中区不重叠、色块边界可辨），低于默认 48dp 但守住 `SubMinInteractiveSize`。
 */
val PaletteDotTouchSize = 36.dp

/** 调色板编辑页的可视化色块边长与圆角条高度。同为固定尺寸色块语义，不随字体缩放。 */
val PaletteSwatchSize = 48.dp
val PaletteStripHeight = 32.dp

/** 调色板库大卡上方的完整色带高度。 */
val PaletteCardStripHeight = 104.dp

/** 调色板编辑页顶部的「整套效果」色带高度（比列表缩略条更高）。 */
val PaletteEditorStripHeight = 44.dp

/** 调色板色块下方 HEX 标签的最小行高；实际行高按 fontScale 放大，避免大字体裁切。 */
val PaletteHexLabelHeight = 16.dp

/** 查看页底部 pager 色点的命中区下限（= SubMinInteractiveSize）与可视直径。 */
val PalettePagerDotTouchSize = 36.dp
val PalettePagerDotSelectedSize = 16.dp
val PalettePagerDotSize = 10.dp

/** 查看页彩虹模式的竖向采样色带高度。 */
val PaletteRainbowStripHeight = 120.dp

/**
 * 列表行（`LunoRowBase` 一族：设置行 / 开关行 / 多选行 / 输入行）的最小高。
 *
 * 56 与 FlClash `prism_ui` 的 `listRowMinHeight = 56` 同档，也等于 M3 `ListTokens` 的单行值。
 * 说明：M3 1.5 的 `ListItem` 在 `measure` 里就按它兜底（`calculateHeight` =
 * `max(token, 内容高)`，`place` 按该值 layout），所以这个下界平时是**显式契约**、不改变现状；
 * M3 若哪天把这层兜底挪走（只剩 intrinsic 用），行会静默掉到内容高（≈40，被 48 命中区下限兜住）。
 * 要真把行调高，改这里：外层下界 > 56 才会压过 M3 的兜底。
 */
val ListRowMinHeight = 56.dp

/** 滑杆行最小高：与列表行同档，滑杆内容（标题 + 轨道 + 两端提示）不挤。 */
val SliderRowMinHeight = 56.dp
val MinInteractiveSize = 48.dp

/**
 * 紧凑命中区下限：密排自绘命中区（月历格、时间表盘刻度、多列网格）与卡片内纯图标工具条共用。
 * 使用前提见 ui-guidelines §1.6（相邻命中区不重叠、边界可辨、存在替代入口）。
 */
val SubMinInteractiveSize = 36.dp

// 卡片内纯图标工具条的紧凑尺寸：仅在内容空间受挤压时使用（见 ui-guidelines §4.8，36–48dp 档）
val CompactToolbarHeight = SubMinInteractiveSize
val CompactControlIconSize = 20.dp
val RowIconSize = 24.dp
val BadgeIconSize = 16.dp

/** 页面背景图片选择行的缩略图边长（正方形裁切）。 */
val PageBackgroundThumbSize = 40.dp

/** 工具条内相邻图标按钮的间隙：只为拆开命中区，不是页面级留白。 */
val ToolbarIconGap = 4.dp

/**
 * 面板内应用图标的固定解码上限：请求不随面板拖拽 / 缩放尺寸逐帧变化，
 * 否则 Coil 会每帧重建请求并重新解码，表现就是图标不停闪（§4.6 性能约束）。
 */
val AppIconDecodeSize = 96.dp
val TopBarPaddingExtra = 8.dp
val TopBarTitlePadding = 12.dp

/** 波浪进度条高度：小于此值波幅没有空间，只适合平条。 */
val ProgressBarHeight = 12.dp

/** 页面加载态圆环直径：`LoadingState` 用。按用户要求提到 60dp。 */
val LoadingIndicatorSize = 60.dp

// Layout spacing
val PageGutter: Dp get() = UiAppearance.pageGutter
val ListSpacing: Dp get() = UiAppearance.listSpacing

/** 显式「无间距」：`contentPadding = NoSpacing` 这类语义，避免调用点写裸 `0.dp`。 */
val NoSpacing = 0.dp

/** 横向筛选 chip 行（含搜索框下的引擎条）上下留白：行高由 chip 决定，这里只给呼吸空间。 */
val FilterRowVerticalPadding = 4.dp

val ListItemVerticalPadding = 12.dp
val CardInnerSpacing = 8.dp

// 滑杆行内容横向内边距：与普通设置行（RowInnerPadding=16dp）对齐，行内容位置一致。
val SliderInnerPadding = 16.dp

/** 滑杆 thumb 宽度：与 M3 Slider 默认 handle 同宽，拖动映射按轨道净宽（总宽 − thumb）换算。 */
val SliderThumbWidth = 20.dp
val ContentBottom = 24.dp
val SheetListMaxHeight = 420.dp

/**
 * 底部弹层的两个停靠点（ui-guidelines §4.4）：先露 9/16 屏，上拉到大段 90% 屏。
 *
 * 与 FlClash `snapSheetDetents` 同档；内容比中段矮时贴着内容高停靠（两段合一），
 * 不硬撑出一片空白。
 */
const val SheetMediumFraction = 9f / 16f
const val SheetLargeFraction = 0.9f

/** 浮卡几何：medium 停靠时左右 / 底部各内缩一档，四角全圆；large 停靠通栏贴底。 */
val SheetFloatInset = 8.dp

/** 卡片顶边距状态栏的最小留白：键盘抬起、卡片上浮时也不钻到状态栏底下。 */
val SheetTopMargin = 8.dp

/**
 * 上拉越过 large 停靠点的橡皮筋（FlClash `_rubberBand` 同档）：最多拉伸 [SheetRubberBandExtent]，
 * 阻尼系数 [SheetRubberBandCoefficient]。不加的话上拉到底就是硬停，手感是死的。
 */
val SheetRubberBandExtent = 100.dp
const val SheetRubberBandCoefficient = 0.55f

/**
 * 松手收口的投影时间：按 `UIScrollView.DecelerationRate.fast` 投影 0.099s 的位置挑最近停靠点。
 * 位置阈值（「拖过一半」）在 medium ↔ large 之间要拖很久才翻段，投影则是甩一下就过去。
 */
const val SheetProjectionTime = 0.099f

/**
 * 甩动收口：朝目标方向带一点冲过停靠点（FlClash `_thrownRatio` / `_fullThrow` / `_hardestThrow`）。
 * 朝反方向的甩动直接丢掉，不反向弹。
 */
const val SheetThrownRatio = 0.8f
const val SheetFullThrow = 0.3f
const val SheetHardestThrow = 0.75f

/** 鼠标滚轮：两次事件间隔小于它算同一次滚动，一次滚动只翻一段停靠点。 */
const val SheetWheelTurnGapMillis = 500L

/** 拖拽手柄：28×4（FlClash `SheetDragHandle` 同款），上下各留 6dp 呼吸。 */
val SheetDragHandleWidth = 28.dp
val SheetDragHandleThickness = 4.dp
val SheetDragHandleTopPadding = 6.dp
val SheetDragHandleBottomPadding = 6.dp

/** Sheet 悬浮顶栏工具行高（FlClash `sheetToolbarHeight` 48 同款）。 */
val SheetTopBarHeight = 48.dp

/**
 * 内建顶栏占用的总高度：手柄（上 [SheetDragHandleTopPadding] + [SheetDragHandleThickness] +
 * 下 [SheetDragHandleBottomPadding]）+ 工具行 [SheetTopBarHeight]。
 *
 * 带内建顶栏的 sheet 由内容自己滚动，调用方要把该值计入滚动内容的 `top` padding：
 * 首项因此从顶栏下方开始，上滑后仍可从顶栏后方穿过。
 */
val SheetTopBarBlockHeight = SheetTopBarHeight + SheetDragHandleTopPadding + SheetDragHandleThickness + SheetDragHandleBottomPadding

/**
 * 带内建顶栏的 sheet 滚动内容首项让位：顶栏块高 + 页面边距。
 *
 * 用 getter 读取 [PageGutter]，用户改页面边距时立即生效。
 */
val SheetContentTopPadding: Dp get() = SheetTopBarBlockHeight + PageGutter

/**
 * 弹层里可滚动诊断 / 说明文本的最大高度：超过后文本自己滚动，不把弹层撑到满屏
 * （比 [SheetListMaxHeight] 矮，给标题与按钮留出空间）。
 */
val DialogScrollMaxHeight = 320.dp

/**
 * 下拉 / 长按菜单的最大高度：内容超过时菜单内滚动，不为放下更多项而无限加高
 * （ui-guidelines §4.4.1）。
 */
val MenuMaxHeight = 420.dp

/**
 * 下拉菜单的最小 / 最大宽度：短标签也保持可扫读的卡片宽度，长标签在 [MenuMaxWidth]
 * 内截断（ui-guidelines §4.4.1，与 FlClash `menuMinWidth / menuMaxWidth` 同档）。
 */
val MenuMinWidth = 160.dp
val MenuMaxWidth = 280.dp

/**
 * 菜单卡片内衬：条目块距卡片边的距离。选中 / 按下块内缩一档，形成「卡片里一张块」的
 * 同心几何（条目圆角 = 卡片圆角 − 本值，见 [MenuInnerShape]）。
 */
val MenuItemInset = 8.dp

/**
 * 菜单条目内距：左右对称 16dp（与 FlClash `contentPadding` 同档）。
 *
 * 早期版本给「有 trailing」的条目收一档到 8dp，结果同一菜单里选中行和未选中行的右内距
 * 不一样、对勾贴边——条目块的高亮宽度必须一眼同样宽，特例作废。
 */
val MenuItemHorizontalPadding = 16.dp
val MenuItemVerticalPadding = 12.dp

/** 图标边长与图标↔文案 / 文案↔对勾的间距（左右同一条，不另开 trailing 特例）。 */
val MenuItemIconSize = 20.dp
val MenuItemIconGap = 12.dp

/** 菜单锚点与卡片之间的间隙：按压点 / 行尾到卡片边缘的呼吸空间。 */
val MenuAnchorGap = 4.dp

/** 菜单卡片与屏幕边缘的留白：靠边时不贴死（与 FlClash `_screenMargin` 同档）。 */
val MenuScreenMargin = 16.dp

/**
 * 按下即开的按压超时（ms）：这段时间内滑动超过 touch slop 就交给列表滚动，不展开菜单。
 *
 * 为什么需要它：设置行在 `LazyColumn` 里，按下即展开会抢走「从这一行起手滚动」的手势；
 * 100ms 内抬手仍按点按展开（FlClash `kPressTimeout` 同档）。
 */
const val MenuPressTimeoutMillis = 100L

// Gesture / interaction thresholds
val MiniWindowWidth = 200.dp

/**
 * 记账页「左滑进入资产」的提交距离：卡片外区域横向拖过这么远，松手才进资产页。
 *
 * 与月汇总卡自己的「横滑切月」（同一次拖动的方向相反语义）分开：卡片消费掉的手势不会
 * 传到这里，所以两者不冲突。这个值只负责「确认不是手滑」。
 */
val LedgerSwipeToAssetsThreshold = 120.dp

// Shape primitives
val ShapeExtraSmall = 4.dp
val TileInnerPadding = ShapeExtraSmall
val ShapeSmall = 8.dp
val ShapeMedium = 12.dp
val ShapeLarge = 16.dp
val ShapeExtraLarge = 32.dp

// 连续曲率平滑度（ui-guidelines §2.1.3）：全仓只有两个值，页面不得覆盖。
// 容器 0.48（Medium）；胶囊 0.2（Small）——胶囊端部本来就是弧，档位一大就读作圆角矩形。
//
// 半径上限：容器必须满足 r ≤ h / (2(1+s))，s = 0.48 时 r ≤ h / 2.96。
// 50dp 行取 16dp（上限 16.9）、96dp 卡取 32dp（上限 32.4）；改档位必须重算（§2.1.2 第 3 条）。
val ContainerSmoothing = CornerSmoothing.Medium
val CapsuleSmoothing = CornerSmoothing.Small

// Shape instances（四角色见 §2.1.1；半径/形态可由用户按组件族覆盖，见 §2.5）
// 小角也用同一几何家族，只换档位，不另开一套圆弧形状。
// 全部走委托形状：每次 layout 读一次 `UiAppearance`，改设置自动重排，调用点无需传参。
val SmallShape: Shape = DelegatingShape(ShapeRole.Compact)
val MediumShape: Shape = DelegatingShape(ShapeRole.CompactMedium)

/** 列表与卡（行 / 组卡 / 分段组 / 输入框 / 空态 / 横幅）。 */
val LargeShape: Shape = DelegatingShape(ShapeRole.List)
/** 悬浮操作按钮：与列表分开成族，圆角可单独调。 */

/** 菜单项与 sheet 按钮（48dp 族）。 */
val MenuShape: Shape = DelegatingShape(ShapeRole.Menu)

/** 紧凑工具条（标注页，48dp 族）。 */
val ToolbarShape: Shape = DelegatingShape(ShapeRole.Toolbar)

/** 菜单选中块：菜单圆角 − 8dp（同心，§4.1）。 */
val MenuInnerShape: Shape = DelegatingShape(ShapeRole.MenuInner)
val ExtraLargeShape: Shape = DelegatingShape(ShapeRole.Sheet)
// 底部弹层的形状不再是单一 token：底角随停靠进度插值、按浮起进度收放，
// 一律走 `UiAppearance.sheetShape(bottomProgress)`（§4.4），这里不再导出静态 `SheetTopShape`。

// 胶囊：零直边百分比 50/(1+s)，随高度自适应，不写 dp（§2.1.2 第 2 条）。
// 底栏、指示 pill、chip、模糊胶囊、固定高度单行输入都用它，不再按尺寸开 dp token。
val CapsuleShape: Shape = DelegatingShape(ShapeRole.Capsule)

// Bottom bar
// 底栏与屏幕底边的间距（命名沿用 padding，实为整条底栏的外边距），三处底栏共用同一值。
val BottomBarPadding = 16.dp
val BottomBarHeight = 56.dp
val BottomBarIconSize = 30.dp

// 底栏与指示 pill 都用胶囊角色（§2.1.1），半径由 CapsuleShape 按各自高度算出。
// 主页底栏 Tab 格宽，指示 pill 同宽
val BottomBarTabWidth = 76.dp

// 主页双球停靠栏（导航球 + 快捷球）的几何 token 见 DockDimension.kt。

// Segmented list tokens

/** 列表 / 组卡当前生效半径：读「列表与卡片」设置，越界由 [UiAppearance.resolvedRadius] 收敛到合法档。 */
val ContainerRadius: Dp get() = UiAppearance.resolvedRadius(ShapeRole.List).dp
val ConnectionRadius = 5.dp

/** 分段列表的行间缝合缝：全仓唯一缝宽，页面不得另传 `contentSpacing`。 */
val SegmentedGap = 2.dp

/**
 * 组头徽标胶囊的纵向内边距。
 *
 * 不复用 [SegmentedGap]：缝宽是列表几何，徽标内边距是文字呼吸空间，两者语义无关，
 * 改缝宽不该连带改徽标高度。
 */
val BadgeVerticalPadding = 2.dp

// OCR 分词 chip 可见高度；命中区与之同高，行距即 chip 高，分词排版更紧凑。
val OcrChipMinHeight = 32.dp

// Row icon badge
val RowIconBadgeSize = 32.dp
val RowIconBadgeIconSize = 20.dp

/** 主页运行状态卡的图标徽章圆底直径（内嵌 [RowIconSize] 图标）。 */
val StatusBadgeSize = 40.dp

/** 状态卡徽章大号直径（A 方案大胆英雄用；内嵌图标随尺寸缩放）。 */
val StatusBadgeLargeSize = 56.dp

/** 状态卡徽章中号直径（权限状态卡用）。 */
val StatusBadgeMediumSize = 44.dp

/** 主页「功能」横向卡片宽度（约并排两张，超出即横滑）。 */
val FeatureCardWidth = 152.dp

/** 功能卡片顶部预览带高度（色带 / 渐变 / 图标底）。 */
val FeatureCardPreviewHeight = 72.dp

/** 功能横向列表缘头箭头胶囊边长。 */
val FeatureScrollHintSize = 32.dp

/** 行首图标与标题、行尾多个部件之间的间距（行内，不是页面间距）。 */
val RowLeadingGap = 12.dp
val RowTrailingGap = 6.dp

// Quick launcher panel
// 面板底色只用 surfaceContainerHigh 一层，图标与按键都不自带底色方块，
// 所以这里的间距 token 同时是图标尺寸算式的输入，改动要连带看 QuickLaunchBody.kt 的 iconSizePx。
val PanelPaddingHorizontal = 10.dp
val PanelPaddingVertical = 10.dp

// 候选项是决策区，列宽有意固定而不跟网格自适应：面板拉宽时保持大图标。
val CandidateColumnWidth = 64.dp
val CandidateRowSpacing = 2.dp

// 单行候选项的高度下界。QuickLaunchBody 用它兜底面板内容高度，
// 见 requiredContentHeight。
val CandidateMinHeight = 40.dp

// 网格 cell 与 AppItem 的内边距
val GridCellSpacing = 4.dp
val AppItemPadding = 4.dp

// 应用抽屉的组头（⭐ 常用区 / 字母）：上留白拉开与上一节的距离，下留白贴近本节图标
val AppSectionHeaderTopPadding = 6.dp
val AppSectionHeaderBottomPadding = 2.dp
val AppSectionHeaderIconSize = 16.dp

// 字母索引条（应用抽屉边缘滑杆）：高度够时整条全显，放不下只显示当前附近 3–7 个字母；
// 选中位固定在条中心、滑动的是字母条本身（气泡贴在选中位内侧）。
// 条目高 = 可用高 / 字母数，夹在实测字高（字形不被裁剪）与 LetterIndexItemMaxHeight 之间；
// 连三个完整字母都放不下就整条隐藏（宁可没有滑杆，也不给一排裁掉半截的字）。
val LetterIndexTouchWidth = 28.dp
val LetterIndexIdealItemHeight = 32.dp
val LetterIndexItemMaxHeight = 40.dp
val LetterIndexItemVerticalPadding = 2.dp
val LetterIndexHorizontalPadding = 4.dp
val LetterIndexBubbleSize = 40.dp
val LetterIndexBubbleGap = 4.dp

/** 应用选择页底部：字母滑杆与悬浮模糊胶囊之间的水平间隙。 */
val LetterBarCapsuleGap = 12.dp

// 动作选择页底部字母拨盘（LetterDial）：收起一行 / 按压展开成圆盘，
// 字母贴圆周、指针在正上方。展开盘只画指针附近的窗口个字母。
val LetterDialRowHeight = 30.dp
val LetterDialRowItemWidth = 30.dp
const val LetterDialRowVisibleCount = 5

// 展开态：一大段圆弧（圆心远在屏幕下方），只在屏上露出顶部一段弧；
// 弧顶相对底栏上线抬高 LetterDialApexRise；弧上总槽位 LetterDialArcVisibleCount，
// 两端渐隐后清晰可见约 7 个。字母落在弧线内侧（朝圆心），不压在线上。
val LetterDialApexRise = 96.dp
const val LetterDialArcVisibleCount = 9
val LetterDialArcBandWidth = 18.dp
val LetterDialLetterInset = 26.dp
val LetterDialPointerWidth = 14.dp
val LetterDialPointerHeight = 8.dp

// 拖动灵敏度：按滑动速度分配，慢拖细、快拖粗。
// 速度在 slow..fast（dp/ms）之间时，增益从 slow 线性升到 fast。
const val LetterDialDragGainSlow = 0.55f
const val LetterDialDragGainFast = 1.6f
const val LetterDialDragSpeedSlow = 0.03f
const val LetterDialDragSpeedFast = 0.5f

// 贴边自动滚：左右各 30% 屏宽为触发带；带内越靠边、滑得越快则越快，
// 满速 0.42 字母/帧 ≈ 25 字母/秒；停住时降到 floor 倍底速，仍持续滚。
const val LetterDialEdgeBandFraction = 0.30f
const val LetterDialEdgeSpeedMax = 0.42f
const val LetterDialEdgeSpeedFloor = 0.4f

// 列表自身滚动（拖 / fling）收起拨盘；拨盘刚跳转后的短暂 scroll-in-progress 不算。
const val LetterDialCollapseGraceMillis = 200L

// 键盘：行间距与键间距共用一个值
val KeyboardGap = 6.dp
val KeyboardRowCount = 3

// 动作库图标选择器的图标尺寸
val PageMatchIconSize = 28.dp
val EmptyStateHeight = 88.dp

// 底部药丸：网格底部展开键盘，设置页 / 密码页底部返回应用页，共用一个组件
val PillWidth = 44.dp
val PillHeight = 5.dp
val PillPaddingVertical = 6.dp
val PillAlpha = 0.35f

// 按压缩放反馈（全站统一，替代 ripple；见 ui-guidelines §5.3）

/** 大目标（行 / 卡 / 键）的按压缩放幅度。 */
val PressScaleLarge = 0.96f

/** 紧凑目标（图标按钮 / 圆点 / chip）的按压缩放幅度。 */
val PressScaleCompact = 0.90f

/** 紧凑目标的判据：最小边不超过它的可点区域按 compact 档缩。 */
val PressScaleCompactThresholdDp = MinInteractiveSize

/** 按压缩放防抖：这段时间内松手不缩（列表快速滑动不闪缩）。 */
const val PressFeedbackDebounceMillis = 80L

// 面板内上拖手势阈值（网格顶部展开键盘、页面底部返回应用页共用）
val DragThresholdPx = 32f

/**
 * 边缘继续滑打开页面的越界阈值：内容到顶 / 底后还要再拖这么远才触发。
 *
 * 与 [DragThresholdPx] 分开定：那个是「开始响应拖动」的下限，这个是「确认不是手滑」的距离，
 * 太小会把每次到边的正常回弹都变成跳页。
 */
val OverscrollOpenThreshold = 96.dp

/**
 * 内容不满一屏时的越界阈值倍数。
 *
 * 短页面上每次拖动都是越界，没有「正常滚动」做对照，分不清「想滚但没东西滚」和
 * 「想跳页」——所以要求拖得更远才武装。指示层照常浮出，用户看得见松手会发生什么。
 */
const val OverscrollShortPageFactor = 2f

/**
 * 越界指示开始浮现的距离：到边后拖这么远才出胶囊，再继续拖到 [OverscrollOpenThreshold] 才武装。
 *
 * 起算点不能是 0：贴边回弹是常态，一碰就浮一个胶囊会非常吵。
 */
val OverscrollHintThreshold = 24.dp

// 非档位类动效 / 编排延迟（不参与应用档位，见 Motion.kt）

/** 内容级反馈（行底色、选中态透明度等）的短过渡。 */
const val MotionSelection = 150

/** 页面内内容互换的进场。 */
const val MotionContentIn = 200

/** 页面内内容互换的退场。 */
const val MotionContentOut = 150

/**
 * 进场等键盘真正出现的兜底上限（ms）：输入弹层 gate 在首个 IME inset 上，显式 `show(ime)`
 * 被个别 ROM 吞掉时不能一直不显示卡片，等满它就照常起播（键盘之后由用户点输入框拉起）。
 */
const val ImeBootstrapTimeoutMs = 600L

/**
 * 退场等键盘真正收起的兜底上限（ms）：卡片已退场后保持窗口，等 IME 隐藏再拆窗（输入框 /
 * `InputConnection` 活到键盘下滑动画播完，否则最后一段被截断）。键盘不收起时不能一直挡着，
 * 等满它就照常拆窗。
 */
const val ImeHideSettleTimeoutMs = 400L

/** 弹层遮罩不透明度（`scrim` role）：遮罩自己画 + 跟退场动画一起淡出，不用窗口 dim。 */
const val DialogScrimAlpha = 0.22f

/** 指针光标跟随触点的平滑（属于跟手，不参与档位）。 */
const val MotionPointerFollow = 45

/** 指针光标点击涟漪（点击反馈，不参与档位）。 */
const val MotionRipple = 300

val MiniWindowDefaultHeight = 267.dp

val IconEmptyAlpha = 0.4f

// Feedback illustrations
val EmptyStateIconSize = 64.dp
val EmptyStatePaddingVertical = 32.dp

// Wide content gutter（空态 / 选择器 sheet 的横向留白）
val LargeGutter = 24.dp

// Elevation
val ElevationSmall = 3.dp

// Color picker canvas geometry
val CanvasThumbRadius = 10.dp

/** 画布拖拽把手的热区半径（大于可视半径，手指好命中；角度盘与取色器共用）。 */
val CanvasHitRadius = 26.dp
val CanvasStrokeWidth = 2.dp

/** 透明度/明度滑块的触达高度（轨道可视高度更小，整行是热区）。 */
val HueBarTouchHeight = 32.dp

// 颜色选择器：色相 + 饱和度圆盘直径
val ColorWheelSize = 260.dp

// Trigger-distance canvas geometry
val DistanceTrackHeight = 16.dp
val DistanceStrokeWidth = 4.dp

// Haze 背后模糊半径见 Backdrop.kt 的 HazeBlurRadius。

// 语义动效 token（ui-guidelines.md §2.4）：页面禁止再写裸 tween(数字)。
const val MotionPageEnter = 200
const val MotionPageExit = 150

/** 一级 tab 切换（整屏滑动）：慢慢滑过去，不要抢手。 */
const val MotionTabSwitch = 340

/** 页面进场期间的「内容切换保护」窗口：滑入的弹簧尾段（<1px）早已看不见，等它停下才允许换内容。 */
const val MotionPageSlideSettle = 320

/**
 * 点击跳转的节流窗口（ms）：与页面过渡时长同档。
 *
 * 过渡期间旧页仍可点，连点会连压两层页面；窗口内的重复点击只放行一次。
 * 不直接复用 [MotionPageSlideSettle]：那个是「内容切换保护」，这个是「点击防抖」，
 * 将来任一方的时长调整不该牵连另一方。
 */
const val NavTapGuardMillis = 350L

const val MotionSwapIn = 160
const val MotionSwapOut = 120
const val MotionPress = 120
const val MotionSettle = 240
const val MotionSubtle = 180
const val MotionStatusIn = 220
const val MotionStatusOut = 140
const val MotionCellIn = 120
const val MotionCellOut = 100

/** 面板出现 / 收口的位移距离（dp）：面板走位移而不是整层淡入淡出（ui-guidelines §3「面板」）。 */
val PanelAppearSlide = 16.dp

/**
 * 面板进退场的缩放起止档：进场 0.25→1，退场 1→0.25；缩放锚点落在触发点，缩放为主、位移为辅
 * （ui-guidelines §5.1）。网格面板 / 快捷启动 / 动作面板共用 `Modifier.panelAppear`，只此一份。
 */
const val PanelAppearScale = 0.25f

/**
 * 面板进退场 alpha 的收口尾段比例：进度其余部分保持不透明，alpha 只在尾段收掉。
 * 退场以缩放 / 位移为主体，alpha 仅用来避免移窗时的硬切（ui-guidelines §5.1）：
 * 0.3 = 前 70% 进度保持不透明地缩回（此时代码的缩放整形已缩到 ~63% 尺寸），
 * 末 30%（标准档 60ms）边缩边淡。取 0.15 时只剩 30ms（~2 帧），真机上看起来就是硬切。
 */
const val PanelFadeTailFraction = 0.3f

/** 双击确认窗口（ms）：面板内置习惯打卡 / 待办完成的倒计时时长，不随系统动画缩放改变。 */
const val MotionConfirmCountdown = 1200

// 编辑页底部保存 FAB 的边长（大字体下仍可点，命中区见 MinInteractiveSize）。

// 标注工具卡（主卡 + 二级卡）默认贴屏边距：底边与左右各一个值。
// 两条宿主（屏幕标注浮层窗口 / 图片编辑页）共用，宽度按 屏宽 − 2 × 本值 推。
val AnnotateCardEdgeMargin = 16.dp

// 习惯日历点阵：编辑页近 30 天日历与网格面板部件共用语义（命中区 48dp 见 §1.6）。
val HabitDayCellMinHeight = 48.dp

// 待办提醒展开后是三列滚轮（日期 / 时 / 分），行高随字体推出、宽度按列权重分，
// 不再有固定高度的选择区 token：高度约束统一由弹窗卡片的 heightIn(max) 提供。
val HabitDayCellPaddingVertical = 3.dp
val HabitDayDotSize = 14.dp
val HabitDayDotStroke = 1.5.dp
val HabitDayCheckIconSize = 9.dp
val HabitDayTextDotGap = 2.dp
val HabitCalendarCellGap = 2.dp
val HabitCalendarHeaderGap = 6.dp
val HabitCalendarPaddingVertical = 12.dp
val HabitDayTextAlpha = 0.6f
val HabitWeekdayAlpha = 0.7f

// 主页「今日习惯」行内近 7 天点阵：比日历格（HabitDayDotSize）更密，行尾只有一个打卡按钮，
// 点阵本身不可点，因此点径可以小于 48dp 基线（ui-guidelines §1.6 的密排网格判据）。
val HabitTodayDotSize = 10.dp
val HabitTodayDotMarkSize = 6.dp
val HabitTodayDotGap = 3.dp

// 通知预设编辑页的强调色圆点（预设强调色的示意）。
val NotificationPreviewAccentDotSize = 20.dp
