package hunoia.luno.link

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 识别规则编辑页；ruleId 空 = 新增，[pattern] 非空 = 预填匹配串（识屏「新建规则」）。 */
@Keep
@Serializable
data class RecognitionRuleEdit(
    val ruleId: String = "",
    val pattern: String = "",
)
