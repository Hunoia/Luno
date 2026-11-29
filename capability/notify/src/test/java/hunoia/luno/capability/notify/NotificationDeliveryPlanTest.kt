package hunoia.luno.capability.notify

import hunoia.luno.config.model.NotificationMode
import hunoia.luno.core.domain.NotificationPostResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** 回退链：岛 → 实时 → 标准；标准不回头。 */
class NotificationDeliveryPlanTest {

    @Test
    fun `标准只发标准`() {
        assertEquals(
            listOf(NotificationPostResult.STANDARD),
            NotificationDeliveryPlan.steps(NotificationMode.STANDARD),
        )
    }

    @Test
    fun `实时失败落标准`() {
        assertEquals(
            listOf(NotificationPostResult.LIVE, NotificationPostResult.STANDARD),
            NotificationDeliveryPlan.steps(NotificationMode.LIVE),
        )
    }

    @Test
    fun `岛失败依次降实时与标准`() {
        assertEquals(
            listOf(
                NotificationPostResult.ISLAND,
                NotificationPostResult.LIVE,
                NotificationPostResult.STANDARD,
            ),
            NotificationDeliveryPlan.steps(NotificationMode.ISLAND),
        )
    }

    @Test
    fun `每种模式都以标准兜底`() {
        for (mode in NotificationMode.entries) {
            assertEquals(
                NotificationPostResult.STANDARD,
                NotificationDeliveryPlan.steps(mode).last(),
            )
        }
    }
}
