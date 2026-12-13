package hunoia.luno.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 记录域的路由类型：由本模块自己声明，`:app` 只负责导航。
 *
 * 与 [RecordsFeature] 的 `PageEntry` 一起构成「页面身份 + 导航目标」的单一来源。
 */

/** 习惯编辑；habitId 空 = 新增。 */
@Keep
@Serializable
data class HabitEdit(
    val habitId: String = "",
)

/** 习惯列表整页：记录中心「查看全部」的落点（习惯不再占一级 tab）。 */
@Keep
@Serializable
data object HabitList

/** 习惯详情：近 30 天补卡 / 改历史 + 90 天热力图（与设置分开）。 */
@Keep
@Serializable
data class HabitDetail(
    val habitId: String = "",
)

/** 待办设置：推迟时长 / 已完成保留 / 清空。 */
@Keep
@Serializable
data object TodoSettings

/** 趋势详情；[openRecord] = 进页即弹快速记录（部件主体 / 提醒通知）。 */
@Keep
@Serializable
data class TrendDetail(
    val metricId: String = "",
    val openRecord: Boolean = false,
)

/** 趋势指标编辑；metricId 空 = 新增。 */
@Keep
@Serializable
data class TrendEdit(
    val metricId: String = "",
)

/** 批量记录：一屏填多个指标，一次保存。 */
@Keep
@Serializable
data object TrendBatchRecord

/** 多指标/字段对比：归一化叠加 + 相关性。 */
@Keep
@Serializable
data object TrendCompare

/** 记账分类管理：分类（支出 / 收入）与账户三组，删除走归档。 */
@Keep
@Serializable
data object LedgerCategories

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
