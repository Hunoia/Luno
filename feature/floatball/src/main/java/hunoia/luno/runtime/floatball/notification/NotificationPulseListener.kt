package hunoia.luno.runtime.floatball.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import hunoia.luno.bridge.system.PersistentNotificationShell
import hunoia.luno.config.model.notification.PersistentNotificationHidingSettings
import hunoia.luno.config.model.notification.isSameApplicationVariant
import hunoia.luno.config.model.notification.shouldHide
import hunoia.luno.core.domain.NotificationActionInfo
import hunoia.luno.core.domain.NotificationPulse
import hunoia.luno.domain.floatball.FloatBallSettingsCenter
import hunoia.luno.runtime.notification.NotificationPulseHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 通知监听：供通知胶囊使用，取包名 / 标题 / 正文 / 标记，附带 contentIntent 供点击直达。
 *
 * 自家通知与同 key 重投去重不发；通知栏快照供胶囊确认「延迟后仍在通知栏」。
 * 不承担任何自动化条件语义。
 */
class NotificationPulseListener : NotificationListenerService() {

    /**
     * 同 key 重投去重的窗口。键值是「postTime + 内容指纹」：同一条通知原地更新
     * （新消息 / 新文案）不能被吞掉，但完全相同的重投要跳过。
     */
    private data class RecentPost(val postedAt: Long, val signature: String)

    private val recentPosts = object : LinkedHashMap<String, RecentPost>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, RecentPost>?,
        ): Boolean = size > RECENT_KEYS
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var hiding = PersistentNotificationHidingSettings()

    @Volatile
    private var hidingLoaded = false

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        // 自家通知（含同应用的其它构建：release / debug 双包并存）不进胶囊，
        // 但命中隐藏配置时要续 snooze。
        if (isSameApplicationVariant(sbn.packageName, packageName)) {
            if (shouldHide(sbn)) snooze(sbn.key)
            return
        }
        val pulse = sbn.toPulse()
        if (shouldHide(sbn)) {
            snooze(sbn.key)
            return
        }
        updateActiveCache(add = pulse)
        val key = pulse.key
        // 无标题 / 正文的通知仍会改变「当前是否存在」，胶囊不弹。
        if (key == null || (pulse.title.isBlank() && pulse.text.isBlank())) {
            return
        }
        val postedAt = sbn.postTime
        val signature = "${pulse.title}\u0000${pulse.text}\u0000${pulse.bigText.orEmpty()}"
        synchronized(recentPosts) {
            val last = recentPosts[key]
            if (last != null &&
                last.signature == signature &&
                postedAt - last.postedAt in 0L until DEDUPE_WINDOW_MS
            ) {
                return
            }
            recentPosts[key] = RecentPost(postedAt, signature)
        }
        NotificationPulseHub.firePosted(pulse)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        scope.launch {
            FloatBallSettingsCenter.advancedSettings.collect { advanced ->
                val next = advanced.persistentNotificationHiding
                val previous = hiding
                val first = !hidingLoaded
                if (!first && next == previous) return@collect
                hiding = next
                hidingLoaded = true
                if (first) reapplyHiding() else applyHidingChange(previous, next)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        if (instance === this) instance = null
        NotificationContentIntents.clear()
        NotificationActionIntents.clear()
        super.onDestroy()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        if (isSameApplicationVariant(sbn.packageName, packageName)) return
        val pulse = sbn.toPulse(registerIntents = false)
        updateActiveCache(removeKey = pulse.key)
        // 不在这里清 PI：「只显示胶囊」时系统通知被我们 cancel/snooze 也会走这里，
        // 那是自己的副作用，条目还在胶囊里，点击仍要用这条 PI 直达目标界面。
        NotificationPulseHub.fireRemoved(pulse)
    }

    override fun onListenerDisconnected() {
        synchronized(activeLock) { activeCache = emptyList() }
        // 清空 PI 会误杀「被胶囊藏起、但条目仍存活」的通知；重连是常态，
        // PendingIntent 不随监听连接失效，交给 onDestroy 收底。
        super.onListenerDisconnected()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshActiveCache()
        reapplyHiding()
    }

    private suspend fun applyHidingChange(
        previous: PersistentNotificationHidingSettings,
        next: PersistentNotificationHidingSettings,
    ) {
        if (!next.enabled) {
            unsnooze(previous)
            return
        }
        if (previous.hideLunoNotifications && !next.hideLunoNotifications) {
            unsnoozeSnoozedOwn()
        }
        previous.hiddenTargets
            .filterNot { it in next.hiddenTargets }
            .forEach { unsnoozeSnoozedTarget(it) }
        reapplyHiding()
    }

    private fun reapplyHiding() {
        val config = hiding
        if (!config.enabled) return
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach { sbn ->
            if (shouldHide(sbn, config)) snooze(sbn.key)
        }
    }

    private suspend fun unsnooze(config: PersistentNotificationHidingSettings) {
        if (config.hideLunoNotifications) unsnoozeSnoozedOwn()
        config.hiddenTargets.forEach { unsnoozeSnoozedTarget(it) }
    }

    private suspend fun unsnoozeSnoozedOwn() {
        val keys = runCatching {
            snoozedNotifications
                ?.filter { it.packageName == packageName }
                ?.map { it.key }
        }.getOrNull().orEmpty()
        keys.forEach { unsnoozeKey(it) }
    }

    private suspend fun unsnoozeSnoozedTarget(
        target: hunoia.luno.config.model.notification.HiddenNotificationTarget,
    ) {
        val key = runCatching {
            snoozedNotifications
                ?.firstOrNull { sbn ->
                    sbn.packageName == target.packageName &&
                        sbn.id == target.notificationId &&
                        sbn.tag == target.tag
                }
                ?.key
        }.getOrNull()
        if (key != null) unsnoozeKey(key)
    }

    /** Shizuku 不可用时用 1ms snooze 让系统自己把通知放回来。 */
    private suspend fun unsnoozeKey(key: String) {
        if (PersistentNotificationShell.unsnooze(key)) return
        runCatching { snoozeNotification(key, 1L) }
    }

    private fun shouldHide(
        sbn: StatusBarNotification,
        config: PersistentNotificationHidingSettings = hiding,
    ): Boolean {
        if (!hidingLoaded) return false
        // 常驻判定 + 隐藏判定都收口在 shouldHide（只精确命中「运行保活」通知 id）；
        // 记录 / 识别提醒等面向用户的常驻通知不在这里被收走。
        val flags = sbn.notification.flags
        val persistent = sbn.isOngoing ||
            (
                flags and (
                    Notification.FLAG_ONGOING_EVENT or
                        Notification.FLAG_FOREGROUND_SERVICE or
                        Notification.FLAG_NO_CLEAR
                    )
                ) != 0
        return config.shouldHide(
            ownPackage = packageName,
            packageName = sbn.packageName.orEmpty(),
            notificationId = sbn.id,
            tag = sbn.tag,
            isPersistent = persistent,
        )
    }

    private fun snooze(key: String) {
        runCatching { snoozeNotification(key, PersistentNotificationShell.SNOOZE_DURATION_MS) }
    }

    private fun refreshActiveCache() {
        val current = runCatching { activeNotifications?.mapNotNull { it.toPulse() }.orEmpty() }
            .getOrDefault(emptyList())
            .filterNot { isSameApplicationVariant(it.packageName, packageName) }
        synchronized(activeLock) { activeCache = current }
        // 不按活跃快照收紧 PI：被「只显示胶囊」藏起的通知不在快照里，清掉就丢了直达目标
        // 界面所需的 PI。收敛交给 [NotificationContentIntents] 的 LRU 上限。
    }

    private fun updateActiveCache(add: NotificationPulse? = null, removeKey: String? = null) {
        synchronized(activeLock) {
            var next = activeCache
            if (add != null) {
                next = next.filterNot { it.key != null && it.key == add.key } + add
            }
            if (removeKey != null) {
                next = next.filterNot { it.key == removeKey }
            }
            activeCache = next
        }
    }

    private fun StatusBarNotification.toPulse(registerIntents: Boolean = true): NotificationPulse {
        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val ranking = Ranking()
        val hasRanking = runCatching { currentRanking?.getRanking(key, ranking) }
            .getOrNull() ?: false
        val actions = notification.actions.orEmpty()
            .take(NotificationActionIntents.MAX_ACTIONS_PER_NOTIFICATION)
            .map { action ->
                NotificationActionInfo(
                    title = action.title?.toString().orEmpty(),
                    hasRemoteInput = !action.remoteInputs.isNullOrEmpty(),
                    semanticAction = action.semanticAction,
                )
            }
        val pulse = NotificationPulse(
            packageName = packageName.orEmpty(),
            userId = runCatching { user.hashCode() }.getOrDefault(0),
            title = title,
            text = text.ifBlank { bigText.orEmpty() },
            bigText = bigText,
            flags = notification.flags,
            ongoing = isOngoing,
            clearable = isClearable,
            importance = if (hasRanking) ranking.importance else NotificationPulse.DEFAULT_IMPORTANCE,
            key = key,
            channelId = notification.channelId,
            category = notification.category,
            actions = actions,
        )
        // 移除 / 刷新快照路径只读内容，不把 PendingIntent / 动作重新塞回 LRU。
        if (registerIntents) {
            NotificationContentIntents.remember(pulse.key, notification.contentIntent)
            NotificationActionIntents.remember(pulse.key, notification.actions)
        }
        return pulse
    }

    companion object {
        private val activeLock = Any()

        /** 通知栏当前快照，只在监听器已连接时有值。 */
        @Volatile
        private var activeCache: List<NotificationPulse> = emptyList()

        /** 当前连接中的监听器实例：胶囊用它确认通知在延迟后仍留在通知栏。 */
        @Volatile
        private var instance: NotificationPulseListener? = null

        /** [key] 对应的通知现在仍在通知栏；实例未连接时保守返回 true。 */
        fun isPosted(key: String?): Boolean {
            if (key == null) return true
            val live = instance ?: return true
            return runCatching {
                live.activeNotifications?.any { it.key == key } == true
            }.getOrDefault(true)
        }

        /**
         * [key] 对应的通知**当前最新内容**；监听器未连接或该通知已不在通知栏时返回 null，
         * 调用方回退到自己捕获的快照。
         *
         * 通知会在胶囊的 settle 窗口内原地改写（发送中 → 已发送、上传进度）；直接路由
         * 捕获时的快照会把改写前的文案弹上胶囊。
         */
        fun currentPulse(key: String?): NotificationPulse? {
            if (key == null || instance == null) return null
            if (!isPosted(key)) return null
            return synchronized(activeLock) {
                activeCache.firstOrNull { it.key == key }
            }
        }

        /** 胶囊滑掉通知项时同步撤销系统通知；失败返回 false，调用方保留收件箱项。 */
        fun cancelPosted(key: String?): Boolean {
            if (key.isNullOrBlank()) return false
            val live = instance ?: return false
            return runCatching {
                live.cancelNotification(key)
                true
            }.getOrDefault(false)
        }

        /**
         * 「只显示胶囊」：把 [key] 的通知从通知栏藏起来（snooze 一年），不删除内容。
         * 供 [cancelPosted] 取消失败（如不可清除的通知）时兜底；返回是否已受理。
         */
        fun hidePosted(key: String?): Boolean {
            if (key.isNullOrBlank()) return false
            val live = instance ?: return false
            return runCatching {
                live.snoozeNotification(key, PersistentNotificationShell.SNOOZE_DURATION_MS)
                true
            }.getOrDefault(false)
        }

        /**
         * 「只显示胶囊」藏起后又要还回去（settle 才发现这条要走结果胶囊）。
         * 与 [unsnoozeKey] 同口径：Shizuku 优先，不可用时用 1ms snooze 让系统自己放回来。
         */
        suspend fun unhidePosted(key: String?): Boolean {
            if (key.isNullOrBlank()) return false
            val live = instance ?: return false
            return runCatching {
                if (PersistentNotificationShell.unsnooze(key)) return@runCatching true
                live.snoozeNotification(key, 1L)
                true
            }.getOrDefault(false)
        }

        /** 同 key 重投的去重窗口（ms）。 */
        private const val DEDUPE_WINDOW_MS = 2_000L

        /** 同时跟踪的 key 数上限。 */
        private const val RECENT_KEYS = 16
    }
}
