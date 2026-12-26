# :feature:records — 待办 / 记录项 / 记账

模块契约在 `docs/architecture.md` §11.4（记录项）、§11.5（记账判据）、§11.6（模块归属）、§11.7（笔记域）与 `docs/ui-guidelines.md` §4.1（待办页例外）、§4.1.1（记录中心硬规则）；本页放记账域的字段、页面与规则细节；笔记域见 `:feature:notes`。

## 职责

三个记录功能（待办 / 记录项 / 记账）的唯一实现（笔记域已抽到 `:feature:notes`）：域门面 + 页面 + 提醒调度 + 记录中心页。记录项与记账均为 Room（`:core:data` 的 `entries/`、`ledger/`），**模块自身不持有持久化**。

## 公开入口（规范点名的契约；签名以源码为准）

| 入口 | 作用 |
|---|---|
| `TodoCenter` / `EntryCenter` / `LedgerCenter` | 各域门面（记账门面签名不绑定 Room） |
| `LedgerStats` / `LedgerConfig`（纯函数，`:core:config`） | 统计、配置校验 |
| `LedgerCsv`（纯函数，本模块 `ledger/`） | CSV 编解码 |
| `TodoQuadrant`（纯函数，`:core:config`） | 重要性 × 紧迫性投影；列表与矩阵的唯一分组来源 |
| `EntryConfig` / `EntryStats` / `EntryScore`（纯函数，`:core:config`） | 统一记录项模型（事件日志）+ 派生统计 / 强度 EMA 评分 |
| `LedgerWritePort` | `:service` 写入记账的契约（实现 `LedgerWriteClient` 在 `:core:data`） |
| `HabitGridGeometry` / `HabitDayVisual` / `HabitHeatmapGeometry` | 记录项点阵 / 热力图几何，面板部件与桌面部件共用 |
| `TodoReminderFormat` / `SnoozeDurationDialog` / `rememberTodayEpochDay` | 记录共用件（面板与桌面部件复用） |

依赖：`core:*`、`:ui:design`、`:feature:actions`（图标选择）、`:capability:notify`。被 `gridpanel` / `widget` / `picker` 依赖；**不得反向依赖 gridpanel**。

## 相关门禁（登记在 architecture §14.1）

`RecordsBoundaryTest`、`RecordsStorageBoundaryTest`、`EntryConfigTest` / `EntryGroupsTest` / `EntrySemanticsTest` / `EntryAggregateTest` / `EntryReviewTest` / `EntryLowerIsBetterTest` / `EntryCountTimesTest`、`RecordGridTest` / `RecordCenterLayoutGateTest` / `EntryWriteSinglePortTest` / `EntryCountTimesGateTest` / `EntryBatchRecordGateTest`、`TrendFieldsTest` / `TrendStatsTest` / `TrendCompareTest` / `TrendFormulaTest` / `TrendChartGeometryTest`、`Ledger*Test`（统计 / 搜索 / 调整 / 配置 / 金额输入 / 条目 / 写入端口 / CSV / 种子规则）、`TodoQuadrantTest` / `TodoViewSingleSourceTest`、`HabitScoreTest` / `HabitStatsTest`、`EntryNoteBridgeTest`、`NoteConfigTest`、`MainActivityClassNameTest`、`LegacyTypeReferenceGateTest`。

## 待办（优先级 / 截止日 / 四象限）

- **两个轴分属两个字段**：`priority`（低 / 高，默认高=重要，低=不重要）与 `dueDay`（本地 epochDay）。`reminder` 只负责通知，不再兼任截止日；旧数据用 `effectiveDueDay = dueDay ?: reminder?.day` 读时兜底，不回写。
- **象限是投影**：`todoQuadrant(todo, today)` 由两个轴派生，不落盘、不复制任务。紧迫 = 截止日 ≤ 今天。
- **两个视图同源**：待办页页头用**一个图标按钮**在「列表 / 矩阵」间切换；列表用 `groupPending`，象限投影 `quadrantTodos` 在列表页只算一次、矩阵复用同一份，都不在页面里自己排序 / 分组（门禁 `TodoViewSingleSourceTest`）。矩阵是 2×2 摘要格（计数 + 前 2 条），点象限给**同一份列表加筛选**（不是另起一页，选中整格描边 + 排序提示）；已完成用「已完成 N ›」回列表；卡片第二行把截止日 / 优先级 / 提醒合成一条可换行的 meta 行，点卡统一打开编辑详情（优先级 / 截止日在弹窗顶部）。
- 不做跨象限拖拽：手机 2×2 格子小，点选更好用也更好测。
- **重复任务**：`TodoItem.repeat: TodoRepeat?`（每天 / 工作日 / 每周选星期 / 每月选日；`already normalized`）。完成本期 → 本期保留在已完成区并按保留天数裁剪，同时生成下一期待办（`nextOccurrenceId` 关联；到期日推进、提醒日按原偏移平移、无截止/提醒时按完成日锚定并设下一到期日）；**撤销完成**会移除刚生成的下一期并恢复本期，避免重复；提醒 / 日历同步 / 部件 / 中心页完成都走 `TodoConfig.toggleTodo` 同一入口。门禁 `TodoRepeatTest`。

## 记录项（统一 Entry 模型）

- **统一模型**：`Entry`（打卡 / 计数 / 随记三种 `EntryForm`）把旧习惯与趋势合并；`EntryEvent` 是唯一写入形态（Room `entries` / `entry_events` 两张表），撤销 = 删最后一条事件。`EntryCenter` 是唯一门面。
- **记录方式与录入方式**：`EntryForm` 只有三类（打卡 / 计数 / 随记）；计数再分**录入方式** `EntryInputMode`（直接录入 / 步进，由步长档位派生）——步进是计数的一种记法，不是一类。列表行、详情页、中心页都按记录方式分派，不各写一套；语义与可见性判据见 archive §32，规范口径见 ui-guidelines §4.1.1。
- **记一笔只有一个写入口**：`EntryCenter.record(entryId)` 按记录项自己决定写什么值（打卡 +1 / 步进 +一步）；直接录入的计数项**不自动写值**（写进去是假测量值），调用方据此打开录入弹层。页面 / 通知 / 面板 / 桌面部件全走它（门禁 `EntryWriteSinglePortTest`）。
- **计数的日聚合口径**：`Entry.dailyAggregate`（末值 / 均值 / 合计，默认末值）只对直接录入的测量值有意义；步进恒为当天增量求和，打卡恒为当天事件求和。日账本（完成 / 连击 / 强度分 / 热力图）与曲线 / 范围条 / 今日值共用 `Entry.dayValueOf` 一份投影（门禁 `EntryAggregateTest`）；`EntryConfig` 按记录项缓存日账本（门禁 `EntryLedgerCacheTest`）；「越低越好」超上限列表行显示超出上限而非普通进度。
- **回顾页**：`EntryReview` 路由 → 周 / 月两档周期；概览段（每个记录项的每日点阵）+ 流水段（跨记录项、按天分组的事件，可按记录项筛）。纯函数在 `:core:config` 的 `EntryReview.kt`（门禁 `EntryReviewTest`）。
- **打卡的「每日 N 次」**：完成判定两档 —— `EntryTarget.DONE`（一次点击即完成）/ `EntryTarget.TARGET`（每日 N 次，达标才算今天做到，未达标保留部分进度，达标后再点不再累加）。次数型一律整数展示（`Entry.isCountTarget`）；派生口径 `Entry.countTimes`。
- **补卡与记一笔同口径**：补卡 = 对那天记一笔（`EntryCenter.record(entryId, day = day)`，+1，次数型按天钳到目标，不一次写满）；记一笔同一条写入口。
- **批量记录**：`EntryBatchRecord` 路由 → 一屏填多个**直接录入**的计数项，共用一个记录时间，保存走 `EntryCenter.addEvents` 一次事务落盘（门禁 `EntryBatchRecordGateTest`）。
- **派生统计**：`dayLedger` 把事件折成逐日 `checks` / `counts`，口径与旧习惯 `Loop Habit Tracker EMA` 一致（`EntryScore` / `EntryStats`）：连击、强度分 `scoreOf`、完成率、点阵 `lastNDaysDotsOf`、记数序列 `dailySeriesOf`、随记时间轴 `timelineOf`。数量型详情页的曲线与范围条消费 `Entry.dailyTotalsOf`（步进 = 当天增量求和、负向修正抵扣；记数 = 当天最后一条）。
- **撤销口径单源**：撤销某天 = 删该记录项当天全部事件（一个记录项只有一种语义，事件不跨语义），实现是 `EntryCenter.clearDay`，列表 / 中心页 / 详情页共用。
- **记数多字段**：`Entry.effectiveFields` 支持 1..4 测量字段 + 0..2 派生字段（`EntryField`，公式口径 `{f1}-{f2}`，`evaluateEntryFormula` / `checkEntryFormula`）；`Entry.samplesFor` 投影成 `EntrySample` 供曲线 / 统计 / 对比。
- **提醒**：`RecordReminders` 是统一入口（`startObserving` / `rescheduleAll`）；`reminder/entry/EntryReminderScheduler` 基于 `EntryCenter.config` 的 `Entry` 日程重排（纯时间策略在 `EntryReminderPolicy`），`EntryReminderNotifier` 负责通知语义；通知「+1」写 `EntryCenter.addEvent`。与待办提醒共用 `ReminderEngine`（生命周期 / 串行锁）、`ReminderAlarms`（闹钟与 PendingIntent）与 `ReminderNotifications`（LunoNotifier 投递 / 互斥计时）。
- **提醒身份**：接收器为 `reminder/entry/EntryReminderReceiver`，action 字符串、SharedPreferences 文件名与键统一 `ENTRY_REMINDER*` / `entry_reminder_state` 命名；不再为旧版本闹钟 / 通知保留历史身份。
- **与笔记互转（双模型不变）**：随记详情卡「展开为笔记」经 `NotesCenter.saveNote` 新建笔记（标题 = 记录项名）；顶栏「从笔记导入」选现有笔记，经 `noteToEntryImport`（纯函数：标题与正文空行拼接、超 `EntryMaxTextLength` 截断并提示）追加为当前记录项的一条 `EntryEvent`，只走既有 `records → notes` 单向依赖。
- **随记详情（左侧竖线时间轴）**：`EntryNoteDetail` 用一条左侧竖线时间轴——**每条随记一个节点**、去卡片纯文字（时间 + 正文 + 标签 + 「展开为笔记」）；按时间**升序**（最旧在上），进页默认滚到底部（最新处）；竖直间距按时间差非均匀：`≤1h` 最紧、`1h–8h` 渐大、`≥8h`（含跨天）压成同一固定短间距（「空时间压短」）；跨天处插一个日期小标签，同日只显示 `HH:mm`。点条编辑、长按删除 + 撤销、标签过滤保持不变。
- **归档**：`Entry.archived` 保留历史事件；归档项不进中心 / 回顾 / 提醒 / 部件候选，列表页「已归档」只读分组，编辑页可取消归档；归档项拒绝新写入（`EntryCenter.record` / `addEvent`）。
- **模板与打卡备注**：`entryTemplates`（喝水 / 早起 / 阅读 / 体重 / 咖啡）只填新建表单；打卡备注复用 `EntryEvent.note`，详情页某天弹窗可编辑备注 / 补卡带备注，回顾流水展示 `值 · 备注`。
- **提醒按星期**：`EntryReminderTime.weekdays`（空 = 每天），策略按当天星期过滤下一触发 / 补弹（门禁 `EntryReminderWeekdayTest`）。
- **记录项 CSV**：`EntryCsv` 纯函数导出 / 导入（一行一事件），导入预览确认后补新增；已有 entryId 不覆盖定义、已有 eventId 跳过（门禁 `EntryCsvTest`）。
- **打卡频率**：`Entry.frequencyKind`：`INTERVAL`（每 N 天，沿用 `interval`）/ `WEEKLY`（每周 N 次，按自然周配额，连击按连续达成周计）/ `WEEKDAYS`（固定星期）；`EntryCalendar` 的 `habitDayState` / `currentStreak` / `longestStreak` / `habitStats` / `lastNDaysDots` 与 `EntryScore` 统一按模式计算，提醒 / 部件 / 热力图 / 编辑页同步。
- **显式跳过日与超期重排**：`EntryEvent.skip = true`（Room v8→v9 `ALTER TABLE entry_events ADD COLUMN skip` 只加列）；`EntryCenter.setDayState` 是打卡 / 跳过 / 清除的唯一编辑口（仅打卡类记录项，确定性 id 幂等；跳过日可互改为打卡或清除），详情页一天一个弹窗、列表「今日已跳过」行可直接打卡；跳过日不计完成 / 逾期 / 完成率分母、不破连击、强度分中性、不进回顾流水。每 N 天模式漏打超期则从当日重排（历史逾期日仍 OVERDUE、连击仍断，当天 DUE，后续按当天重新推算），提醒同步不再持续刷逾期。门禁 `EntryScheduleTest` / `EntryCountTimesGateTest`。
- **旧类型清零**：`HabitConfig` / `TrendConfig` / `HabitCenter` / `TrendCenter` / `RecordEntryMigration*` 已删除，`LegacyTypeReferenceGateTest` 断言全仓零引用。

## 已知债务

- 通用提醒引擎（跨功能闹钟表）未引入；出现**第二个非记录功能需要提醒**时重开评估（architecture §11.6）。
- 域门面沉入 `:core:data` 或独立契约模块属于后续优化（architecture §7.5）。
- 记账页 / 记录中心的版式规则目前没有自动门禁（ui-guidelines §4.1.1 为 `[人工]` 项）。


## 记账（原 architecture §11.5）

> 下文是从规范下沉的**原文**（2026-12）：保留事实与原因，非规范；文中的 `§` 指原规范的章节（行首 `<!-- -->` 注释标明来源文档），规范本体以 `docs/architecture.md` / `docs/ui-guidelines.md` 为准。

- **范围**：支出 + 收入流水、账户与账户间转账；金额以「分」存整数（Long），日期 epochDay（自然月口径，可补录）。不做多币种；账单导入 / 导出只走 CSV（见下），不接第三方账单格式。
- <!-- architecture -->**存储是项目首个 Room**（`androidx.room` 2.8.x + KSP，收口 `:core:data` 的 `ledger/`）：记账 5–20 条/天 ≈ 一年 5000+ 条，配置域 DataStore 的整文件重写不合适；趋势域 §11.4 的「换存储只换实现」在此兑现——门面 `LedgerCenter`（`:feature:records`，与 `TodoCenter` 同模式）签名不绑定 Room。**功能模块不持有自己的持久化**（§8.2）：Room 库在 `:core:data`。
- **单写者与跨进程写入**：Room 只在主进程打开；`:service` 的识别器经 `LedgerWritePort`（`:core:domain` 契约）写入，实现在 `:core:data` 的 `LedgerWriteClient`——主进程内直写，`:service` 里 bind 主进程 `LedgerWriteService`（AIDL，`exported=false`，不常驻）。绑定超时 / 主进程起不来时返回失败，由调用方发「自动记账失败 → 手动记一笔」通知，不静默丢。门禁：`LedgerWritePortTest`。
- **数据模型**：条目表（类型普通 / 转账、方向、金额分、分类、账户、转入账户、日期、录入时刻、备注、识别来源键）+ 定义表（分类与账户同形态共表，`kind` 区分；分类按方向分列，账户带类型与期初余额）。余额 = 期初 + 收入 − 支出 + 转入 − 转出；净资产 = 所有账户余额之和，信用卡负余额显示「待还」。删除走**归档**：`archived = true` 从选择器隐藏，旧记录与统计原样保留引用，不物理删；**已归档账户可在资产页再删除定义**——流水保留为孤儿引用（账户列留空、余额 / 净资产跳过、月收支与分类统计照常），无 schema 变更；最后一个可用账户禁止归档。
- **统计是纯函数**（`:core:domain` 的 `LedgerStats` / `LedgerConfig`）：月区间、月汇总（支出 / 收入 / 结余）、分类占比（含归档分类，跳过孤儿 id）、账户余额、净资产；**转账不计月收支与分类占比**。种子定义（分类 / 账户）唯一事实源在代码（`LedgerDefaults`，照 `LinkPresets` 模式），仅定义表为空时 seed 一次。
- <!-- architecture -->**备份**：`BackupDomain.LEDGER`（schema v2，上限比照趋势域 32MB）；恢复整域覆盖（事务），旧备份缺 LEDGER 段 = 保留本机数据；**v1 记账备份（支付方式旧模型）不拒整份备份**——旧字段丢弃、LEDGER 域回默认，其它域照常恢复（§11.2 版本纪律）。`resetAll` 回种子态。Room schema 变化只做增量 Migration（只保留最近一跳 `N-1 → N`），不做破坏性重建；更旧的库没有迁移路径。
- **账单 CSV（独立于配置备份）**：分类 / 账户管理页底部「数据」区提供 SAF 导入 / 导出，不动权限、不走配置备份链路。导出列固定为 `日期,类型,分类,账户,对方账户,金额,备注,来源ID`；导入按名称匹配分类（方向 + 名称）与账户，缺失自动建（受定义总数上限保护），带 `来源ID` 的行按「本机已有 + 同文件内已见」去重，重复导入不产生重复流水。解析是纯函数（`LedgerCsv`），先在确认框展示将导入 / 跳过 / 新建数量，确认后才写库。门禁：`LedgerCsvTest`。
- **录入与展示**：录入是底部弹层（大档）：顶部支出 / 收入 / 转账分段，中间可滚动分类（转账为转出 / 转入账户；分类按「最近用过」前置），底部固定金额 + 备注入口 + 日期 / 账户 chip + **自绘 4×4 数字键盘**（不弹系统 IME，备注仍走文本弹窗）。键盘带 `+` / `−`，可输入 `12.5+3.2-1` 这类二元加减表达式，小字显示表达式、大字显示求值结果（结果必须 > 0）；提交后保留方向 / 分类 / 账户 / 日期并清空金额与备注（「再记一笔」），只有编辑已有条目才关闭弹层。备注 chip 下方给最近 6 条非空备注标签，点按直接填入。
- **主页与二级页**：记账是主页外壳的一级 tab（替换原「习惯」tab），主页只留执行面：精简月汇总卡（月切换 = 箭头 / 点标题选月 / 卡内横滑；支出 / 收入 / 结余，点卡片除月份头控件外进入统计）+ 按天分组流水（天头带当日净额；每条流水两行排版：标题 = 分类 / 「转账」，副行 = 账户 · 备注 / 「转出 → 转入 · 备注」，金额与标题同行右对齐；行长按删除 + 撤销条）；空态给「记一笔」。**统计明细拆到二级页** `LedgerStats`（点汇总卡进入，携带当前月份）：较上月 / 日均 / 月度预算进度 + 支出 / 收入分类占比切换 + 近 6 个月支出趋势（点柱切月）。**资产入口改为页面左滑**：卡片外区域左滑超过设计系统统一的左滑阈值才提交进 `LedgerAssets`，卡片自己的横滑仍切月；内容根节点同时提供「查看资产」自定义无障碍操作作为替代入口。顶栏放搜索 / 分类两个二级入口，「记一笔」走底栏功能球（进入时按请求数打开录入弹层）。
- <!-- architecture -->**搜索是页内展开态**：顶栏搜索按钮把顶栏切换成搜索态（顶栏不组合、语义一并移除），内容层给固定搜索胶囊 + 筛选行（全部 / 支出 / 收入 / 转账、本月 / 全部月份、分类、账户）+ 按天分组结果与笔数 / 收支合计；退出走胶囊取消或系统返回，关搜索时键盘按 §3.2 的「节点保留到 `imeVisible=false`」收口。匹配范围（备注 / 分类名 / 账户名 / 转入账户 / 金额文本）与筛选是 `:core:domain` 纯函数，可跨月查。
- **资产与余额调整**：资产页展示净资产与按类型分组的账户余额，账户行进 `LedgerAccountDetail`：当前余额（信用卡负余额「待还」）、本月收入 / 支出 / 转入 / 转出、该账户全部流水、账户编辑（名字 / 图标 / 类型；期初余额不在此改）与「调整余额」。归档账户在资产页可恢复，也可删除定义（流水保留、账户不再显示）。调整是一个纯函数计划：目标高于当前记收入、低于记支出、相等不生成；落到普通 `NORMAL` 条目，分类用固定 id 的预留「余额调整」收入 / 支出分类（首次调整时创建，已存在则复用并取消归档），因此调整会计入月收支、分类占比与预算。调整后的账户余额 = 期初 + 收入 − 支出 + 转入 − 转出，与既有口径一致。
- <!-- architecture -->**月度预算**存 `AdvancedSettings.ledgerBudget`（key `yyyy-MM`，金额分），不落记账 Room 表，随备份域带走；单月独立，未设预算时给入口而不是画 0%。记录中心只放只读聚合卡（快记 = 切到记账 tab 并直接开弹层）。记账不是 Action（§1.3 配置写入语义），不进 Dispatcher。
- <!-- architecture -->**规则识别写入**：复用识别器（§3.4）的规则表，新增 `RecognitionOutput.Ledger` 输出（方向 / 分类 / 账户 / 金额捕获 / 备注模板 / 落地方式）。落地方式三档：直接写入、胶囊确认、通知确认；胶囊 / 通知确认可选点击后直接记账或打开「记一笔」录入页（打开路径不要求金额 / 分类 / 账户，缺省在录入页补）。新规则默认胶囊 + 仅通知 / 剪贴板来源，情景识别需显式勾选。金额取正则第 1 个捕获组，条目 id 由「规则 + 来源键 + 命中值」确定性派生，重复通知 / 剪贴板轮询不会重复记账；分类 / 账户失效时不写入并发失败通知（通知带「手动记一笔」，草稿经 `LedgerDraftInbox` 进录入弹层），失败码映射成本地化文案再展示。**内置常用规则随 seed 下发**（微信 / 支付宝 / 银行卡消费，绑定种子分类 / 账户 id；通用金额默认关闭），编辑页不再有「使用预设」下拉——预设只有 seed 一份事实源（`RecognitionDefaults.ledgerPresets`），老用户从「导入常用规则」补。门禁：`LedgerEntryBuilderTest` / `RecognitionDeliveryTest` / `RecognitionExecutorTest` / `RecognitionLedgerSpecTest` / `RecognitionActionsTest` / `LedgerSeedRulesTest`。

## 周期记账与分类预算

- **周期记账**：周期规则 `LedgerRecurrence`（每天 / 每周 / 每月 / 每年，起始日 + 可选结束日 + 启用 + `nextEpochDay` 游标）存 Room `ledger_recurrences`（v7→v8 增量迁移只加表）；`LedgerConfig.recurrences` 随 LEDGER 备份域走。入口：记一笔弹层「重复」chip 新建规则（首期即当前条目，下一期从当前发生日推进）；管理在「周期与预算」页（停用 / 编辑金额备注周期 / 删除规则，不删已生成流水）。补生成纯函数 `materializeLedgerRecurrences`：确定性 id + 游标推进 + 单次上限 + 超结束日自动停用；进入记账 / 配置订阅时事务惰性补齐。门禁 `LedgerRecurrenceTest` / `LedgerRecurrenceDraftTest`。
- **分类预算**：`LedgerBudgetSettings.categoryLimits`（分类 id → 每月限额，分）与月总预算并列，存 AdvancedSettings 随备份走；`LedgerConfig.categoryBudgetProgress` 只算当月普通支出（转账 / 收入 / 跨月不计，归档分类参与），统计页展示进度与超支，「周期与预算」页设 / 清。门禁 `LedgerCategoryBudgetTest`。
