package hunoia.luno.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 记录域的路由类型：由本模块自己声明，`:app` 只负责导航。
 *
 * 与 [RecordsFeature] 的 `PageEntry` 一起构成「页面身份 + 导航目标」的单一来源。
 */

/** 记录项编辑；entryId 空 = 新增。 */
@Keep
@Serializable
data class EntryEdit(
    val entryId: String = "",
)

/** 记录项列表整页：记录中心「查看全部」的落点。 */
@Keep
@Serializable
data object EntryList

/** 记录项详情：补卡 / 改历史 / 热力图 / 随记时间轴 / 记数曲线（与设置分开）。 */
@Keep
@Serializable
data class EntryDetail(
    val entryId: String = "",
    val openRecord: Boolean = false,
)

/** 批量记录：一屏填多个计数项，共用一个记录时间，一次保存。 */
@Keep
@Serializable
data object EntryBatchRecord

/** 回顾：周 / 月概览 + 跨记录项流水。 */
@Keep
@Serializable
data object EntryReview

/** 待办设置：推迟时长 / 已完成保留 / 清空。 */
@Keep
@Serializable
data object TodoSettings

/** 待办组管理：新建 / 编辑 / 删除 / 排序与周期规则。 */
@Keep
@Serializable
data object TodoGroups

/** 多记录项 / 字段对比：归一化叠加 + 相关性。 */
@Keep
@Serializable
data object TrendCompare

/** 记账分类管理：分类（支出 / 收入）与账户三组，删除走归档。 */
@Keep
@Serializable
data object LedgerCategories

/** 记账自动化：周期记账规则 + 分类每月预算。 */
@Keep
@Serializable
data object LedgerRules

/** 记账统计详情；month 为 `yyyy-MM`，空 = 当前月。 */
@Keep
@Serializable
data class LedgerStats(
    val month: String = "",
)

/** 账户详情：余额 / 本月收支 / 流水 / 调整余额。 */
@Keep
@Serializable
data class LedgerAccountDetail(
    val accountId: String,
)

/** 笔记编辑页；noteId 空 = 新建。 */
@Keep
@Serializable
data class NoteEdit(
    val noteId: String = "",
)

/** 归档笔记页：只读列表 + 逐条恢复。 */
@Keep
@Serializable
data object NotesArchive
