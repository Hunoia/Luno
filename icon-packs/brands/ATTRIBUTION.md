# brands

记账账户图标选择器里的品牌图标注解。品牌标识与商标归各自权利人所有，这里只用于识别账户所属机构。

## Arcticons

- 来源：https://github.com/Arcticons-Team/Arcticons
- 固定提交：`9eaf5af2b768e03b2a5b760f54a523d14ba9662c`
- 作者：Donnnno
- 许可：CC BY-SA 4.0（https://creativecommons.org/licenses/by-sa/4.0/）
- 文件：`arcticons_*.svg`

这些 SVG 及 `ui/design/.../ui/icon/generated/BankLogosArcticons.kt` 是 CC BY-SA 4.0 的衍生作品，按同许可分发；项目其余部分仍为 Apache 2.0。它们是**单色线稿**，`brands.json` 里的 `hex` 是各机构常用的近似品牌色，仅用于线稿描边着色（不是官方色值数据）。

## Simple Icons

- 来源：https://github.com/simple-icons/simple-icons
- 版本：npm `simple-icons@16.40.0`
- 作者：Simple Icons contributors
- 许可：CC0 1.0（https://creativecommons.org/publicdomain/zero/1.0/）
- 文件：`simpleicons_*.svg`
- 品牌色：`brands.json` 的 `hex` 取自 Simple Icons 官方数据（`data/simple-icons.json` 的 `hex` 字段），随图标同为 CC0。

CC0 不要求署名，这里保留来源以便追溯。

## official

- 文件：`mastercard.svg`
- 说明：万事达双圆标是自绘几何（左右两个圆 + 交叠透镜），三段 `fill` 取官方品牌规范：
  红 `#EB001B`、黄 `#F79E1B`、交叠 `#FF5F00`。
- 许可：几何为两圆相交的简单形状，不来自 Simple Icons / Arcticons；商标归 Mastercard，仅用于识别。
- 生成物 `generated/BankLogosOfficial.kt` 把三色烘焙进 `ImageVector`，渲染用 `Color.Unspecified`，不套主题 tint。