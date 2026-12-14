# :feature:notes — 笔记

> 自 `:feature:records` 抽出（记录域第五个功能，独立模块）；依赖单向 `records` / `home` → 本模块。规范判据见 architecture §11.7。

## 笔记

- **形态**：标题 + Markdown 源码正文；标题可空（列表退到正文首个非空行），正文整体存取，不做分段。Markdown 解析用 commonmark-java（表格 / 删除线 / 任务列表 / 裸链接扩展），解析与渲染只在 `markdown/`；实时预览是显示层 `OutputTransformation`，不改写存储文本。
- **存储**：与记账共用同一个 Room 库（`LedgerDatabase`，schema v3 起含 `notes` 表）。`Note` / `NoteConfig` 在 `:core:domain` 的 `config.model.records`；`NoteEntity` / `NoteDao` / `NotesRepository` 在 `:core:data` 的 `notes/`。**功能模块不持有持久化**。
- **门面**：`NotesCenter`（`:feature:notes` 的 `NotesCenter.kt`）。`saveNote(noteId, title, body)` 负责时间戳（新建 `createdAt = updatedAt = now`）、归一化（trim + 标题 200 / 正文 10 万字上限）与空内容拒写；`setArchived` 幂等。容量闸 `NoteMaxCount = 5000`（含归档）。
- **删除走归档**：卡片长按 = 归档 + 4s 撤销条；编辑页顶栏 ⋮ 归档（二次确认）。归档页（笔记 tab 顶栏入口）只读列出、逐条恢复；第一版不做批量恢复与物理删除。
- **页面**：笔记是主页一级 tab（**双列瀑布流**，按最近更新倒序；卡片 = 标题最多两行 + Markdown 纯文本预览最多六行 + 时间置底，高度随内容错落），空态给「写笔记」，底栏功能球新建；编辑页是二级整页（大量长文不进弹层），标题 / 正文走 `LunoCardInput`，**自动保存**（400ms 防抖，返回 / 系统返回 / onStop 先 flush，无保存按钮；空内容不落库）。编辑页顶栏切换**源码 / 实时预览 / 阅读**三视图（默认实时预览；源码与实时预览可编辑，阅读只读渲染标题 / 列表 / 任务 / 引用 / 代码块 / 表格，链接经 `:core:bridge` 打开）；正文输入框 trailing 提供 Markdown 格式插入。单条正文超过 2 万字时实时预览不做标记隐藏（避免逐键解析争帧），阅读模式不受影响。记录中心给只读聚合卡（条数 + 最近更新）。
- **备份**：`BackupDomain.NOTES`（`notesConfig` 段，上限 32MB）；恢复整域覆盖，缺段保留本机数据，`resetAll` 回空库。恢复链路与记账同型（`BackupSections` 的段描述符，不另写分发）。
- **识别器**：第一版不接识别写入（记账的 `RecognitionOutput` 不扩展到笔记）；出现「剪贴板 / 通知一键存为笔记」的需求时再开。
