# :feature:records — 待办 / 习惯 / 趋势 / 记账 / 笔记

模块契约在 `docs/architecture.md` §11.4（趋势）、§11.5（记账判据）、§11.6（模块归属）、§11.7（笔记域）与 `docs/ui-guidelines.md` §4.1（待办页例外）、§4.1.1（记录中心硬规则）；本页放记账 / 笔记域的字段、页面与规则细节。

## 职责

五个记录功能（待办 / 习惯 / 趋势 / 记账 / 笔记）的唯一实现：域门面 + 页面 + 提醒调度 + 记录中心页。存储在 `:core:data`（记账 / 笔记为 Room），**模块自身不持有持久化**。

## 公开入口（规范点名的契约；签名以源码为准）

| 入口 | 作用 |
|---|---|
| `TodoCenter` / `HabitCenter` / `LedgerCenter` / `NotesCenter` | 各域门面（记账 / 笔记门面签名不绑定 Room） |
| `LedgerStats` / `LedgerConfig` / `LedgerCsv`（纯函数，`:core:domain`） | 统计、配置校验、CSV 编解码 |
| `LedgerWritePort` | `:service` 写入记账的契约（实现 `LedgerWriteClient` 在 `:core:data`） |
| `HabitGridGeometry` / `HabitDayVisual` / `HabitHeatmapGeometry` | 习惯点阵 / 热力图几何，面板部件与桌面部件共用 |
| `TodoReminderFormat` / `SnoozeDurationDialog` / `rememberTodayEpochDay` | 记录共用件（面板与桌面部件复用） |

依赖：`core:*`、`:ui:design`、`:feature:actions`（图标选择）、`:capability:notify`。被 `gridpanel` / `widget` / `picker` 依赖；**不得反向依赖 gridpanel**。

## 相关门禁（登记在 architecture §14.1）

`RecordsBoundaryTest`、`RecordsStorageBoundaryTest`、`TrendFieldsTest` / `TrendStatsTest` / `TrendCompareTest` / `TrendChartGeometryTest`、`Ledger*Test`（统计 / 搜索 / 调整 / 配置 / 金额输入 / 条目 / 写入端口 / CSV / 种子规则）、`NoteConfigTest`、`MainActivityClassNameTest`。

## 已知债务

- 通用提醒引擎（跨功能闹钟表）未引入；出现**第二个非记录功能需要提醒**时重开评估（architecture §11.6）。
- 域门面沉入 `:core:data` 或独立契约模块属于后续优化（architecture §7.5）。
- 记账页 / 记录中心的版式规则目前没有自动门禁（ui-guidelines §4.1.1 标 `[待补门禁]`）。


## 笔记（规范判据见 architecture §11.7）

- **形态**：标题 + Markdown 源码正文；标题可空（列表退到正文首个非空行），正文整体存取，不做分段。Markdown 解析用 commonmark-java（表格 / 删除线 / 任务列表 / 裸链接扩展），解析与渲染只在 `note/markdown/`；实时预览是显示层 `OutputTransformation`，不改写存储文本。
- **存储**：与记账共用同一个 Room 库（`LedgerDatabase`，schema v3 起含 `notes` 表）。`Note` / `NoteConfig` 在 `:core:domain` 的 `config.model.records`；`NoteEntity` / `NoteDao` / `NotesRepository` 在 `:core:data` 的 `notes/`。**功能模块不持有持久化**。
- **门面**：`NotesCenter`（`:feature:records` 的 `domain/`）。`saveNote(noteId, title, body)` 负责时间戳（新建 `createdAt = updatedAt = now`）、归一化（trim + 标题 200 / 正文 10 万字上限）与空内容拒写；`setArchived` 幂等。容量闸 `NoteMaxCount = 5000`（含归档）。
- **删除走归档**：卡片长按 = 归档 + 4s 撤销条；编辑页顶栏 ⋮ 归档（二次确认）。归档页（笔记 tab 顶栏入口）只读列出、逐条恢复；第一版不做批量恢复与物理删除。
- **页面**：笔记是主页一级 tab（**双列瀑布流**，按最近更新倒序；卡片 = 标题最多两行 + Markdown 纯文本预览最多六行 + 时间置底，高度随内容错落），空态给「写笔记」，底栏功能球新建；编辑页是二级整页（大量长文不进弹层），标题 / 正文走 `LunoCardInput`，**自动保存**（400ms 防抖，返回 / 系统返回 / onStop 先 flush，无保存按钮；空内容不落库）。编辑页顶栏切换**源码 / 实时预览 / 阅读**三视图（默认实时预览；源码与实时预览可编辑，阅读只读渲染标题 / 列表 / 任务 / 引用 / 代码块 / 表格，链接经 `:core:bridge` 打开）；正文输入框 trailing 提供 Markdown 格式插入。单条正文超过 2 万字时实时预览不做标记隐藏（避免逐键解析争帧），阅读模式不受影响。记录中心给只读聚合卡（条数 + 最近更新）。
- **备份**：`BackupDomain.NOTES`（`notesConfig` 段，上限 32MB）；恢复整域覆盖，缺段保留本机数据，`resetAll` 回空库。恢复链路与记账同型（`BackupSections` 的段描述符，不另写分发）。
- **识别器**：第一版不接识别写入（记账的 `RecognitionOutput` 不扩展到笔记）；出现「剪贴板 / 通知一键存为笔记」的需求时再开。

## 记账（原 architecture §11.5）

> 下文是从规范下沉的**原文**（2026-12）：保留事实与原因，非规范；文中的 `§` 指原规范的章节（行首 `<!-- -->` 注释标明来源文档），规范本体以 `docs/architecture.md` / `docs/ui-guidelines.md` 为准。

- **范围**：支出 + 收入流水、账户与账户间转账；金额以「分」存整数（Long），日期 epochDay（自然月口径，可补录）。不做多币种；账单导入 / 导出只走 CSV（见下），不接第三方账单格式。
- <!-- architecture -->**存储是项目首个 Room**（`androidx.room` 2.8.x + KSP，收口 `:core:data` 的 `ledger/`）：记账 5–20 条/天 ≈ 一年 5000+ 条，配置域 DataStore 的整文件重写不合适；趋势域 §11.4 的「换存储只换实现」在此兑现——门面 `LedgerCenter`（`:feature:records`，与 `TodoCenter` 同模式）签名不绑定 Room。**功能模块不持有自己的持久化**（§8.2）：Room 库在 `:core:data`。
- **单写者与跨进程写入**：Room 只在主进程打开；`:service` 的识别器经 `LedgerWritePort`（`:core:domain` 契约）写入，实现在 `:core:data` 的 `LedgerWriteClient`——主进程内直写，`:service` 里 bind 主进程 `LedgerWriteService`（AIDL，`exported=false`，不常驻）。绑定超时 / 主进程起不来时返回失败，由调用方发「自动记账失败 → 手动记一笔」通知，不静默丢。门禁：`LedgerWritePortTest`。
- **数据模型**：条目表（类型普通 / 转账、方向、金额分、分类、账户、转入账户、日期、录入时刻、备注、识别来源键）+ 定义表（分类与账户同形态共表，`kind` 区分；分类按方向分列，账户带类型与期初余额）。余额 = 期初 + 收入 − 支出 + 转入 − 转出；净资产 = 所有账户余额之和，信用卡负余额显示「待还」。删除走**归档**：`archived = true` 从选择器隐藏，旧记录与统计原样保留引用，不物理删；**已归档账户可在资产页再删除定义**——流水保留为孤儿引用（账户列留空、余额 / 净资产跳过、月收支与分类统计照常），无 schema 变更；最后一个可用账户禁止归档。
- **统计是纯函数**（`:core:domain` 的 `LedgerStats` / `LedgerConfig`）：月区间、月汇总（支出 / 收入 / 结余）、分类占比（含归档分类，跳过孤儿 id）、账户余额、净资产；**转账不计月收支与分类占比**。种子定义（分类 / 账户）唯一事实源在代码（`LedgerDefaults`，照 `LinkPresets` 模式），仅定义表为空时 seed 一次。
- <!-- architecture -->**备份**：`BackupDomain.LEDGER`（schema v2，上限比照趋势域 32MB）；恢复整域覆盖（事务），旧备份缺 LEDGER 段 = 保留本机数据；**v1 记账备份（支付方式旧模型）不拒整份备份**——旧字段丢弃、LEDGER 域回默认，其它域照常恢复（§11.2 版本纪律）。`resetAll` 回种子态。开发期 schema 变化走破坏性重建，不做 Room Migration。
- **账单 CSV（独立于配置备份）**：分类 / 账户管理页底部「数据」区提供 SAF 导入 / 导出，不动权限、不走配置备份链路。导出列固定为 `日期,类型,分类,账户,对方账户,金额,备注,来源ID`；导入按名称匹配分类（方向 + 名称）与账户，缺失自动建（受定义总数上限保护），带 `来源ID` 的行按「本机已有 + 同文件内已见」去重，重复导入不产生重复流水。解析是纯函数（`LedgerCsv`），先在确认框展示将导入 / 跳过 / 新建数量，确认后才写库。门禁：`LedgerCsvTest`。
- **录入与展示**：录入是底部弹层（大档）：顶部支出 / 收入 / 转账分段，中间可滚动分类（转账为转出 / 转入账户；分类按「最近用过」前置），底部固定金额 + 备注入口 + 日期 / 账户 chip + **自绘 4×4 数字键盘**（不弹系统 IME，备注仍走文本弹窗）。键盘带 `+` / `−`，可输入 `12.5+3.2-1` 这类二元加减表达式，小字显示表达式、大字显示求值结果（结果必须 > 0）；提交后保留方向 / 分类 / 账户 / 日期并清空金额与备注（「再记一笔」），只有编辑已有条目才关闭弹层。备注 chip 下方给最近 6 条非空备注标签，点按直接填入。
- **主页与二级页**：记账是主页外壳的一级 tab（替换原「习惯」tab），主页只留执行面：精简月汇总卡（月切换 = 箭头 / 点标题选月 / 卡内横滑；支出 / 收入 / 结余，点卡片除月份头控件外进入统计）+ 按天分组流水（天头带当日净额；每条流水两行排版：标题 = 分类 / 「转账」，副行 = 账户 · 备注 / 「转出 → 转入 · 备注」，金额与标题同行右对齐；行长按删除 + 撤销条）；空态给「记一笔」。**统计明细拆到二级页** `LedgerStats`（点汇总卡进入，携带当前月份）：较上月 / 日均 / 月度预算进度 + 支出 / 收入分类占比切换 + 近 6 个月支出趋势（点柱切月）。**资产入口改为页面左滑**：卡片外区域左滑超过设计系统统一的左滑阈值才提交进 `LedgerAssets`，卡片自己的横滑仍切月；内容根节点同时提供「查看资产」自定义无障碍操作作为替代入口。顶栏放搜索 / 分类两个二级入口，「记一笔」走底栏功能球（进入时按请求数打开录入弹层）。
- <!-- architecture -->**搜索是页内展开态**：顶栏搜索按钮把顶栏切换成搜索态（顶栏不组合、语义一并移除），内容层给固定搜索胶囊 + 筛选行（全部 / 支出 / 收入 / 转账、本月 / 全部月份、分类、账户）+ 按天分组结果与笔数 / 收支合计；退出走胶囊取消或系统返回，关搜索时键盘按 §3.2 的「节点保留到 `imeVisible=false`」收口。匹配范围（备注 / 分类名 / 账户名 / 转入账户 / 金额文本）与筛选是 `:core:domain` 纯函数，可跨月查。
- **资产与余额调整**：资产页展示净资产与按类型分组的账户余额，账户行进 `LedgerAccountDetail`：当前余额（信用卡负余额「待还」）、本月收入 / 支出 / 转入 / 转出、该账户全部流水、账户编辑（名字 / 图标 / 类型；期初余额不在此改）与「调整余额」。归档账户在资产页可恢复，也可删除定义（流水保留、账户不再显示）。调整是一个纯函数计划：目标高于当前记收入、低于记支出、相等不生成；落到普通 `NORMAL` 条目，分类用固定 id 的预留「余额调整」收入 / 支出分类（首次调整时创建，已存在则复用并取消归档），因此调整会计入月收支、分类占比与预算。调整后的账户余额 = 期初 + 收入 − 支出 + 转入 − 转出，与既有口径一致。
- <!-- architecture -->**月度预算**存 `AdvancedSettings.ledgerBudget`（key `yyyy-MM`，金额分），不落记账 Room 表，随备份域带走；单月独立，未设预算时给入口而不是画 0%。记录中心只放只读聚合卡（快记 = 切到记账 tab 并直接开弹层）。记账不是 Action（§1.3 配置写入语义），不进 Dispatcher。
- <!-- architecture -->**规则识别写入**：复用识别器（§3.4）的规则表，新增 `RecognitionOutput.Ledger` 输出（方向 / 分类 / 账户 / 金额捕获 / 备注模板 / 落地方式）。落地方式三档：直接写入、胶囊确认、通知确认；胶囊 / 通知确认可选点击后直接记账或打开「记一笔」录入页（打开路径不要求金额 / 分类 / 账户，缺省在录入页补）。新规则默认胶囊 + 仅通知 / 剪贴板来源，情景识别需显式勾选。金额取正则第 1 个捕获组，条目 id 由「规则 + 来源键 + 命中值」确定性派生，重复通知 / 剪贴板轮询不会重复记账；分类 / 账户失效时不写入并发失败通知（通知带「手动记一笔」，草稿经 `LedgerDraftInbox` 进录入弹层），失败码映射成本地化文案再展示。**内置常用规则随 seed 下发**（微信 / 支付宝 / 银行卡消费，绑定种子分类 / 账户 id；通用金额默认关闭），编辑页不再有「使用预设」下拉——预设只有 seed 一份事实源（`RecognitionDefaults.ledgerPresets`），老用户从「导入常用规则」补。门禁：`LedgerEntryBuilderTest` / `RecognitionDeliveryTest` / `RecognitionExecutorTest` / `RecognitionLedgerSpecTest` / `RecognitionActionsTest` / `LedgerSeedRulesTest`。
