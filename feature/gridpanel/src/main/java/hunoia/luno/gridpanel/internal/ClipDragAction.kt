package hunoia.luno.gridpanel.internal

import hunoia.luno.gridpanel.R
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * 剪贴板条目拖拽动作条的动作。与识屏工具条同思路：拖动时屏幕边缘浮出动作条，
 * 松手落在哪一格执行哪个动作；**落空（条体范围外松手）= 默认插入到落点**。
 * 直接松手就是插入，所以工具条里不再放「插入」格；[CANCEL] 给的是「拖出去了又反悔」的出路。
 *
 * 动作条的几何与渲染是共享实现（`:ui:design` 的 `EdgeBarDragState` / `EdgeActionBarHost`，
 * 与识屏工具条、剪贴板页长按浮卡同一份），这里只声明「有哪些动作、各自的图标与文案」。
 */
internal enum class ClipDragAction {
    /** 取消本次拖拽：幽灵消失、面板恢复，不向目标应用写入任何内容。 */
    CANCEL,

    /** 文本分词 / 图片 OCR。 */
    RECOGNIZE,

    /** 写回系统剪贴板。 */
    COPY,

    /** 文本送进快速搜索。 */
    SEARCH,

    /** 钉到剪贴板悬浮窗。 */
    FLOAT,

    /** 系统分享面板。 */
    SHARE,
    ;

    val icon: LunoIcon
        get() = when (this) {
            CANCEL -> LunoIcons.Close
            RECOGNIZE -> LunoIcons.TextFields
            COPY -> LunoIcons.ContentCopy
            SEARCH -> LunoIcons.Search
            FLOAT -> LunoIcons.PushPin
            SHARE -> LunoIcons.Share
        }

    val labelRes: Int
        get() = when (this) {
            CANCEL -> R.string.grid_panel_clipboard_cancel
            RECOGNIZE -> R.string.grid_panel_clipboard_recognize
            COPY -> R.string.grid_panel_clipboard_copy
            SEARCH -> R.string.grid_panel_clipboard_search
            FLOAT -> R.string.grid_panel_clipboard_float
            SHARE -> R.string.grid_panel_clipboard_share
        }
}
