package hunoia.luno.gridpanel.internal

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/**
 * 网格项内容的内边距：动作项铺满整格，内置部件也用同一档 4dp，
 * 不再按部件自行叠 6 / 8 / 10 / 14dp（否则相邻格的边缘对不齐）。
 *
 * 同值镜像 `TileInnerPadding`，但不引用 `Dimension.kt`：主题 token 初始化会拉起
 * 形状库，unit test 的 JVM 版本带不动（同 `DockDimension.kt` 的口径）。
 */
internal val WidgetInnerPadding = 4.dp

/**
 * 内置小部件（Compose 自绘，不走 AppWidgetHost）的定义与内容。
 * 不挂整格级手势：编辑态拖拽/缩放由层根 gridLayerGestures 接管。
 */

/** 内置小部件的持久化 id（存进 [hunoia.luno.config.model.GridPanelItem.Kind.Internal.widgetId]）。 */
object InternalWidgetIds {
    const val MEDIA = "internal.media"
    const val VOLUME = "internal.volume"
    const val BRIGHTNESS = "internal.brightness"
    const val RECENTS = "internal.recents"

    /** 页面类部件：整块可滚动的剪贴板历史（默认跨格，内部纵向滚动）。 */
    const val CLIPBOARD = hunoia.luno.config.model.SinglePanelIds.CLIPBOARD

    /** 页面类部件：整块可滚动的应用抽屉（与快速启动器共用应用列表）。 */
    const val APP_DRAWER = hunoia.luno.config.model.SinglePanelIds.APP_DRAWER

    /** 整页快速启动：搜索键盘 + 候选行 + 应用网格，仅作为单功能面板内容。 */
    const val QUICK_LAUNCH = hunoia.luno.config.model.SinglePanelIds.QUICK_LAUNCH

    /** 记录项（统一入口）：按绑定 Entry.form 渲染点阵 / 进度或记数卡（params 存 EntryWidgetParams）。 */
    const val ENTRY = "internal.entry"

    /** 记录项热力图：近 90 天热力格 + 连续天数（params 存 EntryWidgetParams）。 */
    const val HABIT_HEATMAP = "internal.habitHeatmap"

    /** 代办列表：未完成项可勾选 + 未完成数（无 params）。 */
    const val TODO = "internal.todo"

    /** 旧 id：已保存的面板配置继续渲染（映射到统一记录项部件），选择页不再露出。 */
    const val HABIT_HISTORY = "internal.habitHistory"

    /** 旧 id：同 [HABIT_HISTORY]，已保存的记数部件继续渲染。 */
    const val TREND = "internal.trend"

    /** 资源监控：系统内存/CPU + 各应用进程级占用列表（无 params）。 */
    const val SYS_MONITOR = "internal.sysMonitor"

    /** 应用耗电统计：本次充电以来各应用耗电排行（params 存 PowerStatsWidgetParams）。 */
    const val POWER_STATS = "internal.powerStats"

    /** 当前界面：前台 Activity 两行信息，点按复制 / 长按菜单钉悬浮（无 params）。 */
    const val CURRENT_ACTIVITY = "internal.currentActivity"
}

/** 一个内置小部件的选择页条目与落格默认值。 */
data class InternalWidgetDef(
    val id: String,
    val labelRes: Int,
    val spanX: Int,
    val spanY: Int,
)

/** 选择页「Luno 内置」分区的清单：从 [PanelWidgetRegistry] 派生；整页专用的功能不进网格项选择。 */
val InternalWidgetDefs: List<InternalWidgetDef>
    get() = PanelWidgetRegistry.all.filter { it.availableAsGridItem }.map { widget ->
        InternalWidgetDef(
            id = widget.id,
            labelRes = widget.labelRes,
            spanX = widget.defaultSpanX,
            spanY = widget.defaultSpanY,
        )
    }

/**
 * 竖排判定：spanY > spanX 时竖排；正方形保持横排。
 * 滞回下界 [VerticalHysteresis]：resize 时 span 比会来回穿过 1.0，无滞回会反复翻面。
 * 比的是自身占位而非面板行列，否则默认 4 列时横排分支形同虚设。
 */
internal const val VerticalHysteresis = 0.85f

@Composable
internal fun rememberVerticalSpan(spanX: Int, spanY: Int): Boolean {
    var last by remember { mutableStateOf(spanY > spanX) }
    val ratio = spanY.toFloat() / spanX.coerceAtLeast(1).toFloat()
    val vertical = if (last) ratio > VerticalHysteresis else ratio > 1f
    SideEffect { last = vertical }
    return vertical
}

/**
 * 内置部件的最小占位。媒体部件最小 2×1：一格宽（内区约 32dp）连歌名都放不下，
 * 缩放手柄直接不让人拖到那么窄。
 */
fun internalWidgetMinSpan(widgetId: String): Pair<Int, Int> = PanelWidgetRegistry.byId(widgetId)?.let { it.minSpanX to it.minSpanY } ?: (1 to 1)

/**
 * 滑条所在容器的内边距。格子是方格（cellH == cellW），四个方向统一取
 * [WidgetInnerPadding]：1×4 的轨道宽与 4×1 的轨道高才会一致。
 */
internal fun sliderPadding(): PaddingValues = PaddingValues(WidgetInnerPadding)
