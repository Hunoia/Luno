package hunoia.luno.action.executor

import android.view.Choreographer
import hunoia.luno.action.controller.AccessibilityController
import hunoia.luno.action.controller.IntentController
import hunoia.luno.action.model.Action
import hunoia.luno.actions.R
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.core.domain.ActionFailure
import hunoia.luno.core.domain.ActionResult
import hunoia.luno.core.domain.InputTextSource
import hunoia.luno.core.domain.TextInsertResult
import hunoia.luno.core.domain.resolve
import hunoia.luno.core.extension.ActionExecutor
import hunoia.luno.core.extension.ExecutorContext
import hunoia.luno.shizuku.ShizukuFacade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDateTime
import kotlin.coroutines.resume

/** 注入触点前隐藏触钮的时长：要盖住整段注入（tap 100ms）之后再让触钮回来。 */
private const val BUTTON_HIDE_MS = 250L

/** 隐藏触钮后等它真正不可触的帧数（WM 事务要等一次 traversal 才落到输入分发）。 */
private const val BUTTON_HIDE_SETTLE_FRAMES = 2

// shell 兜底用的键码：无障碍不在位时仍要能把导航类动作做完。
private const val KEYCODE_BACK = 4
private const val KEYCODE_HOME = 3
private const val KEYCODE_APP_SWITCH = 187
private const val KEYCODE_POWER = 26
private const val KEYCODE_SLEEP = 223

class AccessibilityExecutors(private val controller: AccessibilityController) : ActionExecutor {

    override val supportedTypes: Set<String> = setOf(
        "accessibility.back", "accessibility.home", "accessibility.recents",
        "accessibility.tap",
        "accessibility.scrollForward", "accessibility.scrollBackward",
        "accessibility.scrollToTop", "accessibility.scrollToBottom",
        "accessibility.screenshot", "accessibility.screenPick",
        "accessibility.inputText",
        "screen.annotate",
        "accessibility.splitScreen",
        "accessibility.powerButton", "accessibility.notificationPanel",
        "accessibility.quickPanel", "accessibility.lockScreen",
    )

    override suspend fun execute(action: Action, context: ExecutorContext): ActionResult {
        return when (action) {
            is Action.Back -> withShellFallback(controller.back()) {
                hunoia.luno.shizuku.ShizukuInputInjection.keyEvent(KEYCODE_BACK)
            }

            is Action.Home -> withShellFallback(controller.home()) {
                hunoia.luno.shizuku.ShizukuInputInjection.keyEvent(KEYCODE_HOME)
            }

            is Action.Recents -> withShellFallback(controller.recents()) {
                hunoia.luno.shizuku.ShizukuInputInjection.keyEvent(KEYCODE_APP_SWITCH)
            }

            is Action.Tap -> {
                val (x, y) = context.touchPosition
                    ?: return ActionResult.Failed(ActionFailure.InvalidParameter)
                hideButtonAndSettle(context)
                withShellFallback(controller.click(x, y)) {
                    hunoia.luno.shizuku.ShizukuInputInjection.tap(x, y)
                }
            }

            is Action.ScrollForward -> executionResult(controller.scrollFocused(true))

            is Action.ScrollBackward -> executionResult(controller.scrollFocused(false))

            is Action.ScrollToTop -> executionResult(controller.scrollToTop())

            is Action.ScrollToBottom -> executionResult(controller.scrollToBottom())

            is Action.Screenshot -> {
                // fire-and-forget：takeScreenshot 的回调是异步且无失败语义，
                // 这里拿不到真实成败，统一按成功收口（失败静默）。
                context.scope.launch {
                    delay(200)
                    controller.takeScreenshot()
                }
                ActionResult.Success()
            }

            is Action.ScreenPick -> {
                // 拾取层必须挂在无障碍服务窗口上（TYPE_ACCESSIBILITY_OVERLAY 规则，
                // 与屏幕取点同款）；执行能走到这里就说明 a11y 侧活着。
                val contextPosition = context.triggerContext?.position
                val shown = if (contextPosition != null) {
                    // 全屏手势：动作仍然无参，锚点由触发上下文提供，直接落到幽灵卡。
                    context.surfaces.showScreenPickPortal(
                        x = contextPosition.first,
                        y = contextPosition.second,
                        sessionId = context.triggerContext?.sessionId,
                    )
                } else {
                    context.surfaces.showScreenPick()
                }
                if (shown) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)
            }

            is Action.InputText -> {
                // 剪贴板来源现读（与「分享剪贴板文本」同一条路）；其余来源不碰系统。
                val clipboard = if (action.source == InputTextSource.CLIPBOARD) {
                    (ClipboardCenter.read() as? hunoia.luno.bridge.system.ClipboardContent.Text)?.text
                } else {
                    null
                }
                val text = action.source.resolve(action.text, clipboard, LocalDateTime.now())
                if (text == null) {
                    ActionResult.Failed(
                        ActionFailure.ExecutionFailed,
                        context.environment.appContext.getString(
                            if (action.source == InputTextSource.CLIPBOARD) {
                                R.string.input_text_clipboard_empty
                            } else {
                                R.string.input_text_empty
                            },
                        ),
                    )
                } else {
                    when (controller.insertText(text)) {
                        TextInsertResult.Inserted,
                        TextInsertResult.InsertedViaClipboard,
                        -> ActionResult.Success()

                        // 没有输入框是最常见的失败：给用户一句能看懂的提示，别只报「执行失败」。
                        TextInsertResult.NoTarget -> ActionResult.Failed(
                            ActionFailure.ExecutionFailed,
                            context.environment.appContext.getString(R.string.input_text_no_target),
                        )

                        TextInsertResult.Failed -> ActionResult.Failed(ActionFailure.ExecutionFailed)
                    }
                }
            }

            is Action.ScreenAnnotate -> {
                // 截屏是异步的：这里只确认「已接管」，失败由宿主 toast，不打开空画布。
                val shown = context.surfaces.showScreenAnnotate()
                if (shown) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)
            }

            is Action.SplitScreen -> executionResult(controller.toggleSplitScreen())

            is Action.PowerButton -> withShellFallback(controller.powerDialog()) {
                // 短按电源键只会熄屏；电源菜单是长按语义。
                hunoia.luno.shizuku.ShizukuInputInjection.keyEvent(KEYCODE_POWER, longPress = true)
            }

            is Action.NotificationPanel -> withShellFallback(controller.notificationPanel()) {
                hunoia.luno.shizuku.ShizukuInputInjection.expandNotifications()
            }

            is Action.QuickPanel -> withShellFallback(controller.quickPanel()) {
                hunoia.luno.shizuku.ShizukuInputInjection.expandQuickSettings()
            }

            is Action.LockScreen -> {
                // 先播到压黑（最长 2.3s，失败/未配置立即返回）再真正锁屏；
                // 返回时黑幕仍保持在屏，息屏广播会拆除，避免动画先摘窗造成的亮帧。
                context.surfaces.playScreenOffEffect()
                withShellFallback(controller.lockScreen()) {
                    hunoia.luno.shizuku.ShizukuInputInjection.keyEvent(KEYCODE_SLEEP)
                }
            }

            else -> ActionResult.Failed(ActionFailure.Unsupported)
        }
    }

    private fun executionResult(performed: Boolean): ActionResult = if (performed) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)

    /**
     * 先试无障碍，失败再试 shell。能力闸已放行「无障碍或 Shizuku 任一」，
     * 所以这里只负责在两条实现里挑一条能成的：无障碍在位时延迟最低，不在位时靠 shell。
     */
    private suspend fun withShellFallback(
        viaAccessibility: Boolean,
        shell: suspend () -> Boolean,
    ): ActionResult {
        if (viaAccessibility) return ActionResult.Success()
        return if (shell()) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)
    }

    /**
     * 先隐藏触钮并等它真的不可触再注入：`hideGestureButton` 只加 `FLAG_NOT_TOUCHABLE`
     * 并发一笔 WM 事务，不同步生效；不等落地，点击会被触钮自己的捕获窗口吃掉。
     * WMS 从 App 侧观测不到，按帧等待是最近似做法（主 overlay 本身不挡注入）。
     */
    private suspend fun hideButtonAndSettle(context: ExecutorContext) {
        context.hideGestureButton(BUTTON_HIDE_MS)
        awaitFrames(BUTTON_HIDE_SETTLE_FRAMES)
    }

    /** 等 N 个 vsync（走 Choreographer，分发链路都在 Main 上）。 */
    private suspend fun awaitFrames(count: Int) = suspendCancellableCoroutine { cont ->
        val choreographer = Choreographer.getInstance()
        var remaining = count
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                remaining--
                if (remaining > 0) choreographer.postFrameCallback(this) else cont.resume(Unit)
            }
        }
        choreographer.postFrameCallback(callback)
        cont.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
    }
}

class IntentExecutors(private val intentController: IntentController) : ActionExecutor {

    override val supportedTypes: Set<String> = setOf(
        "intent.openUrl",
        "intent.shareText",
        "intent.shareFile",
        "intent.assist",
    )

    override suspend fun execute(action: Action, context: ExecutorContext): ActionResult = when (action) {
        is Action.OpenUrl -> {
            val ok = context.surfaces.openUrl(
                action.url,
                action.miniWindow,
                action.queryParameters,
                context.launchAnchor,
            )
            if (ok) ActionResult.Success() else ActionResult.Failed(ActionFailure.ExecutionFailed)
        }

        is Action.ShareText -> {
            // 空参数 = 选择页直接选的「分享剪贴板文本」；非空 = 搜索「分享」打开方式带入的查询文本。
            val text = action.text.ifBlank {
                (ClipboardCenter.read() as? hunoia.luno.bridge.system.ClipboardContent.Text)?.text.orEmpty()
            }
            if (text.isBlank()) {
                ActionResult.Failed(ActionFailure.InvalidParameter)
            } else {
                intentController.shareText(text)
            }
        }

        is Action.ShareFile -> context.surfaces.shareFile()

        is Action.Assist -> intentController.launchAssist()

        else -> ActionResult.Failed(ActionFailure.Unsupported)
    }
}

class InternalExecutors : ActionExecutor {

    override val supportedTypes: Set<String> = setOf(
        Action.NONE_TYPE_ID, "internal.subGesture",
        "internal.hideTriggerButton", "internal.hideFloatBall",
        Action.ShowResultCapsule.TYPE_ID,
        "internal.quickSearch", "internal.gridPanel",
        "internal.volumeScrub",
        "internal.pointer",
        "internal.recentsPicker",
        "internal.previousApp",
        "internal.openPage",
    )

    override suspend fun execute(action: Action, context: ExecutorContext): ActionResult = when (action) {
        is Action.None -> ActionResult.Success()

        is Action.SubGesture -> ActionResult.Success()

        is Action.HideTriggerButton -> {
            // 只作用于触发本次动作的触钮；没有来源按钮（浮球/面板等）时静默跳过。
            context.hideTriggerButton()
            ActionResult.Success()
        }

        is Action.HideFloatBall -> {
            // toggle：隐藏中再触发 = 恢复。球未运行时命令未注册，静默成功。
            context.surfaces.toggleFloatBallHide()
            ActionResult.Success()
        }

        is Action.ShowResultCapsule -> {
            // 球未运行 / 无悬浮窗权限时只记未送达；场景动作不弹失败提示（同 HideFloatBall 口径）。
            if (action.text.isNotBlank()) {
                context.surfaces.showResultCapsule(action.text, action.clickAction)
            }
            ActionResult.Success()
        }

        is Action.QuickSearch -> {
            context.surfaces.showQuickSearch()
            ActionResult.Success()
        }

        is Action.GridPanel -> executeGridPanel(action, context)

        is Action.VolumeScrub -> {
            if (context.surfaces.showVolumeScrub(action.stepThresholdDp)) {
                ActionResult.Success()
            } else {
                ActionResult.Failed(ActionFailure.ExecutionFailed)
            }
        }

        is Action.Pointer -> {
            // 已有会话时 begin 拒绝重复开启，按幂等成功收口。
            context.surfaces.showPointer()
            ActionResult.Success()
        }

        is Action.OpenPage -> {
            if (context.surfaces.openInternalPage(action.pageId)) {
                ActionResult.Success()
            } else {
                ActionResult.Failed(ActionFailure.InvalidParameter, "page_missing")
            }
        }

        is Action.PreviousApp -> {
            context.surfaces.previousApp()
            ActionResult.Success()
        }

        else -> ActionResult.Failed(ActionFailure.Unsupported)
    }

    /**
     * 网格面板：面板被删时按「无动作」静默收口，不报失败让手势链路弹错误提示。
     * 空面板照常弹——面板本体就是编辑入口，拦掉空面板第一项永远加不上。
     * 浮窗入口走注入的 `context.showGridPanel`，不直接摸浮窗。
     */
    private fun executeGridPanel(action: Action.GridPanel, context: ExecutorContext): ActionResult {
        if (!context.surfaces.gridPanelExists(action.panelId)) {
            return ActionResult.Success()
        }
        // 无触点路径（自动化/库测试）退屏幕中心；浮窗侧再夹取屏内。
        val anchor = context.touchPosition ?: run {
            val dm = context.environment.appContext.resources.displayMetrics
            dm.widthPixels / 2 to dm.heightPixels / 2
        }
        context.surfaces.showGridPanel(action.panelId, anchor.first, anchor.second)
        return ActionResult.Success()
    }
}

/**
 * 自定义命令：跑 shell，按开关复制输出 / 提示结果 / **把输出插入焦点输入框**。
 *
 * [insertText] 是可选的插入端口：只有带无障碍服务的手势宿主能注入；主进程
 * （Surface 直派发）没有无障碍服务，插入开关在那里明确失败而不是静默不做事。
 */
class ShellExecutor(
    private val insertText: ((String) -> TextInsertResult)? = null,
) : ActionExecutor {

    override val supportedTypes: Set<String> = setOf("shell.custom")

    override suspend fun execute(action: Action, context: ExecutorContext): ActionResult = when (action) {
        is Action.CustomCommand -> {
            val command = action.command.trim()
            val result = ShizukuFacade.runShellCommand(command)
            if (action.copyOutput && result.stdout.isNotBlank()) {
                ClipboardCenter.copyText(
                    result.stdout,
                    label = context.environment.appContext.getString(R.string.action_shell_clipboard_label),
                )
            }
            val message = if (action.showToast) {
                if (result.isSuccess) {
                    result.stdout.ifBlank { "No output" }
                } else {
                    result.errorMessage.ifBlank { result.stdout.ifBlank { "Unknown error" } }
                }.take(500)
            } else {
                null
            }
            if (!result.isSuccess) return ActionResult.Failed(ActionFailure.ExecutionFailed, message)
            if (!action.insertOutput) return ActionResult.Success(message)
            val output = result.stdout.trimEnd()
            if (output.isBlank()) {
                return ActionResult.Failed(
                    ActionFailure.ExecutionFailed,
                    context.environment.appContext.getString(R.string.shell_insert_no_output),
                )
            }
            val inserter = insertText ?: return ActionResult.Failed(
                ActionFailure.ExecutionFailed,
                context.environment.appContext.getString(R.string.input_text_unavailable),
            )
            when (inserter(output)) {
                TextInsertResult.Inserted,
                TextInsertResult.InsertedViaClipboard,
                -> ActionResult.Success(message)

                TextInsertResult.NoTarget -> ActionResult.Failed(
                    ActionFailure.ExecutionFailed,
                    context.environment.appContext.getString(R.string.input_text_no_target),
                )

                TextInsertResult.Failed -> ActionResult.Failed(ActionFailure.ExecutionFailed)
            }
        }

        else -> ActionResult.Failed(ActionFailure.Unsupported)
    }
}
