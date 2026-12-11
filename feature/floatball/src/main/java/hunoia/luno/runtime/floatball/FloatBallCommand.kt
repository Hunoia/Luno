package hunoia.luno.runtime.floatball

import hunoia.luno.core.domain.StoredAction

/**
 * 手势服务向悬浮球下发的进程内同步命令口（同为 `:service` 进程）。
 *
 * 跟手换位必须在动作执行**之前**发生：走 `Events.post` 的话事件会晚于动作到达，
 * 球这时可能已被动作打开的面板/按压态占用，`repositionTo()` 直接失败且不重试，
 * 表现就是「动作触发了但球没换边」。触钮路径改为直接调这里；其他手势仍走事件，
 * 但两边最终都落到同一套「记录目标侧 + 球空闲时重试」逻辑。
 *
 * 一次触点侧别由 [FloatBallService] 扇出给主球与两个内容球，各自按自己的
 * 跟手开关独立处理 —— 只分发主球会让胶囊永远换不过去。
 *
 * 由 [FloatBallService] 在 `onCreate` 注入、`onDestroy` 清空；球未运行时为 null。
 */
object FloatBallCommand {
    /**
     * 触点落在 [leftSide] 侧：请求三球各自换到该侧。
     *
     * 返回值只表示是否有球接收了这次请求（任一球跟手开启且已排上/已开始换位）；
     * 动作照常执行，不受返回值影响。`false` = 三球都没接（跟手全关 / 全不可见）或命令未注册。
     */
    var requestFollowHandSwap: ((leftSide: Boolean) -> Boolean)? = null

    /**
     * 动作执行成功后的附加动效（动作动效）：按 `typeId` / 动作库 `entryId` 查预设绑定并由
     * 悬浮球服务播一次。未开总开关 / 未绑定 / 预设缺失 / 服务未运行时调用方静默跳过，
     * 不影响动作本身的成功语义。
     */
    var playActionAlert: ((typeId: String?, entryId: String?) -> Unit)? = null

    /**
     * 锁屏前的关闭动画：播完 / 被停 / 播不出都会回调一次。
     * 服务未运行时为 null，调用方直接锁屏（不等待）。
     */
    var playLockMoment: ((onFinished: () -> Unit) -> Unit)? = null

    /** 触钮按下动效：按 [buttonId] 的绑定起播，锚点 = 手指坐标。 */
    var playTouchMoment: ((buttonId: String, x: Float, y: Float) -> Unit)? = null

    /** 按住拖动时更新当前触钮动效的锚点。 */
    var moveTouchMoment: ((x: Float, y: Float) -> Unit)? = null

    /**
     * 界面级临时隐藏悬浮球的 toggle（动作 `internal.hideFloatBall`）：可见 → 记录当前
     * 界面进入隐藏；隐藏中 → 立即恢复。前台离开 / 锁屏的清槽由服务自己随运行态做。
     * 球未运行时为 null，调用方静默跳过（动作照常返回成功）。
     */
    var toggleScreenHide: (() -> Unit)? = null

    /**
     * 弹出一条结果胶囊（显隐场景的胶囊输出）。文案由调用方（`SurfaceHostBridge`）完成
     * `{app}` / `{screen}` 替换；返回是否受理（球未运行时为 false）。
     */
    var showResultCapsule: ((text: String, clickAction: StoredAction?) -> Boolean)? = null
}
