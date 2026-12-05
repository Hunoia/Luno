# :feature:gridpanel — 网格面板与单功能面板

模块契约在 `docs/architecture.md` §7.2（面板计数、面板底栏、单功能面板）、§9.1 / §9.2（`PanelWidget` 扩展点、单功能面板）与 `docs/ui-guidelines.md` §4.2（面板底栏不属于页面底栏族）、§4.6「面板」。

## 职责

面板引擎（`grid-panel` Surface 的窗口、栅格、编辑态、面板计数）+ `PanelWidget` 渲染宿主；单功能面板仍是同一 Surface 的内容，不新增 Surface、不引第二套部件注册表。

## 公开入口（规范点名的契约；签名以源码为准）

| 入口 | 作用 |
|---|---|
| `PanelWidget` / `PanelWidgetContentScope.onUpdateParams` | 部件扩展点与实例参数写入回调（宿主落盘，部件碰不到配置与仓库） |
| `PanelWidget.supportsSinglePanel` | 声明能否作为单功能面板整页内容 |
| `PanelDockSettings` | 面板底栏的成员与顺序 |
| `ActionSettings.panelAppearance` | 全局面板外观（卡透明度、背景模糊、边距），单面板可「跟随全局外观」整块覆盖 |

依赖：`core:*`、`:ui:design`、`:feature:execute`、`:feature:actions`、`:feature:records`、`:feature:quickaccess`、`:capability:launch` / `notify` / `appcatalog`。

## 相关门禁（登记在 architecture §14.1）

`RecordsBoundaryTest`（records 不得反向 import `hunoia.luno.gridpanel`）、`luno.arch` 构建期模块规则（`ModuleRules`，`gridpanel → records` 等边的唯一权威清单）。面板底栏的几何与冻结规则目前**没有自动门禁**（ui-guidelines §4.2 标 `[待补门禁]`）。

## 已知债务

- 同时依赖 5 个 feature / capability，是事实上的「共享库型」feature 之一（architecture §11.6）；新增 feature → feature 边必须在 §11.6 登记并归入一类。
- 服务浮窗没有 `OnBackPressedDispatcherOwner`：窗口根必须先调 `LocalLunoMenuBackDispatcher`，否则菜单开着按返回会越过菜单直接关面板（ui-guidelines §4.4.1；`GridPanelRoot` 已接）。

## 面板底栏（chrome）（原 architecture §7.2）

> 下文是从规范下沉的**原文**（2026-12）：保留事实与原因，非规范；文中的 `§` 指原规范的章节（行首 `<!-- -->` 注释标明来源文档），规范本体以 `docs/architecture.md` / `docs/ui-guidelines.md` 为准。

- **面板底栏**：底栏是 `grid-panel` Surface 的 **chrome**，不是新 Surface、不新增面板计数；成员与顺序是配置（`PanelDockSettings`，网格面板与单功能面板混排）。
  - **切换**：只在同一窗口内换内容——不重挂窗、不重算前台应用快照、不重发 `PanelShown` / `PanelDismissed`。
  - **冻结**：位置与外观在打开面板时冻结（位置由当次触发点定位的卡片派生，透明度 / 模糊取当时的面板），之后切换面板不重算、不位移；**圆角例外**——它恒等于当前面板卡的圆角（同一 `cornerPx`），否则切换面板后底栏与卡会出现「一软一硬」的边。
  - **锚点与宽度**：卡片反过来以冻结的底栏为锚点（底边 = 底栏上沿 − 间距，高面板向上长），用户拖缩放手柄时底栏才重新跟随；底栏**与冻结的卡片同宽同中心**（不夹取、不横向错位），tab 先缩到 48dp 命中区下限，仍放不下就横向滚动——绝不为放进 tab 把底栏撑得比卡宽。
  - **底部占位**：底栏渲染时占屏幕底部固定高度，**视作面板的额外底部边距**（卡高上限相应夹低）；关闭或有效成员不足两块时不渲染、不预留。
  - **生效范围**：切换仅作用于本次展示，关面板即复位为触发条目绑定的那块，不写配置；底栏不参与面板的栅格 / 页 / 缩放几何。
  - **选中态与手势**：成员全部放得下（tab ≥ 48dp）时，选中态与切换手势和主页底栏同源（滑动指示 pill、点击 + 拖动切 tab）；只有缩到 48dp 仍放不下时才回退横向滚动，此时退回静态选中块、横向手势归滚动。视觉与交互口径见 `docs/ui-guidelines.md` §4.2。
