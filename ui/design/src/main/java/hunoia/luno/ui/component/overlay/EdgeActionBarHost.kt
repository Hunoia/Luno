package hunoia.luno.ui.component.overlay

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import hunoia.luno.bridge.ui.systemBarsSafeAreaOrNull
import hunoia.luno.ui.overlay.EdgeBarLayout
import hunoia.luno.ui.theme.MenuInnerShape
import hunoia.luno.ui.theme.MenuShape
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** 溢出面板停留打开阈值：停在「更多」上多久自动展开（不抬手可继续滑入选择）。 */
private const val OverflowDwellMillis = 280L

/**
 * 边缘动作条宿主：统一负责屏幕度量、条体渲染、溢出面板与「更多」停留计时。
 *
 * 三处共用（识屏幽灵卡 / 剪贴板部件 / 剪贴板页）。手势仍由调用方驱动：每次移动写
 * [EdgeBarDragState.move]，松手写 [EdgeBarDragState.resolve]；本组件只读状态渲染，
 * **不吃触摸** —— 面板只由停留展开、随手指移动收起，没有「点选」这条输入路径。
 *
 * [origin] 是承载层左上角在屏幕上的位置（窗口坐标 → 屏幕坐标的平移量）。整窗浮层传
 * `Offset.Zero`；面板窗口 / 页面若有偏移时由调用方传实际原点。
 */
@Composable
fun EdgeActionBarHost(
    state: EdgeBarDragState,
    visibleSlots: List<EdgeBarSlot>,
    overflowSlots: List<EdgeBarSlot>,
    modifier: Modifier = Modifier,
    origin: Offset = Offset.Zero,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val systemBars = remember {
        context.getSystemService(WindowManager::class.java)
            ?.systemBarsSafeAreaOrNull()
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val sizePx = IntSize(
            with(density) { maxWidth.roundToPx() },
            with(density) { maxHeight.roundToPx() },
        )
        val insets = remember(systemBars, density) {
            EdgeBarLayout.Insets(
                top = (systemBars?.top ?: 0).toFloat(),
                bottom = (systemBars?.bottom ?: 0).toFloat(),
            )
        }
        SideEffect { state.setScreenMetrics(sizePx, density.density, insets) }

        // 停留「更多」280ms 自动展开（手指不动也能触发）；移开格位会自动取消。
        LaunchedEffect(state.activeIndex, state.overflowOpen) {
            if (!state.overflowOpen && state.hasOverflow && state.activeIndex == state.moreIndex) {
                delay(OverflowDwellMillis)
                if (!state.overflowOpen && state.activeIndex == state.moreIndex) {
                    state.openOverflow()
                }
            }
        }

        val bar = state.bar
        if (bar != null) {
            EdgeActionBar(
                bar = bar.translated(-origin.x, -origin.y),
                slots = visibleSlots,
                activeSlot = if (state.overflowOpen) -1 else state.activeIndex,
                screenWidthPx = sizePx.width.toFloat(),
                screenHeightPx = sizePx.height.toFloat(),
            )
        }
        if (state.overflowOpen) {
            OverflowPanel(
                state = state,
                slots = overflowSlots,
                origin = origin,
            )
        }
    }
}

/**
 * 溢出面板：视觉与工具条同一套（同一个 `inverseSurface` 底、同一套内容色），
 * 圆角走菜单族而不是胶囊 —— 胶囊在 168dp 宽、多行高的面板上会变成巨圆角。
 *
 * 面板不吃触摸：选中行只跟随手指位置高亮，松手在调用方的拖拽手势里结算。
 */
@Composable
private fun OverflowPanel(
    state: EdgeBarDragState,
    slots: List<EdgeBarSlot>,
    origin: Offset,
) {
    val panel = state.overflowPanel ?: return
    val density = LocalDensity.current.density
    val scroll = rememberScrollState()
    // 命中换算与视觉滚动同源：滚动时把偏移回写给状态机。
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.value }.collect { state.overflowScrollPx = it.toFloat() }
    }

    val x = (panel.left - origin.x).roundToInt()
    val y = (panel.top - origin.y).roundToInt()
    val panelWidth = (panel.width / density).dp
    val panelHeight = (panel.height / density).dp
    val container = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f)
    val content = MaterialTheme.colorScheme.inverseOnSurface
    // 高亮与工具条同一套：只染强调色 + 一层很淡的底，不用整块 primary 实心。
    val accent = MaterialTheme.colorScheme.inversePrimary
    Column(
        modifier = Modifier
            .offset { IntOffset(x, y) }
            .width(panelWidth)
            .height(panelHeight)
            .background(container, MenuShape)
            .padding(EdgeOverflowLayout.PaddingDp.dp)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(EdgeOverflowLayout.GapDp.dp),
    ) {
        slots.forEachIndexed { index, slot ->
            val active = state.overflowActiveIndex == index
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EdgeOverflowLayout.RowHeightDp.dp)
                    .background(
                        if (active) accent.copy(alpha = 0.16f) else Color.Transparent,
                        MenuInnerShape,
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = slot.icon,
                    contentDescription = null,
                    tint = if (active) accent else content.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = slot.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
