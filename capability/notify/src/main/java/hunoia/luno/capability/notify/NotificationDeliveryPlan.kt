package hunoia.luno.capability.notify

import hunoia.luno.config.model.NotificationMode
import hunoia.luno.core.domain.NotificationPostResult

/**
 * 回退链的**纯决策**部分（脱离 Android，可直接单测）。
 *
 * 语义：请求岛 → 岛失败降实时 → 实时不可用（无 promoted 权限）降标准。
 * 「实时」本身也要权限探测，探测在 [LunoNotifier] 里做；这里只给尝试顺序，
 * 不满足条件的步骤会被跳过而不是中断整条链。
 */
internal object NotificationDeliveryPlan {

    /** 按顺序尝试的投递步骤。 */
    fun steps(mode: NotificationMode): List<NotificationPostResult> = when (mode) {
        NotificationMode.STANDARD -> listOf(NotificationPostResult.STANDARD)

        NotificationMode.LIVE -> listOf(NotificationPostResult.LIVE, NotificationPostResult.STANDARD)

        NotificationMode.ISLAND -> listOf(
            NotificationPostResult.ISLAND,
            NotificationPostResult.LIVE,
            NotificationPostResult.STANDARD,
        )
    }
}
