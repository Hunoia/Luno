package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.util.UUID

/** 记账金额以「分」为单位存整数（Long），展示层负责格式化；杜绝浮点累计误差。 */
const val LedgerMaxNoteLength = 200

/** 分类 / 账户名称长度上限。 */
const val LedgerDefinitionNameMaxLength = 20

/** 分类 / 账户数量上限：个人记账够用，防导入膨胀。 */
const val LedgerMaxDefinitions = 64

/** 记账方向：支出 / 收入。转账不看方向，由 [LedgerEntryKind] 表达。 */
@Serializable
@Keep
enum class LedgerDirection {
    EXPENSE,
    INCOME,
}

/** 定义类型：分类 / 账户。 */
@Serializable
@Keep
enum class LedgerDefinitionKind {
    CATEGORY,
    ACCOUNT,
}

/** 账户类型：决定资产分组与展示口径；信用卡余额为负时显示「待还」。 */
@Serializable
@Keep
enum class LedgerAccountType {
    CASH,
    BANK,
    CREDIT,
    INVEST,
    OTHER,
}

/** 条目类型：普通收支 / 账户间转账。 */
@Serializable
@Keep
enum class LedgerEntryKind {
    NORMAL,
    TRANSFER,
}

/**
 * 分类或账户的定义（同形态共模型，[kind] 区分）。
 *
 * 删除走**归档**：`archived = true` 后不再出现在选择器，旧记录与统计原样保留引用，
 * 不物理删除；已归档账户可再删除定义（流水保留为孤儿引用）。[direction] 只对分类有意义（收入 / 支出分列）；
 * [accountType] / [openingBalanceMinor] 只对账户有意义。
 */
@Serializable
@Keep
data class LedgerDefinition(
    val id: String = UUID.randomUUID().toString(),
    val kind: LedgerDefinitionKind,
    val name: String,
    /** 落盘 key：`IconPalette` 的语义图标 snake_case；空 = 默认图标。 */
    val iconKey: String = "",
    /** 排序键：选择器与统计按它稳定排序。 */
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    /** 分类所属方向；账户恒为 null。 */
    val direction: LedgerDirection? = null,
    /** 账户类型；分类恒为 null。 */
    val accountType: LedgerAccountType? = null,
    /** 账户期初余额（分）；分类恒为 0。信用卡欠款可用负数表达。 */
    val openingBalanceMinor: Long = 0,
) {
    val isCategory: Boolean get() = kind == LedgerDefinitionKind.CATEGORY
    val isAccount: Boolean get() = kind == LedgerDefinitionKind.ACCOUNT
}

/**
 * 一条记账记录。金额以「分」存（恒 >= 0，方向由 [direction] 表达）；
 * 日期按 epochDay 存（自然月口径），可补录；[createdAtMillis] 是列表内的稳定排序键。
 *
 * [kind] = TRANSFER 时：`categoryId` 为空，[accountId] 是转出账户，
 * [transferAccountId] 是转入账户，转账不计月收支与分类占比。
 */
@Serializable
@Keep
data class LedgerEntry(
    val id: String = UUID.randomUUID().toString(),
    val kind: LedgerEntryKind = LedgerEntryKind.NORMAL,
    val direction: LedgerDirection,
    /** 金额，单位「分」，恒 >= 0。 */
    val amountMinor: Long,
    val categoryId: String = "",
    /** 普通记录：账户；转账：转出账户。 */
    val accountId: String = "",
    /** 转账的转入账户；普通记录为 null。 */
    val transferAccountId: String? = null,
    /** 发生日期（epochDay），可补录。 */
    val occurredEpochDay: Long,
    /** 录入时刻（毫秒），同日内稳定排序键。 */
    val createdAtMillis: Long = System.currentTimeMillis(),
    val note: String = "",
    /** 识别写入的去重键（通知 key / 剪贴板指纹）；手动录入为 null。 */
    val sourceKey: String? = null,
) {
    val isTransfer: Boolean get() = kind == LedgerEntryKind.TRANSFER
}

/**
 * 「打开记一笔」的预填载荷：金额可以缺省。
 *
 * 识别规则命中一条不带金额的收支通知时，只把已知的方向 / 分类 / 账户 / 备注带过去，
 * 金额由用户进入录入页后补。与 [LedgerEntry] 分开是因为录入页允许未完成的状态，
 * 而 [LedgerEntry] 是已经校验过的落库条目。
 */
@Serializable
@Keep
data class LedgerEntryPrefill(
    val direction: LedgerDirection = LedgerDirection.EXPENSE,
    /** null = 金额未知，录入页金额留空。 */
    val amountMinor: Long? = null,
    val categoryId: String = "",
    val accountId: String = "",
    val note: String = "",
    /** 0 = 使用打开当天的日期。 */
    val occurredEpochDay: Long = 0L,
)

/** 记账数据域：定义（分类 + 账户）+ 条目。 */
@Serializable
@Keep
data class LedgerConfig(
    val definitions: List<LedgerDefinition> = emptyList(),
    val entries: List<LedgerEntry> = emptyList(),
    /** 周期记账规则（Room `ledger_recurrences`；随 LEDGER 备份域带走）。 */
    val recurrences: List<LedgerRecurrence> = emptyList(),
) {
    /** 未归档分类（按方向过滤，选择器用），sortOrder 稳定排序。 */
    fun activeCategories(direction: LedgerDirection): List<LedgerDefinition> = definitions
        .filter { it.isCategory && !it.archived && it.direction == direction }
        .sortedBy { it.sortOrder }

    /** 未归档账户（选择器用）。 */
    fun activeAccounts(): List<LedgerDefinition> = definitions
        .filter { it.isAccount && !it.archived }
        .sortedBy { it.sortOrder }

    /** 全部账户（资产页含归档）。 */
    fun accounts(): List<LedgerDefinition> = definitions
        .filter { it.isAccount }
        .sortedBy { it.sortOrder }

    fun categoryById(id: String): LedgerDefinition? = definitions.firstOrNull { it.id == id && it.isCategory }

    fun accountById(id: String?): LedgerDefinition? = id?.let { aid -> definitions.firstOrNull { it.id == aid && it.isAccount } }

    /**
     * 每个账户的当前余额（分）：期初 + 收入 − 支出 + 转入 − 转出。
     *
     * 归档账户照常计算（旧记录保留引用）；已物理丢失的账户 id 跳过，不虚构。
     */
    fun accountBalances(): Map<String, Long> {
        val balances = LinkedHashMap<String, Long>()
        for (account in accounts()) balances[account.id] = account.openingBalanceMinor
        for (entry in entries) {
            when (entry.kind) {
                LedgerEntryKind.NORMAL -> {
                    val delta = if (entry.direction == LedgerDirection.INCOME) entry.amountMinor else -entry.amountMinor
                    if (entry.accountId in balances) balances[entry.accountId] = balances.getValue(entry.accountId) + delta
                }

                LedgerEntryKind.TRANSFER -> {
                    if (entry.accountId in balances) balances[entry.accountId] = balances.getValue(entry.accountId) - entry.amountMinor
                    val to = entry.transferAccountId
                    if (to != null && to in balances) balances[to] = balances.getValue(to) + entry.amountMinor
                }
            }
        }
        return balances
    }

    /** 净资产（分）：所有账户余额之和。信用卡欠款自然为负。 */
    fun netWorthMinor(): Long = accountBalances().values.sum()
}

/** 条目校验错误；UI / 识别写入共用同一套口径。 */
enum class LedgerEntryError {
    AMOUNT_INVALID,
    CATEGORY_MISSING,
    CATEGORY_DIRECTION_MISMATCH,
    ACCOUNT_MISSING,
    TRANSFER_ACCOUNT_MISSING,
    TRANSFER_SAME_ACCOUNT,
}

/**
 * 校验一条记录能否落库。只判存在性，不判归档：编辑旧记录时归档分类仍合法；
 * 识别写入另判「必须未归档」。
 */
fun LedgerConfig.validateEntry(entry: LedgerEntry): LedgerEntryError? {
    if (entry.amountMinor <= 0L) return LedgerEntryError.AMOUNT_INVALID
    val account = accountById(entry.accountId) ?: return LedgerEntryError.ACCOUNT_MISSING
    if (entry.kind == LedgerEntryKind.TRANSFER) {
        val to = accountById(entry.transferAccountId) ?: return LedgerEntryError.TRANSFER_ACCOUNT_MISSING
        if (to.id == account.id) return LedgerEntryError.TRANSFER_SAME_ACCOUNT
        return null
    }
    val category = categoryById(entry.categoryId) ?: return LedgerEntryError.CATEGORY_MISSING
    if (category.direction != entry.direction) return LedgerEntryError.CATEGORY_DIRECTION_MISMATCH
    return null
}

/** 识别写入的额外拒绝原因（手动编辑旧记录不受限）。 */
enum class LedgerRecognitionReject {
    CATEGORY_ARCHIVED,
    ACCOUNT_ARCHIVED,
    TRANSFER_ACCOUNT_ARCHIVED,
}

/**
 * 识别写入的校验：先走 [validateEntry]，再拒绝归档定义。
 *
 * 规则可能指向用户后来归档的分类 / 账户；识别写入不该把新记录落到归档项上，
 * 手动编辑旧记录仍可保留归档引用（所以不在 [validateEntry] 里判）。
 */
fun LedgerConfig.validateRecognitionEntry(entry: LedgerEntry): String? {
    validateEntry(entry)?.let { return it.name }
    if (categoryById(entry.categoryId)?.archived == true) return LedgerRecognitionReject.CATEGORY_ARCHIVED.name
    if (accountById(entry.accountId)?.archived == true) return LedgerRecognitionReject.ACCOUNT_ARCHIVED.name
    val to = entry.transferAccountId
    if (to != null && accountById(to)?.archived == true) return LedgerRecognitionReject.TRANSFER_ACCOUNT_ARCHIVED.name
    return null
}

/** 归档分类 / 账户（从选择器隐藏，不改旧记录与统计）。 */
fun LedgerConfig.archiveDefinition(definitionId: String): LedgerConfig = copy(
    definitions = definitions.map {
        if (it.id == definitionId) it.copy(archived = true) else it
    },
)

/** 恢复归档。 */
fun LedgerConfig.restoreDefinition(definitionId: String): LedgerConfig = copy(
    definitions = definitions.map {
        if (it.id == definitionId) it.copy(archived = false) else it
    },
)

/**
 * 删除已归档账户：定义消失，流水保留为孤儿引用（余额 / 净资产跳过，统计按条目照常）。
 *
 * 只允许账户、且必须已归档；未归档账户与分类一律原样返回（分类仍只能归档 / 恢复）。
 */
fun LedgerConfig.deleteArchivedAccount(definitionId: String): LedgerConfig {
    val target = definitions.firstOrNull { it.id == definitionId } ?: return this
    if (!target.isAccount || !target.archived) return this
    return copy(definitions = definitions.filterNot { it.id == definitionId })
}

/** 新增 / 覆盖定义：同 id 覆盖，新 id 追加（未显式给 sortOrder 时排到末尾）。 */
fun LedgerConfig.upsertDefinition(definition: LedgerDefinition): LedgerConfig {
    require(definition.name.length <= LedgerDefinitionNameMaxLength) {
        "ledger definition name too long"
    }
    val exists = definitions.any { it.id == definition.id }
    require(exists || definitions.count { it.kind == definition.kind } < LedgerMaxDefinitions) {
        "too many ledger definitions"
    }
    return copy(
        definitions = if (exists) {
            definitions.map { if (it.id == definition.id) definition else it }
        } else {
            definitions + definition.copy(
                sortOrder = if (definition.sortOrder == 0) {
                    (definitions.maxOfOrNull { it.sortOrder } ?: 0) + 1
                } else {
                    definition.sortOrder
                },
            )
        },
    )
}

/** 新增一条记录（金额必须非负；语义校验由 [validateEntry] 负责）。 */
fun LedgerConfig.addEntry(entry: LedgerEntry): LedgerConfig {
    require(entry.amountMinor >= 0) { "ledger amount must be non-negative" }
    return copy(entries = entries + entry)
}

/** 更新一条记录；id 不存在时原样返回。 */
fun LedgerConfig.updateEntry(entry: LedgerEntry): LedgerConfig = copy(
    entries = entries.map { if (it.id == entry.id) entry else it },
)

/** 删除一条记录。 */
fun LedgerConfig.deleteEntry(entryId: String): LedgerConfig = copy(
    entries = entries.filterNot { it.id == entryId },
)

/**
 * 首装种子：一组默认分类与账户。唯一事实源在代码（照 `LinkPresets` 模式），
 * 只在库为空时 seed 一次，之后用户自由增删改（归档制）。
 */
object LedgerDefaults {

    // 种子定义的稳定 id：内置识别规则按 id 绑定分类 / 账户（用户改名不换 id）。
    // 与下方 seed 列表的前几项一一对应，由 `LedgerSeedRulesTest` 守住。
    const val ExpenseFoodId = "seed-cat-e1"
    const val ExpenseDailyId = "seed-cat-e4"
    const val AccountCashId = "seed-acc-1"
    const val AccountWechatId = "seed-acc-2"
    const val AccountAlipayId = "seed-acc-3"
    const val AccountBankId = "seed-acc-4"

    /** 种子分类（支出 / 收入分列）。 */
    val Categories: List<LedgerDefinition> = buildList {
        var order = 1
        listOf(
            "餐饮" to "restaurant",
            "交通" to "directions_bus",
            "购物" to "shopping_bag",
            "日用" to "cleaning_services",
            "居住" to "home",
            "娱乐" to "sports_esports",
            "医疗" to "local_hospital",
            "学习" to "school",
        ).forEach { (name, icon) ->
            add(
                LedgerDefinition(
                    id = "seed-cat-e$order",
                    kind = LedgerDefinitionKind.CATEGORY,
                    name = name,
                    iconKey = icon,
                    sortOrder = order,
                    direction = LedgerDirection.EXPENSE,
                ),
            )
            order++
        }
        listOf(
            "工资" to "payments",
            "理财" to "savings",
            "红包" to "redeem",
        ).forEach { (name, icon) ->
            add(
                LedgerDefinition(
                    id = "seed-cat-i$order",
                    kind = LedgerDefinitionKind.CATEGORY,
                    name = name,
                    iconKey = icon,
                    sortOrder = order,
                    direction = LedgerDirection.INCOME,
                ),
            )
            order++
        }
    }

    /** 种子账户。 */
    val Accounts: List<LedgerDefinition> = listOf(
        seedAccount("现金", "payments", LedgerAccountType.CASH, 1),
        seedAccount("微信", "account_balance_wallet", LedgerAccountType.OTHER, 2),
        seedAccount("支付宝", "account_balance_wallet", LedgerAccountType.OTHER, 3),
        seedAccount("银行卡", "credit_card", LedgerAccountType.BANK, 4),
    )

    /** 首装完整配置（定义 + 空条目）。 */
    fun seed(): LedgerConfig = LedgerConfig(
        definitions = Categories + Accounts,
        entries = emptyList(),
    )

    private fun seedAccount(
        name: String,
        iconKey: String,
        type: LedgerAccountType,
        order: Int,
    ) = LedgerDefinition(
        id = "seed-acc-$order",
        kind = LedgerDefinitionKind.ACCOUNT,
        name = name,
        iconKey = iconKey,
        sortOrder = order,
        accountType = type,
    )
}
