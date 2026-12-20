# :feature:notes — 笔记

> 自 `:feature:records` 抽出（记录域第五个功能，独立模块）；依赖单向 `records` / `home` → 本模块。规范判据见 architecture §11.7。

## 笔记

- **形态**：标题 + Markdown 源码正文；标题可空（列表退到正文首个非空行），正文整体存取，不做分段。Markdown 解析用 commonmark-java（表格 / 删除线 / 任务列表 / 裸链接扩展），解析与渲染只在 `markdown/`；实时预览是显示层 `OutputTransformation`，不改写存储文本。
- **存储**：与记账共用同一个 Room 库（`LedgerDatabase`，schema v4 起 `notes` 含置顶列）。`Note` / `NoteConfig` 在 `:core:domain` 的 `config.model.records`；`NoteEntity` / `NoteDao` / `NotesRepository` 在 `:core:data` 的 `notes/`。**功能模块不持有持久化**。
- **门面**：`NotesCenter`（`:feature:notes` 的 `NotesCenter.kt`）。`saveNote(noteId, title, body)` 负责时间戳（新建 `createdAt = updatedAt = now`）、归一化（trim + 标题 200 / 正文 10 万字上限）与空内容拒写；`setArchived` / `setPinned` 幂等。容量闸 `NoteMaxCount = 5000`（含归档）。
- **与记录项随记互转**：不并表、不反向依赖 `:feature:records`；随记 → 笔记由 `:feature:records` 的随记详情调用 `NotesCenter.saveNote`，笔记 → 随记由随记详情「从笔记导入」调 `EntryCenter.addEvent`（转换见 `noteToEntryImport`）。
- **置顶**：`Note.pinned` 只影响默认列表排序（置顶在前、组内按最近更新倒序，归档项不参与）；编辑页 ⋮ 切换，卡片标题行带小图钉。
- **删除走归档（可再物理删）**：卡片长按 = 归档 + 4s 撤销条；编辑页顶栏 ⋮ 归档（二次确认）。归档页（笔记 tab 顶栏入口）只读列出，行尾「恢复 / 删除」两个图标（48dp）；删除走二次确认后永久删除（`NoteConfig.withoutNote`）。不做批量恢复与批量删除。
- **页面**：笔记是主页一级 tab（**双列瀑布流**，按最近更新 / 置顶倒序；卡片 = 标题最多两行 + Markdown 纯文本预览最多六行 + 时间置底，高度随内容错落），空态给「写笔记」，底栏功能球新建；编辑页是二级整页（大量长文不进弹层），标题 / 正文走 `LunoCardInput`，**自动保存**（400ms 防抖，返回 / 系统返回 / onStop 先 flush，无保存按钮；空内容不落库）。编辑页顶栏切换**源码 / 实时预览 / 阅读**三视图（默认实时预览；源码与实时预览可编辑，阅读只读渲染标题 / 列表 / 任务 / 引用 / 代码块 / 表格，链接经 `:core:bridge` 打开）；编辑态底部是 Markdown 格式工具条（模糊胶囊，随键盘抬升；全部动作排成一行横向滚动）：标题 / 列表 / 任务 / 引用按整行切换前缀，粗体 / 斜体 / 删除线 / 行内代码包裹选区，链接 / 代码块 / 分隔线插入模板。单条正文超过 2 万字时实时预览不做标记隐藏（避免逐键解析争帧），阅读模式不受影响。记录中心给只读聚合卡（条数 + 最近更新）。
- **搜索**：
  - 页内搜索（顶栏放大镜，展开态隐藏顶栏）：域纯函数 `NoteConfig.searchNotes` 做标题 / 正文 contains（忽略大小写、归档不参与），结果行 = 标题 + 命中片段（纯文本前 4000 字内）+ 时间；卡片文本 `Note.cardText()` 一次解析派生标题 / 预览 / 摘要，`MarkdownParser.parseCached` 是小 LRU（列表卡片不再互相冲缓存）。
  - 快速搜索接入：来源 `SRC_NOTE`（开关 `searchNotes`）。面板在 `:service`，经 `NotesReadPort`（`:core:config` 契约，`NotesReadClient` 主进程直读 / `:service` AIDL）取一份只读快照（置顶优先，cap 500，标题 + 正文前 240 字摘要）；命中后带 noteId 拉起主界面，由 `PendingNote` 导航进编辑页。快照不含正文深处内容，深处命中请用页内搜索；端口失败留日志、该来源不出结果。
- **编辑增强**：阅读态任务框可点，回写源码的 `[ ]` / `[x]`（`toggleTaskMarker`，源区间定位）并走同一条自动保存；回车在列表 / 任务行自动续前缀（有序递增、空项回车退出列表），走输入层 `InputTransformation`，多行粘贴不触发；⋮ 提供复制正文（`:core:data`）与分享（`:core:bridge` 的 `shareText`）；编辑页底部显示字数与「保存中… / 已保存」，阅读态底部显示字数。
- **备份**：`BackupDomain.NOTES`（`notesConfig` 段，上限 32MB）；恢复整域覆盖，缺段保留本机数据，`resetAll` 回空库。恢复链路与记账同型（`BackupSections` 的段描述符，不另写分发）。`pinned` 带默认值，旧备份缺字段按未置顶回落。
- **识别器**：第一版不接识别写入（记账的 `RecognitionOutput` 不扩展到笔记）；出现「剪贴板 / 通知一键存为笔记」的需求时再开。
