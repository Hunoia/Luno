package hunoia.luno.core.backup

import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
/** 单域被跳过的原因。两种情况都必须告诉用户：跳过 = 保留本机原值，但备份里的该域没回来。 */
enum class RestoreSkipReason {
    /** 备份来自更新版本，当前模型不知道这个域的数据形状。 */
    VersionTooNew,

    /** 该域至少有一段读不回来（字段语义已变 / 写坏了）。 */
    Unreadable,
}

data class RestoreSkip(
    val domain: BackupDomain,
    val reason: RestoreSkipReason,
)

/**
 * 一次恢复的可行性结论：[allowed] 是真正会写盘的子集，[skipped] 是被跳过的域。
 *
 * 版本闸按域（版本号声明在域上）；段级解码失败会在 [BackupCodec] 记入
 * `unreadableDomains`，单段域同样升级成 [RestoreSkipReason.Unreadable] 整域跳过并告知用户。
 */
data class RestorePlan(
    val allowed: Backup,
    val skipped: List<RestoreSkip>,
) {
    val isEmpty: Boolean get() = BackupDomainRegistry.isEmpty(allowed)
}

/** 恢复结果：空列表 = 完整恢复。 */
data class RestoreOutcome(
    val skipped: List<RestoreSkip>,
) {
    val isComplete: Boolean get() = skipped.isEmpty()
}

/** 单域导入时该域不可恢复；不再静默 return，调用方必须给出反馈。 */
class BackupDomainSkippedException(
    val domain: BackupDomain,
    val reason: RestoreSkipReason,
) : IllegalStateException("import skipped domain $domain: $reason")
