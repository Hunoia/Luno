package hunoia.luno.gridpanel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import hunoia.luno.bridge.ui.hapticTick
import hunoia.luno.gridpanel.PanelDockEntry
import hunoia.luno.gridpanel.PanelDockIcon
import hunoia.luno.gridpanel.geometry.ItemCorner
import hunoia.luno.gridpanel.geometry.PanelDockPlacement
import hunoia.luno.gridpanel.geometry.needsScroll
import hunoia.luno.ui.component.FloatingBottomBarDefaults
import hunoia.luno.ui.component.FloatingTabRow
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.component.panel.panelAppear
import hunoia.luno.ui.theme.containerShape
import kotlin.math.roundToInt

/** 底栏与卡片之间的间距。 */
val PanelDockGap = 8.dp

/** 底栏整体高度（含内边距）：开启底栏时从面板可用高度里扣掉它 + [PanelDockGap]。 */
val PanelDockHeight = 56.dp

/** 底栏内边距：选中格四周留一圈，让「底」和「选中的块」分成两层。 */
val PanelDockPadding = 6.dp

/** 单个 tab 的最大宽度：入口少时 tab 不被拉得太散（整条底栏仍与卡同宽）。 */
val PanelDockTabMaxWidth = 64.dp

/** 单个 tab 的最小宽度：命中区硬下限（低于 48dp 点不准），再放不下就横向滚动。 */
val PanelDockTabMinWidth = 48.dp

/** tab 上的图标边长。 */
private val PanelDockIconSize = 22.dp

/**
 * 卡片向底栏上报的定位信息：底栏在**打开时**按卡片冻结一次位置，之后只跟着
 * 出现进度做进出场，切换面板不再重算（见 [PanelDockSession]）。
 *
 * 值都在 layout / draw 阶段读（[Modifier.offset] 与 `graphicsLayer`），逐帧跟随不触发重组。
 */
@Stable
class PanelDockAnchor {
    /** 卡片左上角（屏幕坐标，含位置动画与缩放预览）。 */
    var position: Offset by mutableStateOf(Offset.Zero)

    /** 卡片当前高度 px（可能被底栏预留夹过）。 */
    var cardHeightPx: Float by mutableFloatStateOf(0f)

    /** 卡片当前宽度 px：拖缩放手柄只改宽度时位置 / 高度都不变，冻结也得跟。 */
    var cardWidthPx: Float by mutableFloatStateOf(0f)

    /** 卡片出现进度 0–1。 */
    var progress: Float by mutableFloatStateOf(0f)

    /** 卡片出现时的完整位移（进度 0，向触发点方向）；底栏跟随同一条位移。 */
    var appearSlide: Offset by mutableStateOf(Offset.Zero)

    /** 卡片缩放原点（触发点在卡内的归一化位置）：底栏绕同一屏幕触发点缩放，与卡同步。 */
    var appearOrigin: TransformOrigin by mutableStateOf(TransformOrigin.Center)
}

/**
 * 打开面板时冻结的底栏状态：位置 + 宽度 + 外观都取「打开那一刻」的面板。
 *
 * 冻结是「切换时底栏不动」的实现口径：不同面板的宽高 / 透明度 / 模糊各不相同，
 * 若跟着当前面板走，每切一次底栏都会跳一下、颜色也闪一下。切换只换卡片内容，
 * 卡片反过来以底栏为锚点重新定位（[hunoia.luno.gridpanel.geometry.resolveDockAnchoredCard]）。
 */
@Immutable
data class PanelDockSession(
    val placement: PanelDockPlacement,
    /**
     * 冻结时的卡片宽度比例：之后切换到的面板都用这个宽度渲染，
     * 只换内容不换宽度 —— 底栏不动的前提是卡也不左右跳。
     */
    val cardWidthFraction: Float,
    /** 冻结时的卡片透明度：底栏与卡同源，不随新面板变化。 */
    val cardAlpha: Float,
    /** 冻结时的模糊半径（0 = 关闭）。 */
    val blurRadiusPx: Int,
    /** 冻结时的面板 id：用于判断「这是切换后的卡片还是刚打开的那块」。 */
    val panelId: String,
)

/**
 * 底栏层：宽度与位置都来自冻结值，只跟随卡片的出现进度做 alpha / 位移（不缩放）。
 *
 * [onBounds] 回传底栏在窗口内的矩形：根层的「点空白关面板 / 退编辑」用它做排除，
 * 否则点到胶囊会被当成点空白，面板直接关掉。拖拽隐去时回传 null，表示底栏不再占位。
 *
 * [hiddenForDrag] 与卡片共用 `dragGhost.chromeHidden`：底栏是卡的兄弟、不在卡内，
 * 只隐藏卡片会让幽灵卡拖拽时底栏挂在屏上。
 */
@Composable
fun PanelDockLayer(
    entries: List<PanelDockEntry>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    session: PanelDockSession,
    anchor: PanelDockAnchor,
    /** 当前面板卡的圆角（px）：底栏与卡同源，切换面板后跟着当前卡走，不做冻结。 */
    cornerPx: Float,
    onBounds: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
    /** 拖拽幽灵把面板本体淡出时，底栏跟着一起隐去（底栏不在卡内，必须显式同步）。 */
    hiddenForDrag: Boolean = false,
) {
    if (entries.isEmpty()) return
    val density = LocalDensity.current
    val placement = session.placement
    val widthDp = with(density) { placement.widthPx.toDp() }
    val tabWidthDp = with(density) { placement.tabWidthPx.toDp() }
    // 底栏容器与面板卡同源：同一个 px 圆角，不另选档位（§2.1.1）。
    val shape = remember(cornerPx, density) {
        containerShape(with(density) { cornerPx.toDp() })
    }
    val listState = rememberLazyListState()
    val scrollable = placement.needsScroll
    val view = LocalView.current
    // 当前面板不在底栏成员里时没有任何 tab 该被选中：用 -1 表示「无选中」。
    // 不能 coerceAtLeast(0) —— 否则会把第一个 tab 误标成「当前面板」。
    val selectedIndex = entries.indexOfFirst { it.id == selectedId }
    // 命中矩形自己留一份：hiddenForDrag 翻回 false 时 onGloballyPositioned 不一定再发，
    // 不能只靠它把矩形还给根层，否则恢复后点底栏会被当成点空白。
    var windowBounds by remember { mutableStateOf<Rect?>(null) }

    // 入口放不下时横滑：选中项必须在可视区内，否则「当前在哪块面板」看不出来。
    LaunchedEffect(placement, selectedId, scrollable) {
        if (!scrollable) return@LaunchedEffect
        val index = entries.indexOfFirst { it.id == selectedId }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    Box(
        modifier
            // 位置来自冻结值：切换面板时这里一个像素都不动。
            .offset {
                IntOffset(
                    x = (placement.centerX - placement.widthPx / 2f).roundToInt(),
                    y = placement.topY.roundToInt(),
                )
            }
            .width(widthDp)
            .height(PanelDockHeight)
            // 与卡片同一条出现曲线：同一进度、同一缩放（绕同一屏幕触发点）、同一位移、同一
            // alpha。panelAppear 把缩放/位移/alpha 一并做掉，保证底栏与卡严格同步（含退场）。
            .panelAppear(
                progress = { anchor.progress },
                originForSize = { barSize ->
                    // 屏幕空间触发点 = 卡左上 + 卡内归一化原点 × 卡尺寸；换算到底栏局部坐标，
                    // 使底栏与卡绕同一点缩放（触发点通常落在卡内、底栏上方，缩放向该点收拢）。
                    val pivotX = anchor.position.x + anchor.appearOrigin.pivotFractionX * anchor.cardWidthPx
                    val pivotY = anchor.position.y + anchor.appearOrigin.pivotFractionY * anchor.cardHeightPx
                    val left = placement.centerX - placement.widthPx / 2f
                    val top = placement.topY
                    TransformOrigin(
                        pivotFractionX = if (barSize.width > 0) (pivotX - left) / barSize.width else 0.5f,
                        pivotFractionY = if (barSize.height > 0) (pivotY - top) / barSize.height else 0.5f,
                    )
                },
                slideForSize = { anchor.appearSlide },
                hidden = hiddenForDrag,
            )
            .zIndex(2f)
            .onGloballyPositioned {
                windowBounds = it.boundsInWindow()
                onBounds(if (hiddenForDrag) null else windowBounds)
            },
    ) {
        // hidden 变化不会触发 onGloballyPositioned；显式同步命中矩形。
        LaunchedEffect(hiddenForDrag, windowBounds) {
            onBounds(if (hiddenForDrag) null else windowBounds)
        }
        // 面板同款：真实背景模糊垫底，上面才是「卡色」与描边。隐藏 API 不可用时与卡片
        // 同口径提高不透明度兜底，避免「卡面变实底、底栏仍半透明」的两层观感拉开。
        val blurState = remember { mutableStateOf(BlurState.Pending) }
        val bgAlpha = when {
            session.blurRadiusPx <= 0 -> session.cardAlpha
            blurState.value == BlurState.Unavailable -> maxOf(session.cardAlpha, BlurFallbackAlpha)
            else -> session.cardAlpha
        }
        PanelBlurHost(
            enabled = session.blurRadiusPx > 0 && !hiddenForDrag && anchor.progress > 0.01f,
            radiusPx = session.blurRadiusPx,
            cornerRadiusPx = cornerPx,
            modifier = Modifier.matchParentSize(),
            onStateChanged = { blurState.value = it },
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .background(gridPanelCardColor.copy(alpha = bgAlpha)),
            // 入口少时整条居中聚拢；多到放不下时 LazyRow 自己滚动。
            contentAlignment = Alignment.Center,
        ) {
            if (scrollable) {
                // 回退分支：放不下时横向滚动，选中态退回静态圆角块（没有 pill，手势归滚动）。
                LazyRow(
                    state = listState,
                    modifier = Modifier
                        // wrapContentWidth：入口少时按内容宽居中；多到放不下时按底栏宽裁切并滚动。
                        .wrapContentWidth()
                        .height(PanelDockHeight),
                    contentPadding = PaddingValues(horizontal = PanelDockPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(entries, key = { _, entry -> entry.id }) { _, entry ->
                        PanelDockScrollTab(
                            entry = entry,
                            isSelected = entry.id == selectedId,
                            width = tabWidthDp,
                            onClick = {
                                view.hapticTick()
                                onSelect(entry.id)
                            },
                        )
                    }
                }
            } else {
                // 与主页底栏同源：点击 + 拖动切换，滑动 pill 跟手、按压放大并带速度倾斜。
                // 每颗 tab 自己不缩放、不加 ripple，选中态只由 pill 表达（§5.3）。
                FloatingTabRow(
                    items = entries,
                    selectedIndex = { selectedIndex },
                    onSelected = { index ->
                        view.hapticTick()
                        entries.getOrNull(index)?.let { onSelect(it.id) }
                    },
                    tabWidth = tabWidthDp,
                    colors = FloatingBottomBarDefaults.colors(),
                    tabHeight = PanelDockHeight - PanelDockPadding * 2,
                    modifier = Modifier.align(Alignment.Center),
                    iconContent = { entry, index ->
                        PanelDockGlyph(
                            icon = entry.icon,
                            size = PanelDockIconSize,
                            contentDescription = entry.label,
                            tint = if (index == selectedIndex) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                )
            }
        }
    }
}

/**
 * 放不下时的回退 tab（横向滚动分支）：选中态退回静态圆角块，点击切换。
 * 没有横滑切 tab —— 横向手势归底栏自己的滚动；也不做每 tab 缩放，反馈只留振动。
 */
@Composable
private fun PanelDockScrollTab(
    entry: PanelDockEntry,
    isSelected: Boolean,
    width: Dp,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val tileShape = remember { containerShape(ItemCorner) }
    Box(
        modifier = Modifier
            .width(width)
            .height(PanelDockHeight - PanelDockPadding * 2)
            .clip(tileShape)
            .then(
                if (isSelected) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        PanelDockGlyph(
            icon = entry.icon,
            size = PanelDockIconSize,
            contentDescription = entry.label,
            tint = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/**
 * 面板图标的统一渲染：矢量图标走 [Icon]，名称首字 / 自定义文字走 [TextIconGlyph]。
 * 底栏 tab 与两处设置页行首共用这一份，避免「底栏画得出、设置页画不出」的双实现。
 */
@Composable
fun PanelDockGlyph(
    icon: PanelDockIcon,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    when (icon) {
        is PanelDockIcon.Vector -> Icon(
            imageVector = icon.icon.vector,
            contentDescription = contentDescription,
            modifier = modifier.size(size),
            tint = tint,
        )

        is PanelDockIcon.Glyph -> Box(
            modifier = modifier.size(size),
            contentAlignment = Alignment.Center,
        ) {
            TextIconGlyph(text = icon.text, size = size, color = tint)
        }
    }
}
