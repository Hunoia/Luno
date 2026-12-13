package hunoia.luno.core.extension

import android.content.Context
import android.net.Uri
import hunoia.luno.action.model.Action
import hunoia.luno.core.domain.ActionFailure
import hunoia.luno.core.domain.ActionMetadata
import hunoia.luno.core.domain.ActionRequest
import hunoia.luno.core.domain.ActionResult
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.domain.LaunchSpec
import hunoia.luno.core.domain.QueryParam
import hunoia.luno.core.domain.StoredAction
/**
 * 执行口的对外契约（`:feature:execute`）。
 *
 * 执行口只做 Execute：找定义 → 校验参数 → 查能力闸 → 调执行。它不认识 Trigger（手势、
 * 面板、自动化），也不认识宿主实现 —— 一切需要的能力都由这里定义的端口从 `:app` 注入。
 * 这样 `:feature:execute` 的依赖仅为 `core:common / core:domain / core:bridge`。
 */

/** 执行口需要的宿主能力（context / 无障碍服务 / 前台应用查询）。 */
interface ExecuteEnvironment {
    val appContext: Context

    /** 当前前台包名；读不到返回 null。 */
    fun currentPackageName(): String?
}

/**
 * 动作执行产生的 Surface 副作用与启动基础设施（面板 / 搜索 / 球 / 触钮 / 指针 /
 * 音量刮擦 / 启动应用 / 打开链接）。
 *
 * 实现方在 `:app`：执行口只声明「要弹哪个面、要起谁」，不碰窗口与启动细节，
 * 也不持有配置模型（小窗设置等由实现侧读）。
 */
interface SurfaceHost {
    fun showQuickSearch()

    /** 调起系统语音识别弹窗；结果由 Surface Activity 处理。 */
    fun showSpeechRecognition(): Boolean
    fun showGridPanel(panelId: String, anchorX: Int, anchorY: Int)

    /** 网格面板是否还存在（面板被删时按无动作静默收口）。 */
    fun gridPanelExists(panelId: String): Boolean

    /** 音量刮擦 overlay；参数是每档位移阈值（dp），null = 用实现侧默认值。 */
    fun showVolumeScrub(stepThresholdDp: Int?): Boolean
    fun showPointer(): Boolean

    /** 临时隐藏触发钮（触发钮才隐藏；非手势链路无触发钮）。 */
    fun hideGestureButton(buttonId: String, delayMs: Long)

    /** 按全局「手势工具」里的时长临时隐藏指定触钮。 */
    fun hideTriggerButton(buttonId: String)

    /**
     * 锁屏前的关闭动画：有配置时等它压到全黑（实现侧自带上限），否则立即返回。
     * 返回时黑幕仍在屏上，宿主随后调用锁屏；息屏广播负责拆除。
     * 默认空实现：不支持动效的宿主（测试 / 精简上下文）不引入等待。
     */
    suspend fun playScreenOffEffect() = Unit

    /** 界面级临时隐藏悬浮球（toggle）：再次触发立即恢复；前台离开 / 锁屏由球服务随运行态清。 */
    fun toggleFloatBallHide()

    /**
     * 弹出结果胶囊（场景胶囊输出）：文案已带 `{app}` / `{screen}`，由实现侧替换；
     * [clickAction] 是胶囊行的点击动作，仍走统一执行口。默认空实现 = 不支持（测试 / 精简宿主）。
     */
    suspend fun showResultCapsule(
        text: String,
        clickAction: StoredAction? = null,
    ): Boolean = false

    /** 切到最近访问的非黑名单应用。 */
    suspend fun previousApp()

    /** 启动应用（小窗模式等全局设置由实现侧读）。 */
    suspend fun launchApp(spec: LaunchSpec): Boolean

    /** 打开链接（Query 参数与小窗设置由实现侧处理）。 */
    suspend fun openUrl(
        url: String,
        miniWindow: Boolean,
        queryParameters: List<QueryParam>,
        anchor: Pair<Int, Int>? = null,
    ): Boolean

    /** 启动已声明的 App Shortcut（入参是落库的快捷方式 JSON）。 */
    suspend fun launchShortcut(dataJson: String): Boolean

    /** 打开应用详情页；userId 非 0 时按对应分身用户打开。 */
    suspend fun openAppDetails(packageName: String, userId: Int = 0): ActionResult

    /** 当前应用以小窗打开；包名 / Activity 解析与全局设置由实现侧负责。 */
    suspend fun launchInPopup(packageName: String, anchor: Pair<Int, Int>? = null): ActionResult

    /** 当前应用挂成 MIUI 迷你小窗；位置/互换设置由实现侧读。 */
    suspend fun launchMiniWindow(packageName: String, anchor: Pair<Int, Int>? = null): ActionResult

    /** 分享文件：挑文件页（Activity）归 Surface 层。 */
    fun shareFile(): ActionResult

    /** 屏幕取点（transient Surface）：挂在无障碍服务窗口上。 */
    fun showScreenPick(): Boolean

    /**
     * 全屏手势的识屏入口：直接落到幽灵卡，锚点为按下点。
     * [sessionId] 用于取回按下瞬间的预捕获快照（同进程短期上下文）。
     */
    fun showScreenPickPortal(x: Int, y: Int, sessionId: String?): Boolean

    /** 屏幕标注：截屏 + 浮层；返回 false = 未接管（服务未就绪 / 窗口被拒）。 */
    fun showScreenAnnotate(): Boolean

    /** 图片编辑：系统图片选择器 → 全屏标注页；返回 false = 未启动。 */
    fun openImageAnnotate(): Boolean

    /** 拍照识别：直接调系统相机，拍完进 OCR 结果页框选识别；返回 false = 未启动。 */
    fun openPhotoRecognize(): Boolean

    /** 从相册选图：系统相册选图，再进 OCR 结果页框选识别；返回 false = 未启动。 */
    fun openGalleryRecognize(): Boolean

    /**
     * 打开 Luno 自身页面（唯一受控的自导航动作）：只转发 `pageId`，
     * 页面解析与导航由主进程的页面路由完成。
     */
    fun openInternalPage(pageId: String): Boolean

    /** 剪贴板分词：把文本送进 OCR 结果页做分词视图；返回是否成功弹起。 */
    fun showOcrSegmentText(text: String): Boolean

    /** 剪贴板 OCR：解码图片并送 OCR 结果页识别；失败返回带因结果（含模型未就绪）。 */
    suspend fun showClipboardOcr(uri: Uri, mimeType: String): ActionResult
}

/** 三态反馈文案与 Toast 出口：资源归属执行口之外，执行口只拿已本地化的字符串。 */
interface ExecuteMessages {
    fun failureText(reason: ActionFailure): String
    fun capabilityText(capability: Capability): String
    fun showToast(text: String)
}

/** 动作目录端口：typeId → 元数据。实现方在 `:feature:actions`。 */
fun interface ActionCatalog {
    fun definition(typeId: String): ActionMetadata?
}

/**
 * StoredAction → 执行器输入（[Action]）的映射端口。实现方在 `:feature:actions`。
 *
 * 映射失败只能抛 [ActionMappingException]：执行口据此返回三态，不允许异常冒出协程。
 */
fun interface ActionFactory {
    fun fromStored(stored: StoredAction): Action
}

/** 动作映射失败：`unsupported` = 未知 typeId；否则为参数非法。 */
class ActionMappingException(
    val unsupported: Boolean,
    message: String? = null,
) : Exception(message)

/**
 * 一次分发调用：`ActionRequest` 是唯一输入，其余是触发侧在提交前补好的上下文。
 *
 * 触发源专属状态（按钮、锚点、触点）不允许进入 Executor 的选择或执行分支。
 */
data class ExecuteCall(
    val request: ActionRequest,
    /** 手势触点（px）：点按类动作没填坐标时的兜底，也是面板锚点。 */
    val touchPosition: Pair<Int, Int>? = null,
    /**
     * 启动类动作的小窗落点（px）：手势直发 = 当前触点，面板 = 面板打开时的触点。
     * 与 [touchPosition] 分开：面板打开后手指可能已经移走，点击类动作仍要落在真实触点。
     */
    val launchAnchor: Pair<Int, Int>? = null,
    /**
     * 面板打开时的前台应用快照（空串 = 桌面/无应用，null = 未采集）。
     * 网格面板全屏浮层会让无障碍 `windows` 变空，不能用执行时的实时解析替代。
     */
    val foregroundHint: String? = null,
    /** 触发按钮 id：`internal.hideTriggerButton` 的临时隐藏作用于它。 */
    val sourceButtonId: String? = null,
)

/** 分发落定回执：由调用方决定怎么用（手势侧据此发事件、刷新可见性）。 */
data class ExecuteSettlement(
    val request: ActionRequest,
    /** 落定的动作 typeId：动作库引用已就地解析为条目动作。 */
    val typeId: String,
    val result: ActionResult,
) {
    val succeeded: Boolean get() = result is ActionResult.Success
}
