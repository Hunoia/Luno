package hunoia.luno.runtime.surface

import hunoia.luno.config.model.ColorSpec
import hunoia.luno.core.domain.ImageInsertResult
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.TextInsertResult

/**
 * 非手势 Surface（悬浮球、剪贴板胶囊、网格面板）向手势服务下发命令的注入点。
 *
 * 下沉到 `:core:runtime`：悬浮球 / 网格面板是独立窗口/服务，不能直接拿到
 * `GestureCoordinator`；由 `SideGestureService` 在创建时注入实现，Surface 侧只表达
 * 「按哪个动作开面板 / 转发点击 / 注入文本」，不持有宿主引用。
 *
 * 归属运行时而非 `:feature:gesture-runtime`：端口是「Surface → 手势链路」的跨 feature 契约，
 * 与手势自身的策略实现无关；`floatball` / `gridpanel` 因此不必依赖 `:feature:gesture-runtime`。
 */
object GestureCommand {
    /** 网格面板直开（球上网格按钮）。 */
    var showGridPanel: ((action: StoredAction, anchorX: Int, anchorY: Int) -> Unit)? = null

    /** 球点击转发（携带按钮颜色来源，面板/手势链路从这里走同一套分发）。 */
    var forwardBallTap: ((action: StoredAction, anchorX: Int, anchorY: Int, colorSpec: ColorSpec) -> Unit)? = null

    /**
     * 面板点选转发（返回是否已接管；网格面板据此决定先退场）。
     * [foregroundHint] 是面板打开时的前台应用快照：面板这层全屏浮层会让无障碍
     * `windows` 变空，执行「当前应用」类动作时必须用快照而不是重新解析。
     */
    var forwardPanelTap: (
        (
            action: StoredAction,
            anchorX: Int,
            anchorY: Int,
            colorSpec: ColorSpec,
            foregroundHint: String?,
        ) -> Boolean
    )? = null

    /**
     * 快照「当前前台应用」：返回空字符串 = 桌面/无应用，null = 无法确定（执行时再实时解析）。
     * 面板必须在自身窗口挂上之前调用，否则全屏浮层会把下层应用窗口挡成不可见。
     */
    var snapshotForegroundApp: (() -> String?)? = null

    /** 在屏幕坐标处注入文本（剪贴板部件拖入输入框）。 */
    var insertText: (suspend (text: String, x: Int, y: Int) -> TextInsertResult)? = null

    /**
     * 结果胶囊行的点击动作：经手势容器的执行口（带无障碍执行器），返回真实成败。
     *
     * 悬浮球 / 结果胶囊独立于无障碍服务存在，但 `accessibility.*` 类动作只有手势容器
     * 的 Dispatcher 能执行；服务未运行时调用方回落到进程级 Surface 执行口。
     */
    var dispatchCapsuleAction: (
        (
            action: StoredAction,
            idempotencyKey: String,
            onSettled: (Boolean) -> Unit,
        ) -> Unit
    )? = null

    /** 在无障碍焦点输入框里注入文本（悬浮窗「输入到输入框」）。 */
    var insertTextFocused: (suspend (text: String) -> TextInsertResult)? = null

    /** 在无障碍焦点输入框上按 IME 回车（提交/搜索，API 30+）；无焦点/不支持返回 false。 */
    var submitFocused: (suspend () -> Boolean)? = null

    /** 把剪贴板里已有的图片粘进焦点输入框（调用方先把图片写进剪贴板）。 */
    var pasteImageFocused: (suspend () -> ImageInsertResult)? = null

    /**
     * 把本地图片副本写进剪贴板，再在屏幕坐标处粘贴。
     * 图片没有 `ACTION_SET_TEXT`，只能依赖目标编辑器支持 `ACTION_PASTE`。
     */
    var pasteImageAt: (
        suspend (
            imagePath: String,
            mime: String?,
            x: Int,
            y: Int,
        ) -> ImageInsertResult
    )? = null

    /** 文本分词：把文本送进 OCR 结果页的分词视图；返回是否成功弹起。 */
    var showOcrSegmentText: ((text: String) -> Boolean)? = null

    /** 剪贴板图片 OCR：解码并拉起 OCR 结果页；返回是否成功弹起。 */
    var showClipboardOcr: (suspend (uri: android.net.Uri, mimeType: String) -> Boolean)? = null
}
