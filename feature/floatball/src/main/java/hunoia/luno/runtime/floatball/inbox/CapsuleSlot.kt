package hunoia.luno.runtime.floatball.inbox

import android.os.SystemClock
import hunoia.luno.action.model.Action
import hunoia.luno.config.model.CapsuleGestureBehavior
import hunoia.luno.config.model.FloatBallDefaults
import hunoia.luno.config.model.VisibilityTargets
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.runtime.floatball.CapsuleRowGestures
import hunoia.luno.runtime.floatball.ResultAction
import hunoia.luno.runtime.floatball.primaryAction
import hunoia.luno.runtime.floatball.suppression.DismissSuppression
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

/**
 * 内容胶囊的槽位：一条收件箱队列 + 它在屏上的展示状态。
 *
 * 队列的纯逻辑（TTL / 容量 / 当前项）在 [BallInboxReducer]，滑掉抑制在 [DismissSuppression]；
 * 这里只做**编排**：调 reducer、按结果驱动窗口、排计时、维护「展开 / 收起 / 摘窗」状态机。
 * 窗口与宿主都走接口注入，整个状态机可以在 JVM 里脱离 Service 与窗口实体测试。
 *
 * 通知球与结果球各一个槽位，差别只在 [source] 对应的设置与图标策略。
 */
internal class CapsuleSlot(
    val source: BallSource,
    internal val host: CapsuleSlotHost,
    val window: CapsuleWindow,
    internal val timers: SlotTimers,
    internal val clock: () -> Long = SystemClock::elapsedRealtime,
    /** 收起球被拖到新位置（宿主持久化）。 */
    onDragFinished: (Float, Float) -> Unit = { _, _ -> },
    /** 胶囊被内容拉起 / 已显示时再次到达（宿主播到达提示）。 */
    onArrivalShown: (source: BallSource, wasShowing: Boolean) -> Unit = { _, _ -> },
    /** 点击通知行（宿主打开通知）。 */
    onOpenNotification: (NotificationItem) -> Unit = {},
    /** 点击结果行动作（宿主执行 COPY / OPEN 等）。 */
    onResultAction: (itemId: String, action: ResultAction) -> Unit = { _, _ -> },
    /** 点击场景胶囊行：宿主把配置动作提交统一执行口。 */
    onRunCapsuleAction: (itemId: String, action: StoredAction) -> Unit = { _, _ -> },
    /** 收起球管理菜单（宿主执行屏蔽 / 打开设置等；清空 / 忽略在槽位内就地结账）。 */
    onMenuAction: (action: CapsuleMenuAction, item: BallItem?) -> Unit = { _, _ -> },
    /** 通知行菜单里的系统动作 / 直接回复（宿主经前台跳板发送）。 */
    onNotificationAction: (item: NotificationItem, actionIndex: Int, reply: Boolean) -> Unit = { _, _, _ -> },
) {
    private val onDragFinished = onDragFinished
    private val onArrivalShown = onArrivalShown
    private val onOpenNotification = onOpenNotification
    private val onResultAction = onResultAction
    private val onRunCapsuleAction = onRunCapsuleAction
    private val onMenuAction = onMenuAction
    private val onNotificationAction = onNotificationAction

    var state = BallInboxState()
        private set

    var config = BallInboxConfig()
        private set

    var showing = false
        private set

    /** 窗口是否挂上了（含收起圆）。 */
    var visible = false
        private set

    /** 面板 / 界面级软隐藏位（[reconcile] 下发）：期间到达只入队、不展开。 */
    private var hostHidden = false

    /**
     * 条件期间显示的收起态胶囊（结果槽专用；独立于收件箱，故不参与 TTL / 自动收起）。
     *
     * [activeSceneCapsules] = 当前应显示的集合；[dismissedSceneCapsules] = 本次条件期内
     * 被用户手动关掉的场景 id（离开该场景时清除，于是"下次进入再显示"）。
     */
    private var activeSceneCapsules: List<SceneCapsuleSpec> = emptyList()
    private val dismissedSceneCapsules = mutableSetOf<String>()

    /** 仍在显示范围内的场景胶囊（排除已手动关闭的）。 */
    private val visibleSceneCapsules: List<SceneCapsuleSpec>
        get() = activeSceneCapsules.filter { it.profileId !in dismissedSceneCapsules }

    private var bubblePressed = false
    private var autoHideHandle: SlotTimerHandle? = null
    private var ttlHandle: SlotTimerHandle? = null

    /** 跟手换边的短重试（形变 / 拖动期间被拒时用）。 */
    var followHandJob: Job? = null

    /** 通知的 300ms settle 任务（规则结果不走 settle）：有界队列，满则立即结算。 */
    private val settleQueue = SettleQueue(host::launch)

    fun scheduleSettle(key: String, delayMs: Long, block: suspend () -> Unit): Boolean = settleQueue.schedule(key, delayMs, block)

    /** 取消某个 key 的 settle（系统移除通知时用）。 */
    fun cancelSettle(key: String) = settleQueue.cancel(key)

    /** 槽位这一侧的读数：本槽位对应的设置项。宿主在设置变化时 [applySettings]。 */
    private var env = CapsuleSlotEnv.disabled(source)

    /** 通知滑掉后的同应用（包名）重弹抑制（仅通知）：窗口与开关都来自用户设置。 */
    val notificationSuppression = DismissSuppression(
        nowMs = SystemClock::uptimeMillis,
        windowMs = {
            env.dismissSuppressMs.coerceIn(
                FloatBallDefaults.CapsuleDismissSuppressMsMin,
                FloatBallDefaults.CapsuleDismissSuppressMsMax,
            )
        },
        enabled = { env.dismissSuppressEnabled },
    )

    /** 结果项滑掉后的同源重弹抑制（仅结果项）：固定窗口。 */
    val resultSuppression = DismissSuppression(
        nowMs = SystemClock::elapsedRealtime,
        windowMs = { ResultDismissSuppressMs },
    )

    /** 规则捕获的值锁屏期间攒「解锁后补播」；宿主读写。 */
    var pendingSensitivePop = false

    /** 跟手换边：球未显示/胶囊展开时的待处理侧别与重试任务。 */
    var pendingFollowHandSide: Boolean? = null
    var followHandRetryJob: Job? = null

    /** 通知球当前显示的应用图标包名；null = 铃铛。 */
    var notificationIconPackage: String? = null
    var notificationIconSizePx = 0
    var notificationIconJob: Job? = null

    /** 有胶囊档结果且没被显隐场景藏起来时就该在；没有开关——结果胶囊是规则结果的呈现面。 */
    val enabled: Boolean get() = env.enabled

    val visibilityTarget: String
        get() = when (source) {
            BallSource.NOTIFICATION -> VisibilityTargets.NOTIFICATION_CAPSULE
            BallSource.RESULT -> VisibilityTargets.RESULT_CAPSULE
        }

    val allowed: Boolean
        get() = enabled &&
            host.transientOverlayAllowed() &&
            !host.isSoftHidden() &&
            host.sceneAllows(visibilityTarget)

    /**
     * 条件胶囊的放行位：**不看** `sceneAllows(RESULT_CAPSULE)`。
     *
     * 条件胶囊是场景自己的显式输出，一条「在 X 隐藏触钮」的 `visible=false` 场景（mode ALL）
     * 会同时把结果胶囊目标算成隐藏，从而把这条胶囊一并吃掉。它是指示器不是收件箱结果，
     * 所以这里只保留通用的临时让位门控（面板 / 软隐藏 / 前台），不受显隐求值影响。
     */
    private val sceneCapsuleAllowed: Boolean
        get() = enabled && host.transientOverlayAllowed() && !host.isSoftHidden()

    /**
     * 接线窗口回调。窗口由宿主构造后传入（它是 Android 实体），
     * 回调只回到本槽位与宿主——槽位不认识 Service。
     */
    fun wire() {
        // 两颗胶囊同构：多行栈；行数与手势行为按各自设置注入（见 [updateWindowSettings]）。
        window.visibleRowsSource = { env.visibleRows }
        window.manageActionsSource = { manageActions() }
        window.onBodyTapped = { id -> onCapsuleTapped(id) }
        // 收起圆点按：默认长开。**不读 showing**：服务侧记账一旦与画面不同步，
        // 这个门禁就把圆钉死在收起态（“点了不展开”）。showCurrent 本身幂等。
        // 只有【仅条件胶囊】时改为直接执行配置动作（不展开）。
        window.onExpandRequested = { onCollapsedTapRequested() }
        window.onCollapsedLongPress = { onBallLongPressed() }
        window.onResultAction = { id, action -> onResultAction(id, action) }
        window.onManageAction = { action ->
            when (action) {
                CapsuleMenuAction.CLEAR_QUEUE -> clear()
                CapsuleMenuAction.IGNORE_CURRENT -> state.current?.let { onSwipedAway(it.id) }
                else -> onMenuAction(action, state.current)
            }
        }
        window.onNotificationAction = { id, index, reply ->
            val item = state.items.firstOrNull { it.id == id } as? NotificationItem
            if (item != null) onNotificationAction(item, index, reply)
        }
        window.onCollapsed = {
            hideCapsule()
            refreshBadge()
        }
        window.onSwipedAway = { id -> onSwipedAway(id) }
        window.onDragFinished = { x, y -> onDragFinished(x, y) }
        window.onPressStateChanged = { pressed ->
            bubblePressed = pressed
            if (pressed) {
                autoHideHandle?.cancel()
                autoHideHandle = null
            } else if (showing) {
                scheduleAutoHide()
            }
        }
        window.onReady = {
            if (showing) refreshBadge()
        }
        window.onUnavailable = {
            if (showing) {
                LunoLog.w(LOG_TAG, "capsule compose unavailable, collapsing to ball")
                hideCapsule()
            }
        }
        // 接线完成即下发一次当前读数：不依赖「首份快照一定不同于 disabled」这一隐含前提。
        updateWindowSettings()
    }

    /** 宿主在设置变化时下发一份新的读数快照，并同步下发窗口设置。 */
    fun applySettings(next: CapsuleSlotEnv) {
        if (next == env) return
        env = next
        updateWindowSettings()
    }

    /** 把本槽位的设置下发到窗口（行色 / 行数 / 行手势 / 行高）。 */
    fun updateWindowSettings() {
        // 胶囊只吃**自己**的设置（行色 / 行数 / 手势）：尺寸、落点、静置、键盘让位
        // 都是它自己的几何常量，与悬浮球的设置无关。
        window.updateCapsuleSettings(env.windowSettings)
        // 行手势：读归一化后的行为（非法组合已在设置层收口为出厂默认）。
        window.setRowGestures(
            CapsuleRowGestures(
                longPress = env.rowLongPress,
                swipeAway = env.rowSwipeAway,
                swipeToward = env.rowSwipeToward,
            ),
        )
        val rowHeight = host.dp2px(env.capsuleRowHeightDp.toFloat())
        if (source == BallSource.NOTIFICATION && rowHeight != notificationIconSizePx) {
            notificationIconSizePx = rowHeight
            refreshNotificationIcon(force = true)
        }
    }

    fun applyConfig(next: BallInboxConfig) {
        if (next == config) return
        config = next
        val trimmed = BallInboxReducer.reduce(
            state,
            BallInboxAction.Trim,
            clock(),
            config,
        )
        if (trimmed.changed) state = trimmed.state
        scheduleTtl()
        refreshBadge()
    }

    /** 通知球图标跟队列最新一条走；[force] 用于球大小变化后按新尺寸重取。 */
    fun refreshNotificationIcon(force: Boolean = false) {
        if (source != BallSource.NOTIFICATION) return
        val pkg = (state.items.firstOrNull() as? NotificationItem)?.packageName
        if (!force && pkg == notificationIconPackage && notificationIconJob?.isActive != true) {
            return
        }
        notificationIconPackage = pkg
        notificationIconJob?.cancel()
        notificationIconJob = null
        if (pkg == null) {
            window.setFixedIcon(host.bellIcon)
            return
        }
        val sizePx = notificationIconSizePx.takeIf { it > 0 }
            ?: host.dp2px(env.sizeDp)
        notificationIconJob = host.loadIcon(pkg, sizePx) { bitmap ->
            if (notificationIconPackage == pkg) {
                window.setFixedIcon(bitmap ?: host.bellIcon)
            }
        }
    }

    // ---- 跟手换边（每个内容球独立） ----
    // 与主球的跟手换位同构，但门禁是胶囊自己的：
    // - 关闭跟手 / 不在屏上 → 不搬；
    // - 正在拖动 / 按压 / 形变中 → 拒绝，由调用方下一次再试（[CapsuleWindow.swapSide]）；
    // - 已经在那一侧 → 直接算成功。

    /** 请求把收起圆换到 [leftSide] 侧。返回是否接收（跟手关闭 = false）。 */
    fun requestFollowHandSwap(leftSide: Boolean): Boolean {
        if (!env.followHandEnabled) return false
        // 形变 / 拖动 / 按压期间换边会把基准搬离屏缘：短重试几次，不把请求吞掉。
        followHandJob?.cancel()
        followHandJob = host.launch {
            repeat(FollowHandRetryMax) {
                if (window.swapSide(leftSide)) return@launch
                delay(FollowHandRetryMs)
            }
        }
        return true
    }

    /**
     * 批量入队：按传入顺序倒序逐个 reduce，保证第 1 条在最上面。
     * 只在最后 show 一次，避免中间项闪一下。
     */
    fun enqueueAll(items: List<BallItem>, makeCurrent: Boolean) {
        if (items.isEmpty()) return
        val wasShowing = showing
        for (index in items.indices.reversed()) {
            enqueue(items[index], makeCurrent = makeCurrent && index == 0, show = false)
        }
        showIfNeeded()
        onArrivalShown(source, wasShowing)
    }

    /** 当前收件箱里是否已经有这一屏的情景结果项、是否已有内置链接项、已用掉哪些规则链接：
     *  见 BallItem.kt 的 hasSceneItems / hasBuiltInSceneLink / usedSceneRuleUrls。 */

    /**
     * 原位替换这一屏的内置链接项（链接补充专用）。
     *
     * 不动其余项、不动队列顺序；被替换的正好是当前项时，`currentId` 跟着换成新的 id。
     * 返回 false = 这一屏没有链接项，交给完整路径处理。
     */
    fun replaceSceneLink(scanKey: String, item: ResultItem): Boolean {
        val index = builtInSceneLinkIndex(state.items, scanKey)
        if (index < 0) return false
        val old = state.items[index] as ResultItem
        val replacement = item.copy(pinned = old.pinned)
        val items = state.items.toMutableList().also { it[index] = replacement }
        state = state.copy(
            items = items,
            currentId = if (state.currentId == old.id) replacement.id else state.currentId,
        )
        if (showing) window.updateItems(state.items, state.currentIndex)
        return true
    }

    /**
     * 情景识别的整批替换：先丢掉别的界面留下的情景项，再入队这一屏的。
     *
     * [scanKey] 是本次扫描的界面指纹 —— 同屏重复推送时自己的项被保留（合并到队首），
     * 不会闪一下；[scanKey] 为 null = 该功能刚关闭，清空全部情景项。
     * 剪贴板 / 通知来源的项不受影响。
     */
    fun replaceScene(scanKey: String?, items: List<BallItem>, makeCurrent: Boolean) {
        val dropped = BallInboxReducer.reduce(
            state,
            BallInboxAction.DropScene(scanKey),
            clock(),
            config,
        )
        state = dropped.state
        if (items.isNotEmpty()) {
            enqueueAll(items, makeCurrent = makeCurrent)
        } else {
            when {
                state.items.isEmpty() -> {
                    hideCapsule()
                    host.refreshWindows()
                }

                showing -> showCurrent()

                else -> refreshBadge()
            }
            scheduleTtl()
        }
    }

    fun enqueue(
        item: BallItem,
        makeCurrent: Boolean,
        show: Boolean = true,
    ): BallInboxChange {
        val now = clock()
        val change = BallInboxReducer.reduce(
            state,
            BallInboxAction.Add(item, makeCurrent),
            now,
            config,
        )
        state = change.state
        if (change.duplicate) {
            refreshBadge()
            scheduleTtl()
            if (showing && state.currentId == item.id && !bubblePressed) scheduleAutoHide()
            if (showing) window.updateItems(state.items, state.currentIndex)
            return change
        }
        if (change.added == null) {
            refreshBadge()
            scheduleTtl()
            return change
        }
        // 规则捕获的值（非链接）锁屏时不自动弹，解锁后补播。
        if (item is ResultItem && item.fromCapture && host.isScreenLocked()) {
            pendingSensitivePop = true
        }
        if (!allowed) {
            if (showing) window.updateItems(state.items, state.currentIndex)
            refreshBadge()
            scheduleTtl()
            return change
        }
        if (show) {
            val wasShowing = showing
            showIfNeeded()
            onArrivalShown(source, wasShowing)
        }
        return change
    }

    /** 有内容且允许展示时保证处于展示态；软隐藏 / 锁屏期间到达只入队 + 刷徽标，不展开。 */
    internal fun showIfNeeded() {
        if (state.current == null || !allowed) return
        if (hostHidden || host.isScreenLocked()) return refreshBadge()
        showCurrent()
    }

    fun showCurrent() {
        val item = state.current
        LunoLog.d(
            LOG_TAG,
            "PROBE slot=$source showCurrent item=${item?.id} visible=$visible showing=$showing",
        )
        if (item == null || !allowed) {
            hideCapsule()
            refreshBadge()
            return
        }
        detachAfterCollapse = false
        if (!window.showCapsule(
                items = state.items,
                index = state.currentIndex.coerceAtLeast(0),
            )
        ) {
            showing = false
            refreshBadge()
            return
        }
        showing = true
        visible = true
        // 有浮层上屏了：键盘让位观察器可能因为“屏幕上什么都没有”一直没启动（只开胶囊、关球）。
        host.ensureImeObserver()
        // 自检：服务侧记了 showing，画面却没在展开（停在收起圆）= “点了不展开”的前兆。
        if (!window.isExpandingOrOpen) {
            LunoLog.w(LOG_TAG, "PROBE slot=$source show did not expand item=${item.id}")
        }
        refreshBadge()
        scheduleAutoHide()
        scheduleTtl()
    }

    /** 收起后的摘窗意图：功能关闭 / 场景不允许时才置位，由收起完成回调整体执行。 */
    var detachAfterCollapse = false

    /**
     * 把窗口 / 胶囊对齐到「现在该是什么样」。
     *
     * 判断顺序固定：临时让位（面板 / 界面级隐藏 / 锁屏）→ 窗口该不该在（开关 / 权限 / 场景）→
     * 是不是该展开（有内容）。临时让位必须在前（allowed 把面板 / 锁屏也算不允许）。
     */
    fun reconcile(globalHidden: Boolean) {
        hostHidden = globalHidden
        // 面板 / 界面级隐藏 / 锁屏是**临时让位**：必须先于 allowed 判定处理——allowed 把面板 / 锁屏
        // 也算「不允许」（transientOverlayAllowed），先判会直接摘窗，关面板后 showCurrent 又把新窗展开。
        if (globalHidden || host.isScreenLocked()) {
            detachAfterCollapse = false
            hideCapsule()
            if (globalHidden) window.setPanelHidden(true)
            return
        }
        detachAfterCollapse = false
        window.setPanelHidden(false)
        val hasNormal = state.items.isNotEmpty()
        // 只有条件胶囊、没有普通结果：占位成收起圆（不展开）。放行位不受场景显隐影响，
        // 所以要在通用 `allowed` 判定之前处理——否则「在 X 隐藏触钮」的场景会把自家胶囊吃掉。
        if (!hasNormal && visibleSceneCapsules.isNotEmpty()) {
            if (sceneCapsuleAllowed) {
                showSceneCapsuleCollapsed()
            } else {
                detachAfterCollapse = true
                hideCapsule()
            }
            return
        }
        if (!allowed) {
            // 窗口不该在：先收起，形变播完再摘窗（立即 detach 会把收起动画掐掉）。
            detachAfterCollapse = true
            hideCapsule()
            return
        }
        if (!visible) {
            // 没有窗口：有内容就让 showCapsule 建窗并展开，没内容就什么都不做。
            if (hasNormal) showCurrent()
            return
        }
        // 内容空了：**没有球可留**。先播收起形变，形变播完再摘窗——常显一颗铃铛球
        // 是上一版读错了「自动收起只是切回球态」（那句话说的是队列还有内容、被自动收起）。
        if (!hasNormal) {
            detachAfterCollapse = true
            hideCapsule()
        } else {
            refreshBadge()
        }
    }

    /**
     * 条件胶囊的展示：只在没有普通结果时占位成一个收起圆（不展开）。
     *
     * 用「建窗后立刻收起」而不是新增窗口 API：showCapsule 从相位 0 起手，紧接着
     * hideCapsule 的目标也是 0，形变是 0→0 的瞬时结账，不会先长开再收。收起态不渲染行，
     * 所以那条占位项不会露出任何内容。
     */
    private fun showSceneCapsuleCollapsed() {
        detachAfterCollapse = false
        if (showing) {
            // 普通结果刚清空：先把展开态收回去，下一次刷新停在收起圆。
            hideCapsule()
            return
        }
        if (!visible) {
            if (!window.showCapsule(listOf(sceneIndicatorItem), 0)) {
                visible = false
                refreshBadge()
                return
            }
            window.hideCapsule()
            visible = true
            host.ensureImeObserver()
        }
        refreshBadge()
    }

    /** 收起圆点按：仅条件胶囊时直接执行动作；否则保持原「点一下长开」。 */
    private fun onCollapsedTapRequested() {
        if (state.items.isEmpty() && visibleSceneCapsules.isNotEmpty()) {
            visibleSceneCapsules.firstOrNull { it.clickAction != null }
                ?.clickAction
                ?.let(host::runSceneCapsuleAction)
            return
        }
        showCurrent()
    }

    /**
     * 下发当前条件应显示的胶囊集合（服务在每次窗口刷新前调用）。
     *
     * 条件集合变化时：离开的场景清掉「本次已手动关闭」标记，下次再进入重新出现；
     * 仍在集合里的保持关闭状态（"下次进入再显示"）。
     */
    fun syncSceneCapsules(next: List<SceneCapsuleSpec>) {
        if (next == activeSceneCapsules) return
        dismissedSceneCapsules.retainAll(next.mapTo(HashSet()) { it.profileId })
        activeSceneCapsules = next
        refreshBadge()
    }

    /** 手动关掉当前条件胶囊（清空 / 拖删）：本次条件期内不再显示，离开该场景后恢复。 */
    private fun dismissVisibleSceneCapsules() {
        dismissedSceneCapsules += visibleSceneCapsules.map { it.profileId }
    }

    /** 收起收尾重入闩：prune() 在队列清空时会再调 hideCapsule()，没有它就会自递归。 */
    private var settlingCollapse = false

    fun hideCapsule() {
        autoHideHandle?.cancel()
        autoHideHandle = null
        LunoLog.d(LOG_TAG, "PROBE slot=$source hideCapsule showing=$showing visible=$visible")
        if (!showing) {
            // 已是球态：窗口.hideCapsule 无事可做，直接结账（摘窗意图也在这里兑现）。
            onCapsuleCollapsed()
            return
        }
        showing = false
        window.hideCapsule { onCapsuleCollapsed() }
    }

    /**
     * 收起收尾（形变播完 / 本就不在胶囊态）：把胶囊态的守卫一次结清。
     *
     * 这里以前是回调里的五条语句：漏一条就停在「半个球态」——球不能拖、不贴边、
     * 徽标不回来，点一下（重新走一遍 push）才好。所以只留这一个出口，并且
     * **不再从这里调 refreshWindows**：它会反过来再调 reconcile/hideCapsule，无限递归。
     */
    private fun onCapsuleCollapsed() {
        if (settlingCollapse) return
        settlingCollapse = true
        try {
            // 胶囊收起后清掉已过期项：验证码过期即失，不留在圆面角标里。
            prune()
            refreshBadge()
            if (detachAfterCollapse) {
                detachAfterCollapse = false
                detachWindows()
                return
            }
        } finally {
            settlingCollapse = false
        }
    }

    /**
     * 徽标：**始终下发**，由窗口自己决定看不看得到。
     *
     * 以前按 `showing` 屏蔽，一旦服务侧与画面不同步（服务以为展开、实际停在收起圆），
     * 圆就既不能展开也看不到未读数。现在收起圆只在相位 0 可见，展开态它自己就隐了。
     */
    fun refreshBadge() {
        val badge = when {
            state.items.isNotEmpty() -> state.badge.takeIf { it.visible }
            visibleSceneCapsules.isNotEmpty() -> BadgeState(unpinnedCount = visibleSceneCapsules.size, pinnedCount = 0)
            else -> null
        }
        window.setCollapsedBadge(badge)
        // 通知球球面跟队列最新一条：所有队列变更最终都会走到这里。
        refreshNotificationIcon()
    }

    fun scheduleAutoHide() {
        autoHideHandle?.cancel()
        // 条件胶囊是常驻指示，不参与自动收起（收起 = 它本来就该有的形态，没必要再排一次）。
        if (state.items.isEmpty()) return
        autoHideHandle = timers.schedule(
            env.autoHideMs.coerceIn(
                FloatBallDefaults.CapsuleAutoHideMsMin,
                FloatBallDefaults.CapsuleAutoHideMsMax,
            ),
        ) { hideCapsule() }
    }

    fun scheduleTtl() {
        ttlHandle?.cancel()
        ttlHandle = null
        val keepId = if (showing) state.currentId else null
        val next = state.nextExpiryAt(clock(), config, keepId) ?: return
        ttlHandle = timers.schedule((next - clock()).coerceAtLeast(0)) { prune() }
    }

    private fun prune() {
        val keepId = if (showing) state.currentId else null
        val change = BallInboxReducer.reduce(
            state,
            BallInboxAction.Prune(keepId),
            clock(),
            config,
        )
        state = change.state
        if (change.isEmpty) {
            hideCapsule()
            host.refreshWindows()
            return
        }
        if (change.currentChanged && showing) {
            showCurrent()
        } else {
            refreshBadge()
        }
        scheduleTtl()
    }

    fun clear() {
        val hasInbox = state.items.isNotEmpty()
        val hasScene = visibleSceneCapsules.isNotEmpty()
        if (!hasInbox && !hasScene) return
        if (hasInbox) {
            state = BallInboxReducer.reduce(
                state,
                BallInboxAction.ClearSource(source),
                clock(),
                config,
            ).state
        }
        if (hasScene) dismissVisibleSceneCapsules()
        hideCapsule()
        refreshBadge()
        host.refreshWindows()
    }

    fun removeById(id: String) {
        if (state.items.none { it.id == id }) return
        val change = BallInboxReducer.reduce(
            state,
            BallInboxAction.Remove(id),
            clock(),
            config,
        )
        state = change.state
        refreshBadge()
        if (state.items.isEmpty()) host.refreshWindows()
        scheduleTtl()
        when {
            state.items.isEmpty() -> hideCapsule()

            // 通知是滚动栈：系统侧移除一条时保留滚动位置，别把正在看的列表拉回顶部。
            showing && source == BallSource.NOTIFICATION ->
                window.updateItems(state.items, state.currentIndex)

            showing -> showCurrent()
        }
    }

    /**
     * 移除一行（长按忽略 / 滑掉 / 动作执行成功）：多行栈删行不收起、不跳回顶部，
     * 保留其余行的阅读位置；删到空则收起并刷新可见性。
     */
    fun removeRow(id: String) {
        val change = BallInboxReducer.reduce(
            state,
            BallInboxAction.Remove(id),
            clock(),
            config,
        )
        state = change.state
        if (showing && state.items.isNotEmpty()) {
            window.updateItems(state.items, state.currentIndex)
        }
        when {
            state.items.isEmpty() -> {
                hideCapsule()
                host.refreshWindows()
            }

            else -> refreshBadge()
        }
        scheduleTtl()
    }

    fun onCapsuleTapped(id: String) {
        // 只认仍在队列里的行；拿不到（刚被移除 / 过期）就什么都不做，不回退到当前项——
        // 否则会打开另一条通知。
        val item = state.items.firstOrNull { it.id == id } ?: return
        when (item) {
            is NotificationItem -> onOpenNotification(item)

            is ResultItem -> when {
                item.clickAction != null -> onRunCapsuleAction(item.id, item.clickAction)
                item.ruleId == Action.ShowResultCapsule.TYPE_ID -> hideCapsule()
                else -> onResultAction(item.id, item.primaryAction())
            }
        }
    }

    /**
     * 收起圆长按（可配，默认无行为）：清空队列 / 打开管理菜单。
     * 触觉反馈由 [CapsuleWindow] 的长按接线统一给出（与主球同档）。
     */
    fun onBallLongPressed() {
        when (env.ballLongPressBehavior) {
            CapsuleGestureBehavior.CLEAR_QUEUE -> clear()
            CapsuleGestureBehavior.MANAGE -> showManageMenu()
            else -> Unit
        }
    }

    /** 当前来源 / 条目下允许的管理动作。没有内容时不给菜单（收起球本就不存在）。 */
    fun manageActions(): List<CapsuleMenuAction> {
        val item = state.current ?: return emptyList()
        val actions = mutableListOf(CapsuleMenuAction.CLEAR_QUEUE, CapsuleMenuAction.IGNORE_CURRENT)
        if (item is NotificationItem) {
            actions += CapsuleMenuAction.BLOCK_APP
            actions += CapsuleMenuAction.APP_NOTIFICATION_SETTINGS
        } else {
            actions += CapsuleMenuAction.OPEN_SETTINGS
        }
        return actions
    }

    /** 以管理菜单形态长开（收起球长按 MANAGE）。 */
    private fun showManageMenu() {
        if (state.current == null || !allowed) return
        detachAfterCollapse = false
        if (!window.showManageMenu()) {
            showing = false
            refreshBadge()
            return
        }
        showing = true
        visible = true
        host.ensureImeObserver()
        scheduleAutoHide()
        scheduleTtl()
    }

    /** 屏蔽 / 黑名单后把该应用在队列里的通知全部移除（一次 reducer / 一次窗口刷新）。 */
    fun removeNotificationsOfPackage(packageName: String) {
        val ids = state.items
            .filterIsInstance<NotificationItem>()
            .filter { it.packageName == packageName }
            .mapTo(HashSet()) { it.id }
        if (ids.isEmpty()) return
        val change = BallInboxReducer.reduce(
            state,
            BallInboxAction.RemoveAll(ids),
            clock(),
            config,
        )
        state = change.state
        if (showing && state.items.isNotEmpty()) {
            window.updateItems(state.items, state.currentIndex)
        }
        when {
            state.items.isEmpty() -> {
                hideCapsule()
                host.refreshWindows()
            }

            else -> refreshBadge()
        }
        scheduleTtl()
    }

    fun onSwipedAway(id: String) {
        // 堆叠模式下横滑的是「按下那一行」，不是队列当前项。
        val item = state.items.firstOrNull { it.id == id } ?: state.current ?: return
        if (item.pinned) {
            hideCapsule()
            refreshBadge()
            return
        }
        when (item) {
            is NotificationItem -> {
                // 已「只显示胶囊」藏起的通知，滑掉时 key 早已离集合；再摘一次防竞态。
                host.forgetCapsuleHidden(item.notificationKey)
                // 尽力撤销系统通知（监听断开 / 已被隐藏 / 不可清除时失败）。
                // **抑制与删行不依赖它**：撤销失败也要记账，否则同应用下次通知照样重弹。
                if (!host.cancelPosted(item.notificationKey)) {
                    LunoLog.w(LOG_TAG, "capsule cancel failed (kept suppressed) pkg=${item.packageName}")
                }
                // 同应用（包名）级抑制：滑掉一条后，该应用在窗口内的任何通知都不再重弹。
                notificationSuppression.markDismissed(item.packageName)
            }

            is ResultItem -> resultSuppression.markDismissed(item.sourceKey)
        }
        removeRow(item.id)
    }

    fun onCopied(item: ResultItem) {
        if (state.items.none { it.id == item.id }) return
        window.showCopied(item.id)
        timers.schedule(CopiedFeedbackMs) {
            if (item.fromCapture) {
                if (state.currentId == item.id) {
                    removeRow(item.id)
                } else if (state.items.any { it.id == item.id }) {
                    window.clearCopied()
                }
            } else if (state.items.any { it.id == item.id }) {
                window.clearCopied()
            }
        }
    }

    fun applyTarget(itemId: String, packageName: String?, label: String?) {
        val index = state.items.indexOfFirst { it.id == itemId }
        if (index < 0) return
        val item = state.items[index] as? ResultItem ?: return
        if (item.targetPackage == packageName && item.targetLabel == label) return
        val updated = item.copy(targetPackage = packageName, targetLabel = label)
        val items = state.items.toMutableList().also { it[index] = updated }
        state = state.copy(items = items)
        if (showing && state.currentId == itemId) {
            window.updateItems(state.items, state.currentIndex)
        }
    }

    /** 锁屏期间是否还有未过期的捕获值项：解锁后据此补播。 */
    fun hasUnexpiredSensitive(): Boolean {
        val now = clock()
        return state.items.any { item ->
            item is ResultItem && item.fromCapture &&
                (now - item.receivedAtElapsedMs) in 0 until item.effectiveTtlMs(config)
        }
    }

    fun consumePendingSensitivePop(): Boolean {
        if (!pendingSensitivePop) return false
        pendingSensitivePop = false
        val now = clock()
        val target = state.items.firstOrNull { item ->
            item is ResultItem && item.fromCapture &&
                (now - item.receivedAtElapsedMs) in 0 until item.effectiveTtlMs(config)
        } ?: return false
        if (target.id != state.currentId) {
            state = BallInboxReducer.reduce(
                state,
                BallInboxAction.Select(target.id),
                now,
                config,
            ).state
        }
        return true
    }

    /** 该来源的抑制表是否压住这个 key；窗口、时钟与开关都注入在 [DismissSuppression] 里。 */
    fun isDismissed(key: String?): Boolean = when (source) {
        BallSource.RESULT -> resultSuppression.isSuppressed(key)
        BallSource.NOTIFICATION -> notificationSuppression.isSuppressed(key)
    }

    fun destroy() {
        autoHideHandle?.cancel()
        ttlHandle?.cancel()
        settleQueue.clear()
        window.detachNow()
    }

    /** 长期摘窗（Surface 长态隐藏等）：合并窗口全摘，队列保留。 */
    fun detachWindows() {
        showing = false
        visible = false
        detachAfterCollapse = false
        autoHideHandle?.cancel()
        autoHideHandle = null
        window.detachNow()
    }
}

/**
 * 一条「条件期间显示」的收起态胶囊（文案已渲染）。
 *
 * 不进收件箱：只是收起圆的内容来源，因此不参与 TTL / 容量 / 自动收起。
 */
internal data class SceneCapsuleSpec(
    val profileId: String,
    val text: String,
    val clickAction: StoredAction?,
)

/**
 * 收起圆的占位项：满足 `showCapsule` 的非空要求，收起态不渲染行，故不会露出内容。
 * 稳定 id 避免每次刷新触发窗口内容替换。复用 [ResultItem] 以不进任何 `when (BallItem)`
 * 的分支（条件胶囊不是收件箱条目，永远不会以行出现）。
 */
private val sceneIndicatorItem = ResultItem(
    sourceKey = "scene-capsule-indicator",
    title = "",
    text = "",
    receivedAtElapsedMs = 0L,
    ruleId = Action.ShowResultCapsule.TYPE_ID,
)
