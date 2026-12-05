# :feature:annotate — 图片标注

规范里没有标注的专属章节：它遵守通用契约（`docs/architecture.md` §8.3 硬禁令、§8.4 页面状态契约；`docs/ui-guidelines.md` §1、§2.5「菜单、按钮与工具条」一族的标注页工具卡预算、§4.6「锁屏收口」）。历史记录见 `docs/archive.md` §3「图片标注」。

## 职责

截图 / 图片的标注：模型（`annotate/model`）、渲染（`annotate/render`）、页面与手势（`annotate/ui`）、截图来源（`annotate/screenshot`）与存储接入（`annotate/store`）。

## 公开入口（签名以源码为准）

| 入口 | 作用 |
|---|---|
| 标注页 Activity（`annotate`） | 宿主入口，透明 Activity 形态的弹层契约见 ui-guidelines §3.2 第 7 条 |
| `annotate/model` | 标注元素模型（纯模型，可 JVM 测试） |
| `annotate/render` | 标注绘制 |

依赖：`core:common` / `domain` / `bridge` / `data`、`:ui:design`、`:capability:cutout`（挖孔避让）。

## 相关门禁

无专属门禁；受 `UiFrameworkTest` / `UiBoundaryTest` / `FeatureConfigBoundaryTest` 等通用门禁约束。

## 已知债务

- 没有模块专属门禁，也没有规范章节；若标注规则需要跨页面成立，先在 ui-guidelines 立规则并登记门禁，再写进本页。
- 桌面部件 / 面板内的标注入口与标注页的交接口径未在文档登记。
