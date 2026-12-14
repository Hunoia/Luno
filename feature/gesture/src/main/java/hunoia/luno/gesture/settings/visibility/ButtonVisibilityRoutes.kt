package hunoia.luno.gesture.settings.visibility

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 触钮显隐场景列表。 */
@Keep
@Serializable
data object ButtonVisibility

/** 触钮显隐场景编辑页；[profileId] = `new` 表示新建。 */
@Keep
@Serializable
data class ButtonVisibilityEdit(
    val profileId: String,
)
