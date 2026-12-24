package hunoia.luno.config.model.records

import androidx.annotation.Keep

/** 新建记录项的预设模板（字段值与 `Entry` 完全同形；只作表单初始值，保存仍走正常编辑流程）。 */
@Keep
data class EntryTemplate(
    val key: String,
    val entry: Entry,
)

/**
 * 内置记录项模板：喝水 / 早起 / 阅读 / 体重 / 咖啡。
 *
 * 名称与单位是可编辑的初始值（默认中文），UI 按 [EntryTemplate.key] 可替换本地化展示名。
 */
val entryTemplates: List<EntryTemplate> = listOf(
    EntryTemplate(
        key = "water",
        entry = Entry(
            name = "喝水",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 2000.0,
            unit = "ml",
            decimals = 0,
            goalDirection = EntryGoalDirection.HIGHER_IS_BETTER,
            dailyAggregate = EntryDailyAggregate.Sum,
        ),
    ),
    EntryTemplate(
        key = "wake",
        entry = Entry(
            name = "早起",
            form = EntryForm.CHECK,
            target = EntryTarget.DONE,
        ),
    ),
    EntryTemplate(
        key = "reading",
        entry = Entry(
            name = "阅读",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 30.0,
            unit = "分钟",
            decimals = 0,
            goalDirection = EntryGoalDirection.HIGHER_IS_BETTER,
            steps = listOf(EntryStep(15.0)),
            allowNegative = false,
        ),
    ),
    EntryTemplate(
        key = "weight",
        entry = Entry(
            name = "体重",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 62.5,
            unit = "kg",
            decimals = 1,
            goalDirection = EntryGoalDirection.LOWER_IS_BETTER,
        ),
    ),
    EntryTemplate(
        key = "coffee",
        entry = Entry(
            name = "咖啡",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 3.0,
            unit = "杯",
            decimals = 0,
            goalDirection = EntryGoalDirection.LOWER_IS_BETTER,
            steps = listOf(EntryStep(1.0)),
        ),
    ),
)
