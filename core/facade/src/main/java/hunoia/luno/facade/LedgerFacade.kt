package hunoia.luno.facade

import hunoia.luno.config.model.records.LedgerConfig
import kotlinx.coroutines.flow.Flow

/**
 * 记账定义的只读门面：识别规则编辑页需要选分类/账户，但 `:feature:link` 不能依赖
 * `:feature:records`。实现留在 `:app`（委托 `LedgerCenter`），页面只读快照流。
 */
interface LedgerFacade {
    val config: Flow<LedgerConfig>

    /** 冷启动首帧的兜底值（真实种子态），避免下拉框先空一帧。 */
    fun latest(): LedgerConfig
}
