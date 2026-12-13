package hunoia.luno.domain.runtime

import android.content.Context
import hunoia.luno.core.domain.DispatchOrigin
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.facade.RuntimeFacade
import hunoia.luno.service.client.SendOutcome
object RuntimeActions : RuntimeFacade {
    override suspend fun dispatch(
        action: StoredAction,
        origin: DispatchOrigin,
        idempotencyKey: String?,
    ): Boolean = hunoia.luno.service.client.DispatchClient.send(
        action = action,
        idempotencyKey = idempotencyKey,
        origin = origin,
    ) == SendOutcome.Delivered

    override fun restoreServicesOnce(context: Context) = hunoia.luno.service.ServiceAutoStart
        .restoreOnce(context)
}
