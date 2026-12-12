package hunoia.luno.runtime.floatball.inbox

import hunoia.luno.config.model.CapsuleGestureBehavior
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.runtime.floatball.BubbleAnchor
import hunoia.luno.runtime.floatball.CapsuleRowGestures
import hunoia.luno.runtime.floatball.ResultAction
import hunoia.luno.runtime.floatball.alert.AlertLayerPlan
import hunoia.luno.runtime.floatball.alert.AlertPlayPlan
import hunoia.luno.runtime.floatball.alert.PlayOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 收起球长按「管理」菜单里的动作。
 *
 * 只描述语义；合法项由槽位按来源 / 当前条目过滤，具体副作用（写配置 / 起 Activity）
 * 由宿主执行。
 */
internal enum class CapsuleMenuAction {
    CLEAR_QUEUE,
    IGNORE_CURRENT,
    BLOCK_APP,
    APP_NOTIFICATION_SETTINGS,
    OPEN_SETTINGS,
}

// ---- 随迁常量 ----
// 原在 FloatBallService 的 companion 里（私有）。槽位是它们唯一的消费方，跟着槽位走，
// 服务侧不再需要知道这些数值。

/** 跟手换边：形变 / 拖动期间被拒时的短重试节奏（ms）。 */
internal const val FollowHandRetryMs = 120L

/** 跟手换边的重试次数上限。 */
internal const val FollowHandRetryMax = 12

/** 试播演示行的固定 key：重复试播按它去重，不堆叠演示行。 */
internal const val PreviewNotificationKey = "capsule-alert-preview"

/** 试播清理的余量（ms）：动画时长之外再留一段，避免抢在收尾前把演示行删掉。 */
internal const val PreviewCleanupSlackMs = 300L

/** 「已复制」反馈的展示时长（ms）。 */
internal const val CopiedFeedbackMs = 1_500L

/** 结果项滑掉后的同源重弹抑制窗（ms）。 */
internal const val ResultDismissSuppressMs = 10_000L

/** settle 任务并发上限：超出时调用方立即结算，不排队。 */
internal const val SettleJobsMax = 16

/**
 * 槽位这一侧的读数：功能开关、展示门禁、行配置。
 *
 * 宿主（Service）在设置变化时组装一份快照并 [CapsuleSlot.applySettings]，
 * 槽位内部不再直读 `FloatBallSettings`。状态机于是对「设置在何时变化」不敏感，
 * 可以在 JVM 里用固定快照验证。
 *
 * 全部字段带默认值：未接线 / 测试时的空档读数就是 [disabled]。
 */
internal data class CapsuleSlotEnv(
    val source: BallSource,
    /** 功能开关：通知胶囊开关 / 存在启用的识别规则。 */
    val enabled: Boolean = false,
    val followHandEnabled: Boolean = false,
    val autoHideMs: Long = 0L,
    val visibleRows: Int = 1,
    /** 下发给窗口的设置快照（颜色按来源由窗口自己读 `capsuleView(source)`）。 */
    val windowSettings: FloatBallSettings = FloatBallSettings(),
    val rowLongPress: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    val rowSwipeAway: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    val rowSwipeToward: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    val ballLongPressBehavior: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    /** 胶囊行高（dp）；通知球图标按它取尺寸。 */
    val capsuleRowHeightDp: Int = 0,
    /** 主球尺寸（dp）：行高未就绪时图标取这个兜底。 */
    val sizeDp: Float = 0f,
    val dismissSuppressMs: Long = 0L,
    val dismissSuppressEnabled: Boolean = false,
    /** 收起球拖到底部删除目标松手时清空队列。 */
    val dragToDismiss: Boolean = true,
    /** 展开态点胶囊外空白处收起。 */
    val closeOnOutsideTap: Boolean = true,
    /** 通知按应用分组（结果胶囊恒不分组）。 */
    val groupByApp: Boolean = true,
) {
    companion object {
        /** 未接线 / 测试用的空档读数：全关、无内容。 */
        fun disabled(source: BallSource) = CapsuleSlotEnv(source = source)
    }
}

/**
 * 槽位对宿主（Service）的回调面：原 inner class 直读的 outer 成员，全部收在这里。
 *
 * 槽位不认识 Service：它只需要能问权限、取文案、排协程、往系统里投通知。
 * 测试用 fake 实现，状态机就能在 JVM 上跑。
 */
internal interface CapsuleSlotHost {
    /**
     * 这个内容浮层此刻能不能在屏上：overlay 权限、手势总闸、锁屏、面板软隐藏。
     *
     * **惰性求值，不做快照**——场景 / 锁屏 / 面板都在设置变化之外变，
     * 塞进快照就要在那些变化点补下发，容易漏同步。
     */
    fun transientOverlayAllowed(): Boolean

    /** Surface 软隐藏位（面板 / 手势软隐藏）。 */
    fun isSoftHidden(): Boolean

    fun isScreenLocked(): Boolean

    fun dp2px(dp: Float): Int

    /** 取文案资源（试播演示行的标题 / 正文）。 */
    fun string(resId: Int): String

    /** 本进程包名（试播通知的归属）。 */
    val contextPackageName: String

    /** 队列为空 / 图标加载失败时的兜底铃铛图标。 */
    val bellIcon: Any

    /**
     * 后台加载应用图标，回主线程后经 [onLoaded] 回调。
     * 返回任务句柄（可取消）；槽位用 [Job] 跟踪重取。
     */
    fun loadIcon(pkg: String, sizePx: Int, onLoaded: (Any?) -> Unit): Job?

    /** 带任务语义的协程（跟手换边的重试）；跑在主线程 scope 上。 */
    fun launch(block: suspend () -> Unit): Job

    /** 显隐场景是否放行这个目标。 */
    fun sceneAllows(targetId: String): Boolean

    /** 点按条件胶囊（收起圆）触发的配置动作，提交统一执行口；不回收任何行。 */
    fun runSceneCapsuleAction(action: StoredAction)

    fun refreshWindows()

    fun ensureImeObserver()

    fun forgetCapsuleHidden(notificationKey: String): Boolean

    /** 取消该通知仍在途的到达提示投递；false = 没抢到（提示已落地）。 */
    fun cancelPosted(notificationKey: String): Boolean

    /** 播放胶囊层动效（试播）。 */
    fun playAlertPlan(plan: AlertPlayPlan, onStarted: () -> Unit): PlayOutcome
}

/**
 * 槽位对窗口的依赖面。`BallCapsuleWindow` 实现它；测试用 fake 记录调用。
 *
 * 收槽位状态机真正会调的成员，以及 Service 的锁屏 / 转屏 / IME / 到达提示路径
 * 经 `slot.window` 调用的窗口生命周期成员。后者不属于状态机，但同样是「窗口面」。
 */
internal interface CapsuleWindow {

    /** 行数来源：设置变化时窗口从这里读，避免窗口自己持设置。 */
    var visibleRowsSource: (() -> Int)?

    // ---- 回调接线：槽位构造窗口后立刻赋值 ----

    var onBodyTapped: ((String) -> Unit)?
    var onExpandRequested: (() -> Unit)?
    var onCollapsedLongPress: (() -> Unit)?
    var onResultAction: ((String, ResultAction) -> Unit)?
    var onCollapsed: (() -> Unit)?
    var onSwipedAway: ((String) -> Unit)?
    var onPressStateChanged: ((Boolean) -> Unit)?
    var onDragFinished: ((Float, Float) -> Unit)?
    var onReady: (() -> Unit)?
    var onUnavailable: (() -> Unit)?

    /** 收起球长按「管理」菜单选中一项。 */
    var onManageAction: ((CapsuleMenuAction) -> Unit)?

    /** 通知行菜单里点了系统通知动作（[actionIndex]）；[reply] = 该动作带 RemoteInput。 */
    var onNotificationAction: ((String, Int, Boolean) -> Unit)?

    /**
     * 收起球拖动中：通知宿主显示 / 收起底部删除目标。
     * [active] = false 表示拖动结束（无论是否命中）。
     */
    var onCircleDragState: ((centerX: Float, centerY: Float, active: Boolean) -> Unit)?

    /**
     * 松手时询问是否落在删除目标上。返回 true = 已消费（宿主负责清队列），
     * 窗口跳过贴边与落点持久化。
     */
    var onDismissDrop: ((centerX: Float, centerY: Float) -> Boolean)?

    // ---- 展开 / 收起 ----

    /** 展开胶囊；false = 窗口拒绝（挂窗失败等），槽位按「未展开」记账。 */
    fun showCapsule(items: List<BallItem>, index: Int): Boolean

    /**
     * 以「管理」菜单形态长开：内容替换为一行动作图标（复用形变 / 自动收起）。
     * 合法项由窗口从 [manageActionsSource] 读。
     */
    fun showManageMenu(): Boolean

    /** 当前来源 / 条目下允许的管理动作；窗口打开菜单前读一次。 */
    var manageActionsSource: (() -> List<CapsuleMenuAction>)?

    /** 收起；形变播完（或无事可做）时回调 [onHidden]，槽位在那个回调里结账。 */
    fun hideCapsule(onHidden: (() -> Unit)? = null)

    fun updateItems(items: List<BallItem>, index: Int)

    fun setCollapsedBadge(badge: BadgeState?)

    /** 面板打开时压掉胶囊（不摘窗）。 */
    fun setPanelHidden(hidden: Boolean)

    fun setFixedIcon(icon: Any?)

    fun showCopied(itemId: String)

    fun clearCopied()

    /** 换边；false = 形变 / 拖动 / 按压中被拒，调用方稍后重试。 */
    fun swapSide(left: Boolean): Boolean

    /** 自检：服务侧记了展开、画面却停在收起圆 = 「点了不展开」的前兆。 */
    val isExpandingOrOpen: Boolean

    /** 摘窗（不销毁）。 */
    fun detachNow()

    // ---- 设置下发 ----

    fun updateCapsuleSettings(next: FloatBallSettings)

    fun setRowGestures(next: CapsuleRowGestures)

    // ---- 以下不属于槽位状态机，是 Service 的锁屏 / 转屏 / IME / 到达提示路径要经 slot.window 调的 ----

    /** 锁屏 / 息屏：整窗压暗不可点。 */
    fun setHidden(hidden: Boolean)

    /** 转屏重摆；返回是否发生了位置变化。 */
    fun setOrientation(landscape: Boolean): Boolean

    fun updateIme(imeBottomPx: Int)

    /** 展开态锚点重算（转屏 / 拖动后）。 */
    fun updateCapsuleAnchor()

    /** 展开态的屏上锚点；收起态 null。 */
    fun visibleRectOnScreen(): BubbleAnchor?

    /** 到达提示的胶囊层：依赖胶囊的层计划走窗口自己的 Compose 层。 */
    fun playArrivalAlert(plan: AlertLayerPlan, colorSpec: ColorSpec)

    fun isAlertPlaying(): Boolean

    fun cancelArrivalAlert()
}

/**
 * 槽位的计时器。
 *
 * 生产用协程（[CoroutineSlotTimers]），测试用可手动推进的 fake。
 * 把延时收进接口，自动收起 / TTL / 试播清理 / 已复制反馈这些时序才能被确定性验证——
 * 不用把 `kotlinx-coroutines-test` 引进这个模块。
 */
internal interface SlotTimers {
    /** 安排一次延时回调；返回可取消句柄。 */
    fun schedule(delayMs: Long, block: () -> Unit): SlotTimerHandle
}

/** 一次延时回调的句柄。 */
internal fun interface SlotTimerHandle {
    fun cancel()
}

/** 协程实现：挂在宿主给的 scope 上（生产为主线程）。 */
internal class CoroutineSlotTimers(private val scope: CoroutineScope) : SlotTimers {
    override fun schedule(delayMs: Long, block: () -> Unit): SlotTimerHandle {
        val job = scope.launch {
            delay(delayMs)
            block()
        }
        return SlotTimerHandle { job.cancel() }
    }
}
