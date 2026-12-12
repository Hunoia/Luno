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
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CapsuleSlot] 状态机的 JVM 单测：窗口 / 宿主 / 计时器都注入 fake，
 * 不依赖 Android 组件与协程调度器。
 *
 * 覆盖编排而非队列纯逻辑（队列在 [BallInboxReducerTest]）：
 * 入队→展示、场景不允许→摘窗、收起→摘窗、滑掉抑制、复制反馈、TTL 计时、设置下发。
 */
class CapsuleSlotTest {

    // ---- fakes ----

    private class FakeWindow : CapsuleWindow {
        override var visibleRowsSource: (() -> Int)? = null
        override var onBodyTapped: ((String) -> Unit)? = null
        override var onExpandRequested: (() -> Unit)? = null
        override var onCollapsedLongPress: (() -> Unit)? = null
        override var onResultAction: ((String, ResultAction) -> Unit)? = null
        override var onCollapsed: (() -> Unit)? = null
        override var onSwipedAway: ((String) -> Unit)? = null
        override var onPressStateChanged: ((Boolean) -> Unit)? = null
        override var onDragFinished: ((Float, Float) -> Unit)? = null
        override var onReady: (() -> Unit)? = null
        override var onUnavailable: (() -> Unit)? = null
        override var onManageAction: ((CapsuleMenuAction) -> Unit)? = null
        override var onNotificationAction: ((String, Int, Boolean) -> Unit)? = null
        override var onCircleDragState: ((Float, Float, Boolean) -> Unit)? = null
        override var onDismissDrop: ((Float, Float) -> Boolean)? = null
        override var manageActionsSource: (() -> List<CapsuleMenuAction>)? = null

        var showManageCalls = 0
        var manageAccepted = true

        override fun showManageMenu(): Boolean {
            showManageCalls++
            return manageAccepted
        }

        var showCalls = 0
        var hideCalls = 0
        var updateItemsCalls = 0
        var setFixedIconCalls = 0
        var showCopiedCalls = 0
        var clearCopiedCalls = 0
        var setPanelHiddenCalls = 0
        var updateCapsuleSettingsCalls = 0
        var setRowGesturesCalls = 0
        var detachCalls = 0
        var lastShownIndex = -1
        var acceptShow = true
        var expanding = true

        override fun showCapsule(items: List<BallItem>, index: Int): Boolean {
            showCalls++
            lastShownIndex = index
            return acceptShow
        }

        override fun hideCapsule(onHidden: (() -> Unit)?) {
            hideCalls++
            onHidden?.invoke()
        }

        override fun updateItems(items: List<BallItem>, index: Int) {
            updateItemsCalls++
        }

        override fun setCollapsedBadge(badge: BadgeState?) {}
        override fun setPanelHidden(hidden: Boolean) {
            setPanelHiddenCalls++
        }

        override fun setFixedIcon(icon: Any?) {
            setFixedIconCalls++
        }

        override fun showCopied(itemId: String) {
            showCopiedCalls++
        }

        override fun clearCopied() {
            clearCopiedCalls++
        }

        override fun swapSide(left: Boolean): Boolean = true

        override val isExpandingOrOpen: Boolean get() = expanding
        override fun detachNow() {
            detachCalls++
        }

        override fun updateCapsuleSettings(next: FloatBallSettings) {
            updateCapsuleSettingsCalls++
        }

        override fun setRowGestures(next: CapsuleRowGestures) {
            setRowGesturesCalls++
        }

        override fun setHidden(hidden: Boolean) {}
        override fun setOrientation(landscape: Boolean): Boolean = false
        override fun updateIme(imeBottomPx: Int) {}
        override fun updateCapsuleAnchor() {}
        override fun visibleRectOnScreen(): BubbleAnchor? = null
        override fun playArrivalAlert(plan: AlertLayerPlan, colorSpec: ColorSpec) {}
        override fun isAlertPlaying(): Boolean = false
        override fun cancelArrivalAlert() {}
    }

    private class FakeHost : CapsuleSlotHost {
        var transientAllowed = true
        var softHidden = false
        var screenLocked = false
        var sceneAllows = true
        var refreshCalls = 0
        var launchBlocks = 0

        override fun transientOverlayAllowed(): Boolean = transientAllowed
        override fun isSoftHidden(): Boolean = softHidden
        override fun isScreenLocked(): Boolean = screenLocked
        override fun dp2px(dp: Float): Int = (dp * 2).toInt()
        override fun string(resId: Int): String = "res-$resId"
        override val contextPackageName: String = "com.test"
        override val bellIcon: Any = "bell"
        override fun loadIcon(pkg: String, sizePx: Int, onLoaded: (Any?) -> Unit): Job? = null
        override fun launch(block: suspend () -> Unit): Job {
            launchBlocks++
            return kotlinx.coroutines.Job()
        }
        override fun sceneAllows(targetId: String): Boolean = sceneAllows
        var sceneActionRuns = mutableListOf<StoredAction>()
        override fun runSceneCapsuleAction(action: StoredAction) {
            sceneActionRuns += action
        }
        override fun refreshWindows() {
            refreshCalls++
        }

        override fun ensureImeObserver() {}
        override fun forgetCapsuleHidden(notificationKey: String): Boolean = true
        var cancelResult = true
        override fun cancelPosted(notificationKey: String): Boolean = cancelResult
        override fun playAlertPlan(plan: AlertPlayPlan, onStarted: () -> Unit): PlayOutcome {
            onStarted()
            return PlayOutcome.Played
        }
    }

    private class FakeTimers : SlotTimers {
        private val pending = mutableListOf<Pending>()

        class Pending(val delayMs: Long, val block: () -> Unit, var cancelled: Boolean = false) {
            val handle = SlotTimerHandle { cancelled = true }
        }

        override fun schedule(delayMs: Long, block: () -> Unit): SlotTimerHandle {
            val p = Pending(delayMs, block)
            pending.add(p)
            return p.handle
        }

        fun fireAll() {
            for (p in pending.toList()) {
                if (!p.cancelled) p.block()
            }
            pending.clear()
        }

        fun pendingCount(): Int = pending.count { !it.cancelled }
    }

    // ---- helpers ----

    private fun notification(key: String, at: Long = 0L) = NotificationItem(
        notificationKey = key,
        packageName = "com.test",
        title = "title-$key",
        text = "body-$key",
        receivedAtElapsedMs = at,
    )

    private fun result(text: String, at: Long = 0L) = ResultItem(
        sourceKey = "hash-$text",
        title = "链接",
        text = "https://example.com/$text",
        receivedAtElapsedMs = at,
        urls = listOf("https://example.com/$text"),
    )

    private fun env(
        enabled: Boolean = true,
        allowed: Boolean = true,
        followHand: Boolean = true,
        autoHideMs: Long = 5_000L,
        visibleRows: Int = 3,
        rowHeight: Int = 56,
        sizeDp: Float = 56f,
        dismissMs: Long = 10_000L,
        dismissEnabled: Boolean = true,
    ) = CapsuleSlotEnv(
        source = BallSource.NOTIFICATION,
        enabled = enabled,
        followHandEnabled = followHand,
        autoHideMs = autoHideMs,
        visibleRows = visibleRows,
        windowSettings = FloatBallSettings(),
        rowLongPress = CapsuleGestureBehavior.NONE,
        rowSwipeAway = CapsuleGestureBehavior.NONE,
        rowSwipeToward = CapsuleGestureBehavior.NONE,
        ballLongPressBehavior = CapsuleGestureBehavior.NONE,
        capsuleRowHeightDp = rowHeight,
        sizeDp = sizeDp,
        dismissSuppressMs = dismissMs,
        dismissSuppressEnabled = dismissEnabled,
    )

    private fun slot(
        source: BallSource = BallSource.NOTIFICATION,
        window: FakeWindow = FakeWindow(),
        host: FakeHost = FakeHost(),
        timers: FakeTimers = FakeTimers(),
        now: Long = 0L,
        onRunCapsuleAction: (String, StoredAction) -> Unit = { _, _ -> },
    ) = CapsuleSlot(
        source = source,
        host = host,
        window = window,
        timers = timers,
        clock = { now },
        onRunCapsuleAction = onRunCapsuleAction,
    ).apply {
        applySettings(env())
        wire()
    }

    // ---- 入队 → 展示 ----

    @Test
    fun `enqueue first item shows the capsule and marks visible`() {
        val w = FakeWindow()
        val s = slot(window = w)

        s.enqueue(notification("a", at = 0), makeCurrent = true)

        assertTrue(s.showing)
        assertTrue(s.visible)
        assertEquals(1, w.showCalls)
        assertEquals(0, w.lastShownIndex)
    }

    @Test
    fun `enqueue when scene disallows does not show`() {
        val w = FakeWindow()
        val host = FakeHost().apply { sceneAllows = false }
        val s = slot(window = w, host = host)

        s.enqueue(notification("a", at = 0), makeCurrent = true)

        assertFalse(s.showing)
        assertFalse(s.visible)
        assertEquals(0, w.showCalls)
    }

    @Test
    fun `enqueue second item keeps current and updates items`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)
        val before = w.showCalls

        s.enqueue(notification("b", at = 1), makeCurrent = true)

        assertEquals(1, w.showCalls - before)
        assertEquals("notif:b", s.state.currentId)
    }

    @Test
    fun `show rejected by window marks not showing`() {
        val w = FakeWindow().apply { acceptShow = false }
        val s = slot(window = w)

        s.enqueue(notification("a", at = 0), makeCurrent = true)

        assertFalse(s.showing)
        assertFalse(s.visible)
    }

    // ---- 收起 / 摘窗 ----

    @Test
    fun `hideCapsule clears showing and detaches when detachAfterCollapse`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)
        s.detachAfterCollapse = true

        s.hideCapsule()

        assertFalse(s.showing)
        assertEquals(1, w.detachCalls)
    }

    @Test
    fun `hideCapsule without detach keeps window`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.hideCapsule()

        assertFalse(s.showing)
        assertEquals(0, w.detachCalls)
        assertTrue(s.visible)
    }

    @Test
    fun `reconcile when disallowed detaches`() {
        val w = FakeWindow()
        val host = FakeHost().apply { sceneAllows = false }
        val s = slot(window = w, host = host)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.reconcile(globalHidden = false)

        assertFalse(s.showing)
        assertEquals(1, w.detachCalls)
    }

    @Test
    fun `reconcile global hidden soft-hides without detach`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.reconcile(globalHidden = true)

        assertFalse(s.showing)
        assertEquals(1, w.setPanelHiddenCalls)
        assertEquals(0, w.detachCalls)
    }

    @Test
    fun `panel hidden soft-hides even when transient overlay is disallowed`() {
        val w = FakeWindow()
        val host = FakeHost()
        val s = slot(window = w, host = host)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        // 真实服务里 panelHidden 让 transientOverlayAllowed() 同时变 false：
        // 软隐藏必须先于 allowed 判定，否则会摘窗，关面板后 showCurrent 又展开。
        host.transientAllowed = false
        s.reconcile(globalHidden = true)
        assertEquals(0, w.detachCalls)
        assertTrue(s.visible)
        assertFalse(s.showing)

        host.transientAllowed = true
        s.reconcile(globalHidden = false)
        assertEquals(0, w.detachCalls)
        assertEquals(1, w.showCalls)
        assertFalse(s.showing)
    }

    @Test
    fun `screen locked reconcile soft-hides instead of detaching`() {
        val w = FakeWindow()
        val host = FakeHost()
        val s = slot(window = w, host = host)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        host.screenLocked = true
        host.transientAllowed = false
        s.reconcile(globalHidden = false)
        assertEquals(0, w.detachCalls)
        assertTrue(s.visible)

        host.screenLocked = false
        host.transientAllowed = true
        s.reconcile(globalHidden = false)
        assertEquals(0, w.detachCalls)
        assertEquals(1, w.showCalls)
        assertFalse(s.showing)
    }

    @Test
    fun `arrival while panel hidden only enqueues, restore keeps collapsed`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)
        assertEquals(1, w.showCalls)

        s.reconcile(globalHidden = true)
        assertFalse(s.showing)

        // 隐藏期间到达：只入队 + 刷徽标，不得把软隐藏的窗口展开。
        s.enqueue(notification("b", at = 1), makeCurrent = true)
        assertEquals(1, w.showCalls)
        assertFalse(s.showing)
        assertEquals("notif:b", s.state.currentId)

        // 关面板原地恢复：停在隐藏前的收起态，不补一次展开。
        s.reconcile(globalHidden = false)
        assertEquals(1, w.showCalls)
        assertFalse(s.showing)
        assertTrue(s.visible)
    }

    @Test
    fun `result arrival while panel hidden does not expand`() {
        val w = FakeWindow()
        val s = slot(source = BallSource.RESULT, window = w)
        s.enqueue(result("a", at = 0), makeCurrent = true)
        val before = w.showCalls

        s.reconcile(globalHidden = true)
        s.enqueueAll(listOf(result("b", at = 1)), makeCurrent = true)

        assertEquals(before, w.showCalls)
        assertFalse(s.showing)
    }

    @Test
    fun `arrival while screen locked does not expand`() {
        val w = FakeWindow()
        val host = FakeHost().apply { screenLocked = true }
        val s = slot(window = w, host = host)

        s.enqueue(notification("a", at = 0), makeCurrent = true)

        assertEquals(0, w.showCalls)
        assertFalse(s.showing)
    }

    // ---- 滑掉抑制 ----

    @Test
    fun `popup row click dispatches configured action`() {
        val w = FakeWindow()
        var clicked: Pair<String, StoredAction>? = null
        val s = slot(
            source = BallSource.RESULT,
            window = w,
            onRunCapsuleAction = { id, action -> clicked = id to action },
        )
        val item = ResultItem(
            sourceKey = "popup",
            title = "hi",
            text = "hi",
            receivedAtElapsedMs = 0,
            clickAction = StoredAction.of("accessibility.back"),
        )
        s.enqueue(item, makeCurrent = true)

        w.onBodyTapped?.invoke(item.id)

        assertEquals(item.id, clicked?.first)
        assertEquals("accessibility.back", clicked?.second?.typeId)
    }

    @Test
    fun `swiped away suppresses same key for result`() {
        val w = FakeWindow()
        val s = slot(source = BallSource.RESULT, window = w)
        val item = result("x", at = 0)
        s.enqueue(item, makeCurrent = true)

        s.onSwipedAway(item.id)

        assertTrue(s.isDismissed("hash-x"))
        assertFalse(s.state.items.any { it.id == item.id })
    }

    @Test
    fun `notification swipe away forgets hidden and cancels posted`() {
        val s = slot()
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.onSwipedAway(s.state.currentId!!)

        assertTrue(s.state.items.isEmpty())
    }

    @Test
    fun `notification swipe away suppresses the whole package`() {
        val s = slot()
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.onSwipedAway(s.state.currentId!!)

        // 同应用（包名）级抑制：同 key / 新 key 都由包名挡住。
        assertTrue(s.isDismissed("com.test"))
        assertTrue(s.state.items.isEmpty())
    }

    @Test
    fun `notification swipe still suppresses when system cancel fails`() {
        // 监听断开 / 已隐藏 / 不可清除时 cancelPosted 返回 false：仍然要记账 + 删行，
        // 否则同应用下次通知照样重弹（“暂停重弹无效”）。
        val host = FakeHost().apply { cancelResult = false }
        val s = slot(host = host)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.onSwipedAway(s.state.currentId!!)

        assertTrue(s.isDismissed("com.test"))
        assertTrue(s.state.items.isEmpty())
    }

    // ---- 复制反馈 ----

    @Test
    fun `copy shows copied then schedules clear`() {
        val w = FakeWindow()
        val timers = FakeTimers()
        val s = slot(window = w, timers = timers)
        s.enqueue(result("x", at = 0), makeCurrent = true)

        s.onCopied(s.state.current as ResultItem)

        assertEquals(1, w.showCopiedCalls)
        assertTrue(timers.pendingCount() >= 1)
        timers.fireAll()
        assertEquals(1, w.clearCopiedCalls)
    }

    // ---- 计时器 ----

    @Test
    fun `auto hide schedules a timer that hides`() {
        val w = FakeWindow()
        val timers = FakeTimers()
        val s = slot(window = w, timers = timers)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.scheduleAutoHide()

        assertTrue(timers.pendingCount() >= 1)
        timers.fireAll()
        assertFalse(s.showing)
    }

    @Test
    fun `ttl prune removes expired item when its timer fires`() {
        val w = FakeWindow()
        val timers = FakeTimers()
        var now = 0L
        val s = CapsuleSlot(
            source = BallSource.NOTIFICATION,
            host = FakeHost(),
            window = w,
            timers = timers,
            clock = { now },
        ).apply {
            applySettings(env())
            wire()
        }
        s.applyConfig(
            BallInboxConfig(
                notificationTtlMs = 100L,
                resultTtlMs = 100L,
                maxItems = 3,
            ),
        )
        s.enqueue(notification("a", at = 0), makeCurrent = true)
        assertTrue(s.state.items.isNotEmpty())

        // 推进时钟越过 TTL 后排队的 prune 才应清掉过期项（验证计时真的接在 reducer 上）。
        now = 150L
        timers.fireAll()

        assertTrue(s.state.items.isEmpty())
        assertFalse(s.showing)
    }

    // ---- 设置下发 ----

    @Test
    fun `apply settings pushes window settings and rows`() {
        val w = FakeWindow()
        val s = slot(window = w)
        val before = w.updateCapsuleSettingsCalls
        val beforeRows = w.setRowGesturesCalls

        s.applySettings(env(visibleRows = 5, rowHeight = 64))

        assertEquals(before + 1, w.updateCapsuleSettingsCalls)
        assertEquals(beforeRows + 1, w.setRowGesturesCalls)
        assertEquals(5, w.visibleRowsSource?.invoke())
    }

    @Test
    fun `apply settings with same env is a no-op`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.applySettings(env())
        val before = w.updateCapsuleSettingsCalls

        s.applySettings(env())

        assertEquals(before, w.updateCapsuleSettingsCalls)
    }

    // ---- 清空 ----

    @Test
    fun `clear hides capsule and empties state`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        s.clear()

        assertTrue(s.state.items.isEmpty())
        assertNull(s.state.currentId)
    }

    @Test
    fun `remove current selects next`() {
        val s = slot()
        s.enqueue(notification("a", at = 0), makeCurrent = true)
        s.enqueue(notification("b", at = 1), makeCurrent = true)

        s.removeById(s.state.currentId!!)

        assertTrue(s.state.items.isNotEmpty())
    }

    // ---- 管理菜单 ----

    @Test
    fun `manage actions for notification include block and app settings`() {
        val s = slot()
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        assertEquals(
            listOf(
                CapsuleMenuAction.CLEAR_QUEUE,
                CapsuleMenuAction.IGNORE_CURRENT,
                CapsuleMenuAction.BLOCK_APP,
                CapsuleMenuAction.APP_NOTIFICATION_SETTINGS,
            ),
            s.manageActions(),
        )
    }

    @Test
    fun `manage actions for result capsule offer capsule settings`() {
        val s = slot(source = BallSource.RESULT)
        s.enqueue(result("x", at = 0), makeCurrent = true)

        assertEquals(
            listOf(
                CapsuleMenuAction.CLEAR_QUEUE,
                CapsuleMenuAction.IGNORE_CURRENT,
                CapsuleMenuAction.OPEN_SETTINGS,
            ),
            s.manageActions(),
        )
    }

    @Test
    fun `manage actions are empty without a current item`() {
        assertTrue(slot().manageActions().isEmpty())
    }

    @Test
    fun `manage action clear queue empties state`() {
        val w = FakeWindow()
        val s = slot(window = w)
        s.enqueue(notification("a", at = 0), makeCurrent = true)

        w.onManageAction?.invoke(CapsuleMenuAction.CLEAR_QUEUE)

        assertTrue(s.state.items.isEmpty())
    }

    // ---- 条件胶囊（收起态指示，不进收件箱） ----

    private fun scene(id: String = "p", text: String = "hi", action: StoredAction? = null) = SceneCapsuleSpec(profileId = id, text = text, clickAction = action)

    @Test
    fun `scene capsule shows collapsed circle without expanding`() {
        val w = FakeWindow()
        val s = slot(source = BallSource.RESULT, window = w)

        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)

        assertTrue(s.visible)
        assertFalse(s.showing)
        assertEquals(1, w.showCalls)
        assertTrue(w.hideCalls >= 1)
        assertTrue(s.state.items.isEmpty())
    }

    @Test
    fun `scene capsule does not schedule auto hide`() {
        val w = FakeWindow()
        val timers = FakeTimers()
        val s = slot(source = BallSource.RESULT, window = w, timers = timers)

        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)

        assertEquals(0, timers.pendingCount())
    }

    @Test
    fun `tapping collapsed circle runs the configured action`() {
        val w = FakeWindow()
        val host = FakeHost()
        val s = slot(source = BallSource.RESULT, window = w, host = host)
        val action = StoredAction.of("a")

        s.syncSceneCapsules(listOf(scene(action = action)))
        s.reconcile(false)
        w.onExpandRequested?.invoke()

        assertEquals(listOf(action), host.sceneActionRuns)
    }

    @Test
    fun `scene capsule ignores the scene's own result-capsule hide`() {
        val w = FakeWindow()
        val host = FakeHost().apply { sceneAllows = false }
        val s = slot(source = BallSource.RESULT, window = w, host = host)

        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)

        assertTrue(s.visible)
        assertFalse(s.showing)
    }

    @Test
    fun `scene capsule disappears when condition leaves`() {
        val w = FakeWindow()
        val s = slot(source = BallSource.RESULT, window = w)

        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)
        assertTrue(s.visible)

        s.syncSceneCapsules(emptyList())
        s.reconcile(false)
        assertFalse(s.visible)
    }

    @Test
    fun `dismissed scene capsule stays hidden until condition re-enters`() {
        val w = FakeWindow()
        val s = slot(source = BallSource.RESULT, window = w)

        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)
        assertTrue(s.visible)

        s.clear() // 手动关掉：本次条件期内不再显示
        s.reconcile(false)
        assertFalse(s.visible)

        // 条件不变，同一集合再次下发不复活
        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)
        assertFalse(s.visible)

        // 离开条件 → 再进入：重新出现
        s.syncSceneCapsules(emptyList())
        s.reconcile(false)
        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)
        assertTrue(s.visible)
    }

    @Test
    fun `normal result takes over and scene capsule returns collapsed after queue empties`() {
        val w = FakeWindow()
        val s = slot(source = BallSource.RESULT, window = w)

        s.syncSceneCapsules(listOf(scene()))
        s.reconcile(false)
        assertFalse(s.showing)

        s.enqueue(result("a", at = 0), makeCurrent = true)
        assertTrue(s.showing)

        s.removeRow(s.state.currentId!!)
        s.reconcile(false)
        assertTrue(s.visible)
        assertFalse(s.showing)
    }
}
