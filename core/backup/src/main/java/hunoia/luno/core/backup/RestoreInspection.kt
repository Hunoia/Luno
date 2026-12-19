package hunoia.luno.core.backup

import hunoia.luno.config.model.data.BackupDomain

/** 备份文件里存在的一个域，以及它能否被当前版本恢复。 */
data class RestoreDomainOption(
    val domain: BackupDomain,
    /** 当前 app 能否写回该域（版本过高 / 段读不回时为 false）。 */
    val restorable: Boolean,
    /** 不可恢复的原因；可恢复时为 null。 */
    val skipReason: RestoreSkipReason? = null,
)

/**
 * 选择恢复文件后的检查结果：要么是读不了 / 空备份的失败原因，要么是可供勾选的域清单。
 *
 * 「恢复时可选域」据此弹选择框；[domains] 按 [BackupDomain] 声明顺序排列，UI 直接照单渲染。
 */
data class RestoreInspection(
    val failure: RestorePrecheckFailure? = null,
    val domains: List<RestoreDomainOption> = emptyList(),
) {
    val isFailure: Boolean get() = failure != null

    /** 至少有一个域可恢复时才能继续。 */
    val hasRestorable: Boolean get() = domains.any { it.restorable }
}
