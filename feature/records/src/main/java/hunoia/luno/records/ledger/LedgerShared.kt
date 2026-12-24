package hunoia.luno.records.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.LedgerCategoryShare
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerRecurrenceUnit
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.tnum
import hunoia.luno.ui.theme.trackSurfaceColor
import java.time.LocalDate
import java.time.YearMonth

/** 记账卡片内的一次性几何：进度轨 / 图标 / 明细条。 */
private val LedgerProgressHeight = 6.dp
private val LedgerAccountIconSize = 18.dp
private val LedgerDetailBarHeight = 4.dp

/**
 * 记账页共用的展示件：金额 / 日期格式、流水行、分类占比行、预算进度与月份头。
 *
 * 主页、统计页、账户详情页共用同一份，避免三处各画一套金额与行语义。
 */

/**
 * 分金额的装箱。
 *
 * Kotlin 2.4 的 inliner 在把内联组合 lambda 里的裸 `Long` 捕获（JVM 双槽）参数
 * 映射回调用方时抛 `Parameters.getParameterByDeclarationSlot` NPE。`section` 这类
 * 内联 DSL 的分区体里只捕获对象、把 Long 读进对象再传，绕开该编译期缺陷。
 */
internal data class LedgerMinor(val value: Long)

/** 分 → 「1234.56」：个人记账量级不加千分位，保留两位小数。 */
fun formatMinorAmount(minor: Long): String {
    val negative = minor < 0
    val abs = if (negative) -minor else minor
    val text = "${groupThousands(abs / 100)}.${(abs % 100).toString().padStart(2, '0')}"
    return if (negative) "-$text" else text
}

/** 整数部分加千分位：`1234567` → `1,234,567`。 */
private fun groupThousands(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val sb = StringBuilder()
    var count = 0
    var i = digits.length - 1
    while (i >= 0) {
        sb.append(digits[i])
        count++
        if (count % 3 == 0 && i != 0) sb.append(',')
        i--
    }
    return sb.reverse().toString()
}

/** 等宽数字（tabular figures），金额纵向对齐。 */

/** 支出语义色（主题双色：支出=主色）。 */
@Composable
internal fun ledgerExpenseColor(): Color = MaterialTheme.colorScheme.primary

/** 收入语义色（主题双色：收入=次色）。 */
@Composable
internal fun ledgerIncomeColor(): Color = MaterialTheme.colorScheme.tertiary

/** 月份标题：「2026年12月」/「Dec 2026」，走资源避免中英混排。 */
@Composable
fun monthTitle(month: YearMonth): String = stringResource(R.string.ledger_month_title, month.year, month.monthValue)

/**
 * 日期分组头（@Composable：「今天」需要 stringResource，星期取当前 locale）。
 *
 * [withYear] 为 true 且不是今天时改用带年份的资源；搜索跨月，跨年同一天靠它区分。
 */
@Composable
fun formatDayHeader(date: LocalDate, withYear: Boolean = false): String {
    if (date == LocalDate.now()) return stringResource(R.string.ledger_today)
    // 走 LocalLocale（可观察）而不是 Locale.getDefault()：切系统语言时分组头跟着重排。
    val weekday = date.dayOfWeek.getDisplayName(
        java.time.format.TextStyle.SHORT,
        LocalLocale.current.platformLocale,
    )
    return if (withYear) {
        stringResource(R.string.ledger_day_header_year, date.year, date.monthValue, date.dayOfMonth, weekday)
    } else {
        stringResource(R.string.ledger_day_header, date.monthValue, date.dayOfMonth, weekday)
    }
}

/** 日期短标签（录入页 chip）：「11月30日」/「Nov 30」。 */
@Composable
fun formatShortDate(date: LocalDate): String = stringResource(R.string.ledger_date_short, date.monthValue, date.dayOfMonth)

/** 比例 →「+12.3%」/「-4.0%」（保留一位小数，带正负号）。 */
internal fun formatPercent(fraction: Float): String {
    val pct = fraction * 100f
    val sign = if (pct > 0f) {
        "+"
    } else if (pct < 0f) {
        "-"
    } else {
        ""
    }
    val abs = kotlin.math.abs(pct)
    return sign + String.format(java.util.Locale.ROOT, "%.1f", abs) + "%"
}

/** 月份头：上一月 / 标题（点按选月）/ 下一月。 */
@Composable
internal fun LedgerMonthHeader(
    month: YearMonth,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PressIconButton(onClick = onPrev) {
            Icon(
                imageVector = LunoIcons.ChevronRight.vector,
                contentDescription = stringResource(R.string.ledger_month_prev),
                modifier = Modifier.rotate(180f),
            )
        }
        Text(
            text = monthTitle(month),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .pressClickable(onClick = onPick),
        )
        PressIconButton(onClick = onNext) {
            Icon(
                imageVector = LunoIcons.ChevronRight.vector,
                contentDescription = stringResource(R.string.ledger_month_next),
            )
        }
    }
}

/** 三联金额（支出 / 收入 / 结余）：三格同字号，主次只靠颜色 / 字重区分。 */
@Composable
internal fun LedgerAmount(
    label: String,
    minor: Long,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    color: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val valueStyle = MaterialTheme.typography.titleMedium.let {
        if (emphasized) it.copy(fontWeight = FontWeight.SemiBold) else it
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Text(
            text = formatMinorAmount(minor),
            style = valueStyle.tnum(),
            color = when {
                minor < 0 -> scheme.error
                color != null -> color
                else -> scheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 预算进度：已设预算画进度条 + 剩余/超支；未设则给「设预算」入口。 */
@Composable
internal fun LedgerBudgetBlock(
    expenseMinor: Long,
    budgetMinor: Long?,
    onEditBudget: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (budgetMinor == null || budgetMinor <= 0L) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.ledger_budget_unset),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            PressTextButton(onClick = onEditBudget) {
                Text(stringResource(R.string.ledger_budget_set))
            }
        }
        return
    }
    val used = expenseMinor.coerceAtLeast(0L)
    val fraction = (used.toFloat() / budgetMinor.toFloat()).coerceIn(0f, 1f)
    val over = used > budgetMinor
    val remaining = budgetMinor - used
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = stringResource(R.string.ledger_budget_label, formatMinorAmount(budgetMinor)),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (over) {
                stringResource(R.string.ledger_budget_over, formatMinorAmount(-remaining))
            } else {
                stringResource(R.string.ledger_budget_left, formatMinorAmount(remaining))
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (over) scheme.error else ledgerIncomeColor(),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(LedgerProgressHeight)
            .clip(CapsuleShape)
            .background(trackSurfaceColor())
            .pressClickable(onClick = onEditBudget),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(LedgerProgressHeight)
                .clip(CapsuleShape)
                .background(if (over) scheme.error else scheme.primary),
        )
    }
}

/** 细进度条（预算 / 分类预算共用）：超支用 error 色。 */
@Composable
internal fun LedgerBudgetBar(
    fraction: Float,
    over: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LedgerProgressHeight)
            .clip(CapsuleShape)
            .background(trackSurfaceColor()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(LedgerProgressHeight)
                .clip(CapsuleShape)
                .background(if (over) scheme.error else scheme.primary),
        )
    }
}

/** 分类占比展示行（已把前 5 + 「其他」聚合好；UI 只负责画）。 */
internal data class LedgerShareRowData(
    val key: String,
    val name: String,
    val icon: Any,
    val amountMinor: Long,
    val fraction: Float,
)

/** 最多展示 [ShareMaxRows] 行；超出时前 N-1 条 + 「其他」聚合，避免静默丢弃尾部金额。 */
internal const val ShareMaxRows = 6

internal fun buildShareRows(shares: List<LedgerCategoryShare>, otherLabel: String): List<LedgerShareRowData> {
    if (shares.size <= ShareMaxRows) {
        return shares.map {
            LedgerShareRowData(
                key = it.definition.id,
                name = it.definition.name,
                icon = ledgerIcon(it.definition),
                amountMinor = it.amountMinor,
                fraction = it.fraction,
            )
        }
    }
    val top = shares.take(ShareMaxRows - 1)
    val rest = shares.drop(ShareMaxRows - 1)
    val otherAmount = rest.sumOf { it.amountMinor }
    val otherFraction = rest.fold(0f) { acc, share -> acc + share.fraction }
    return top.map {
        LedgerShareRowData(
            key = it.definition.id,
            name = it.definition.name,
            icon = ledgerIcon(it.definition),
            amountMinor = it.amountMinor,
            fraction = it.fraction,
        )
    } + LedgerShareRowData(
        key = "__other__",
        name = otherLabel,
        icon = LunoIcons.Category,
        amountMinor = otherAmount,
        fraction = otherFraction,
    )
}

/** 占比条配色：按行号在主题色板里循环，让各分类可区分（仍全部落在主题色系内）。 */
@Composable
internal fun ledgerShareColor(index: Int): Color {
    val s = MaterialTheme.colorScheme
    val palette = listOf(
        s.primary,
        s.tertiary,
        s.secondary,
        s.primary.copy(alpha = 0.55f),
        s.tertiary.copy(alpha = 0.55f),
        s.secondary.copy(alpha = 0.55f),
    )
    return palette[index % palette.size]
}

/** 分类占比行：图标 + 名称 + 金额 + 占比条（占比条不是交互组件，无点击）。 */
@Composable
internal fun LedgerShareRow(
    shape: Shape,
    name: String,
    icon: Any,
    amountMinor: Long,
    fraction: Float,
    barColor: Color,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.pressClickable(onClick = onClick) else Modifier)
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val render = ledgerIconRender(icon)
                Icon(
                    imageVector = render.vector,
                    contentDescription = null,
                    tint = render.tint(scheme.onSurfaceVariant),
                    modifier = Modifier.size(LedgerAccountIconSize),
                )
                Spacer(Modifier.width(CardInnerSpacing))
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatMinorAmount(amountMinor),
                    style = MaterialTheme.typography.bodyMedium.tnum(),
                    color = scheme.onSurface,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LedgerDetailBarHeight)
                    .clip(CapsuleShape)
                    .background(trackSurfaceColor()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                        .height(LedgerDetailBarHeight)
                        .clip(CapsuleShape)
                        .background(barColor),
                )
            }
        }
    }
}

/**
 * 一条流水：分类/转账图标 + 两行摘要 + 金额。点按编辑，长按删除。
 *
 * 标题 = 分类名 / 「转账」；副行 = 备注（左）+ 账户（右，转账为「转出 → 转入」）。
 * 金额与标题同行右对齐，避免所有信息挤在一行。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LedgerEntryRow(
    shape: Shape,
    entry: LedgerEntry,
    config: LedgerConfig,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val category = config.categoryById(entry.categoryId)
    val account = config.accountById(entry.accountId)
    val transferTo = config.accountById(entry.transferAccountId)
    val title = if (entry.isTransfer) {
        stringResource(R.string.ledger_transfer)
    } else {
        category?.name ?: stringResource(R.string.ledger_category)
    }
    val note = entry.note.takeIf { it.isNotBlank() }
    val accountText = if (entry.isTransfer) {
        buildString {
            append(account?.name ?: stringResource(R.string.ledger_account))
            append(" → ")
            append(transferTo?.name ?: stringResource(R.string.ledger_account))
        }
    } else {
        account?.name.orEmpty()
    }
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (entry.isTransfer) {
                Icon(
                    imageVector = rememberIconVector(LunoIcons.SwapHoriz),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            } else {
                val render = category?.let { ledgerIconRender(ledgerIcon(it)) } ?: ledgerIconRender(LunoIcons.Category)
                Icon(
                    imageVector = render.vector,
                    contentDescription = null,
                    tint = render.tint(scheme.onSurfaceVariant),
                )
            }
            Spacer(Modifier.width(RowLeadingGap))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SegmentedGap),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (entry.isTransfer) {
                            formatMinorAmount(entry.amountMinor)
                        } else {
                            (if (entry.direction == LedgerDirection.EXPENSE) "−" else "+") +
                                formatMinorAmount(entry.amountMinor)
                        },
                        style = MaterialTheme.typography.titleSmall.tnum(),
                        color = when {
                            entry.isTransfer -> scheme.onSurfaceVariant
                            entry.direction == LedgerDirection.EXPENSE -> ledgerExpenseColor()
                            else -> ledgerIncomeColor()
                        },
                        maxLines = 1,
                    )
                }
                if (note != null || accountText.isNotBlank()) {
                    // 备注靠左、账户靠右：两个等宽槽位，账户永远贴右边，备注长了在自己半格里省略。
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        Text(
                            text = note.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = accountText,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** 周期记账周期的文案（录入 chip / 规则列表 / 统计共用）。 */
@Composable
internal fun ledgerRepeatLabel(unit: LedgerRecurrenceUnit): String = stringResource(
    when (unit) {
        LedgerRecurrenceUnit.DAILY -> R.string.ledger_repeat_daily
        LedgerRecurrenceUnit.WEEKLY -> R.string.ledger_repeat_weekly
        LedgerRecurrenceUnit.MONTHLY -> R.string.ledger_repeat_monthly
        LedgerRecurrenceUnit.YEARLY -> R.string.ledger_repeat_yearly
    },
)
