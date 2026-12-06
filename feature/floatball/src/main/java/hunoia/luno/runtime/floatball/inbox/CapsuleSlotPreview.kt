package hunoia.luno.runtime.floatball.inbox

import hunoia.luno.runtime.floatball.alert.AlertPlayPlan
import hunoia.luno.runtime.floatball.alert.PlayOutcome

/**
 * 试播胶囊层效果（设置页入口）：胶囊未显时插入一条带标记的演示通知拉起——
 * 走真实展示管线（含展开动画与自动收起），播完移除演示行，不写用户真实队列的
 * 语义（不走系统侧通知、不动抑制表）。重复试播按 key 去重合并，不堆叠演示行。
 *
 * 从 [CapsuleSlot] 抽出：它只依赖槽位的公开编排（enqueue / showIfNeeded / removeById），
 * 不属于队列状态机本身。
 */
internal fun CapsuleSlot.previewCapsuleAlert(plan: AlertPlayPlan): Boolean {
    val demo = NotificationItem(
        notificationKey = PreviewNotificationKey,
        packageName = host.contextPackageName,
        title = host.string(hunoia.luno.floatball.R.string.float_ball_capsule_alert_preview_title),
        text = host.string(hunoia.luno.floatball.R.string.float_ball_capsule_alert_preview_text),
        receivedAtElapsedMs = clock(),
    )
    enqueue(demo, makeCurrent = true, show = false)
    showIfNeeded()
    val outcome = host.playAlertPlan(
        plan = plan,
        onStarted = {
            // 播完（含一帧收尾余量）移除演示行；队列因此为空则随 removeById 收起。
            // 计时挂在真正起播时：排队期间演示行不能被提前摘掉。
            timers.schedule(plan.durationMillis.toLong() + PreviewCleanupSlackMs) {
                removeById(demo.id)
            }
        },
    )
    val accepted = outcome == PlayOutcome.Played || outcome == PlayOutcome.Queued
    if (!accepted) removeById(demo.id)
    return accepted
}
