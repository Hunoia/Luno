package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.util.UUID

/** 记账金额以「分」为单位存整数（Long），展示层负责格式化；杜绝浮点累计误差。 */
const val LedgerMaxNoteLength = 200

/** 分类 / 支付方式名称长度上限。 */
const val LedgerDefinitionNameMaxLength = 20

/** 分类 / 支付方式数量上限：个人记账够用，防导入膨胀。 */
const val LedgerMaxDefinitions = 64

/** 记账方向：支出 / 收入。 */
@Serializable
@Keep
enum class LedgerDirection {
    EXPENSE,
    INCOME,
}

/** 定义类型：分类 / 支付方式。 */
@Serializable
@Keep
enum class LedgerDefinitionKind {
    CATEGORY,
    PAYMENT,
}

/**
 * 分类或支付方式的定义（同形态共模型，[kind] 区分）。
 *
 * 删除走**归档**：`archived = true` 后不再出现在选择器，旧记录与统计原样保留引用，
 * 不物理删除（用户已确认的语义）。[direction] 只对分类有意义（收入 / 支出分列），
 * 支付方式恒为 null（两个方向都可选）。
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
    /** 分类所属方向；支付方式恒为 null。 */
    val direction: LedgerDirection? = null,
) {
    val isCategory: Boolean get() = kind == LedgerDefinitionKind.CATEGORY
    val isPayment: Boolean get() = kind == LedgerDefinitionKind.PAYMENT
}

/**
 * 一条记账记录。金额以「分」存（恒 >= 0，方向由 [direction] 表达）；
 * 日期按 epochDay 存（自然月口径），可补录；[createdAtMillis] 是列表内的稳定排序键。
 */
@Serializable
@Keep
data class LedgerEntry(
    val id: String = UUID.randomUUID().toString(),
    val direction: LedgerDirection,
    /** 金额，单位「分」，恒 >= 0。 */
    val amountMinor: Long,
    val categoryId: String,
    /** 支付方式 id；可空（记的时候不选）。 */
    val paymentMethodId: String? = null,
    /** 发生日期（epochDay），可补录。 */
    val occurredEpochDay: Long,
    /** 录入时刻（毫秒），同日内稳定排序键。 */
    val createdAtMillis: Long = System.currentTimeMillis(),
    val note: String = "",
)

/** 记账数据域：定义（分类 + 支付方式）+ 条目。 */
@Serializable
@Keep
data class LedgerConfig(
    val definitions: List<LedgerDefinition> = emptyList(),
    val entries: List<LedgerEntry> = emptyList(),
) {
    /** 未归档分类（按方向过滤，选择器用），sortOrder 稳定排序。 */
    fun activeCategories(direction: LedgerDirection): List<LedgerDefinition> = definitions
        .filter { it.isCategory && !it.archived && it.direction == direction }
        .sortedBy { it.sortOrder }

    /** 未归档支付方式（选择器用，「不填」由 UI 单独提供）。 */
    fun activePayments(): List<LedgerDefinition> = definitions
        .filter { it.isPayment && !it.archived }
        .sortedBy { it.sortOrder }

    fun categoryById(id: String): LedgerDefinition? = definitions.firstOrNull { it.id == id && it.isCategory }

    fun paymentById(id: String?): LedgerDefinition? = id?.let { pid -> definitions.firstOrNull { it.id == pid && it.isPayment } }
}

/** 归档分类 / 支付方式（从选择器隐藏，不改旧记录与统计）。 */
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

/** 新增一条记录（金额必须非负）。 */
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
 * 首装种子：一组默认分类与支付方式。唯一事实源在代码（照 `LinkPresets` 模式），
 * 只在库为空时 seed 一次，之后用户自由增删改（归档制）。
 */
object LedgerDefaults {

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

    /** 种子支付方式。 */
    val Payments: List<LedgerDefinition> = listOf(
        seedPayment("现金", "payments", 1),
        seedPayment("微信", "account_balance_wallet", 2),
        seedPayment("支付宝", "account_balance_wallet", 3),
        seedPayment("银行卡", "credit_card", 4),
    )

    /** 首装完整配置（定义 + 空条目）。 */
    fun seed(): LedgerConfig = LedgerConfig(
        definitions = Categories + Payments,
        entries = emptyList(),
    )

    private fun seedPayment(
        name: String,
        iconKey: String,
        order: Int,
    ) = LedgerDefinition(
        id = "seed-pay-$order",
        kind = LedgerDefinitionKind.PAYMENT,
        name = name,
        iconKey = iconKey,
        sortOrder = order,
        direction = null,
    )
}
