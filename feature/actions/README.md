# :feature:actions — 动作库

模块契约在 `docs/architecture.md` §1.4（`ActionDefinition` 的定位）、§9.2（合并式动作 `variants`）、§9.4（动作索引的归属）与 `docs/ui-guidelines.md` §1 第 4 条（元数据驱动）。

## 职责

- 动作的展示 / 编辑器投影（`ActionDefinition`，由 `ActionMetadata` 派生）、动作库页、内置动作的定义与执行体。
- `accessibility.inputText`（输入文本）：把文本写进当前焦点输入框（有选区则替换），复用 `TextInserter`，不经过剪贴板。来源是动作参数：固定文本（直接填 `text`）/ 剪贴板 / 当前时间 / 当前日期 / 日期时间（`InputTextSource`）。来源必填，所以该类型只从**动作库**新建（选择页不裸列），建好再以库条目引用；识别规则「输入到输入框」只写 `text` 捕获值，来源缺省即固定文本。
- 动作索引（`ActionSearchSource` 的实现）、动态快捷方式（`actions/shortcut`）。
- 图标选择（`IconPalette` / `IconPickerSheet`）：被 `records` 复用，不另起一套。

## 公开入口（规范点名的契约；签名以源码为准）

| 入口 | 作用 |
|---|---|
| `ActionDefinition`（`variants`、参数编辑器元数据） | 动作的展示 / 编辑器投影；编辑器元数据从它推导，不手写第二套表单 |
| `ActionSearchSource` | 动作索引（契约在 `:core:domain`；搜索不依赖本模块实现之外的东西） |
| `IconPalette` / `IconPickerSheet` | 图标选择，供 `records` 等复用 |
| `LauncherPinEntry` | 桌面 pin 自定义入口（`hunoia.luno.domain.action`） |

依赖：`core:*`、`:feature:execute`、`:ui:design`、`:capability:launch`。被 `floatball` / `gesture` / `records` / `gridpanel` 等 import，是事实上的共享件（architecture §11.6「共享库型」）。

## 相关门禁（登记在 architecture §14.1）

`ActionBoundaryTest`、`ExecutionSinglePortTest`、`PickerParamFilterTest`、`InputTextDefinitionTest`、`LibraryCategoryTest`、`LauncherIconSwitcherTest`、`PresetImportGateTest`。

## 已知债务

- 包根是 `hunoia.luno.action.*` / `hunoia.luno.actions.*` / `hunoia.luno.domain.action` 三套并存，且含 `hunoia.luno.ui.navigation`（见 `docs/archive.md` 包根治理挂账）；按「动作定义 / 动作库页 / 契约」归位，不新增第四套前缀。
- `IconPackBoundaryTest` 要求新增图标先加 `LunoIcons` 常量再补两个映射表。

参见 `icon-packs/README.md`（图标包生成）与 `ui/icon`（图标单口）。

## 打开页面动作（`internal.openPage`）

「从手势 / 面板 / 搜索进入 Luno 某个页面」只经这一个受控动作类型：

- 页面清单由模块声明（`PageContributor` → `PageCatalog`），`internal.openPage` 的变体在安装单点
  （`LunoPlugins`）灌入页面后刷新；新增页面不改动作定义，也不新增 typeId。
- 执行器只把 `pageId` 交给 `SurfaceHost.openInternalPage`；`:service` 启动主进程 Activity 并带
  `PageExtras.EXTRA_PAGE_ID`，主进程 `PageRouter` 按 `PageTarget`（tab / 路由 / 自定义 opener）导航。
- 不得按 `pageId` 写分支，也不得把配置写入或列表编辑塞进这个动作；门禁 `InternalPageActionTest`。

参数只有 `pageId`（由变体写入）。动作库新建页不列它（无参类型只从选择页 / 搜索绑定）。
