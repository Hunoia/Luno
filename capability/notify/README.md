# capability:notify — 通知呈现（超级岛 / 实时 / 标准）

提醒类通知的统一呈现能力。**业务通知的唯一入口是 `LunoNotifier`**（本模块）；
底层契约在 `:core:domain`（`NotificationPresenter` / `IslandNotificationSpec` /
`IslandPublishResult` / `NotificationSpec`）。绕过机制的否决路线与最终结论见
[docs/archive.md](../../docs/archive.md) §13。

## 门面（LunoNotifier）

所有业务通知都经这里发，调用方只交 `NotificationSpec`（内容 + 业务行为）：

- 门面负责：读 `NotificationDisplaySettings`（预设库 + 全局 / 类型 / 规则预设引用）、
  按各呈现面自己的文案模板渲染（内置 `{title}` / `{body}` / `{capsule}` + 调用方占位）、
  按类型的胶囊截断、按**类型注册表**幂等建通道、
  岛 → 实时 → 标准 → **Toast** 的呈现决策、同类聚合摘要、小图标选择
  （调用方 PNG → 类型设置 PNG → Luno 默认）。模板为空或渲染为空 = 该字段不显示；
  调用方没提供的占位直接隐藏，不做旧式回退。
- 调用方负责：通知 id、占位表、常驻语义（`ongoing` / `islandOngoing`）、**动作语义**
  （`NotificationActionTarget`，不设高亮）、点击 Intent、强调色、进度、静默标志。
  **通道 id / 名称不再由调用方传**——
  `NotificationSpec.channelOverride` 只留给调试探针。门面不按 kind 写业务分支。
- 生命周期也归门面：`post` / `cancel` / `isActive` / `ensureChannel` / `warmupIsland`，
  进程内单例（`LunoNotifier.get(context)`）。
- 门禁：`app/src/test/.../arch/NotificationSinglePortTest.kt` —— 除本模块与两个前台服务外，
  任何文件 import `Notification.Builder` / `NotificationChannel` 直接失败。

## 呈现方式（NotificationMode）

- `STANDARD` / `LIVE` / `ISLAND` 语义不变；新增 `TOAST`：**系统 Toast 浮层**
  （`Toast.makeText().show()`，`core:bridge` 的 `showToastOverlay`）。预设 `toastSeconds`
  （2/3/5/10）只有短 / 长两档语义（≤ 3 短、≥ 5 长）；**不需要通知权限**（权限关了照样弹）、
  不建通道、不进通知栏、无动作 / 图标 / 进度槽位、不进岛、不聚合；熄屏丢弃（沿用
  `showSystemToast` 的 interactive 判定）。文案取 `toastTextTemplate`（默认 `{body}`）
  渲染结果，空 = SKIPPED；不回退标题。不走回退链，失败不降级成常驻通知。
- Toast 是**呈现方式**：任意 `NotificationKind` 都能引用一条 Toast 预设；
  动作执行提示的类型是 `PROMPT`，其默认预设「提示」就是 Toast 模式，缺引用回退提示预设
  而不是全局预设。**旧枚举名不兼容**：类型合并直接删值，升级时 `AdvancedSettings` 按既有
  D11 口径整域重置（先留 `.bak`），不做 serializer / 迁移。

## 通道注册表

- 类型收敛为 4 个：`REMINDER`（记录提醒：习惯 / 待办 / 趋势共用一份预设与一个通道）、
  `SYSTEM`（系统事件：备份失败 / 运行故障共用）、`RECOGNITION`、`PROMPT`（动作执行提示）。
- `NotificationChannelRegistry`：类型 → 通道 id / 名称 / 描述 / 默认重要级 / 声音 / 震动 / 角标，
  文案在本模块 `res`（`notification_channel_*`）。调用方不再自持通道字符串。
  `REMINDER` = `records_reminder`（HIGH），`SYSTEM` = `system_event`（DEFAULT、带角标）；
  旧的 habit / todo / trend / backup / incident 通道不再引用（系统设置里会继续残留，可手动删）。
- 通道行为创建后不可变：预设不再保存重要级 / 声音 / 震动（历史字段已删）。要改行为：
  只通过系统通道设置深链修改；不再提供「重建通道」，通道 id 固定为基础 id，不生成版本后缀。

## 同类聚合

- `NotificationAggregationStyle.from`（默认 3，0 = 关）：同 `kind` 活动通知达到阈值时，
  门面补一条 `setGroupSummary` 摘要（id = `NotificationIds.summary(kind)`，永远静默，
  `GROUP_ALERT_CHILDREN`）；个体通知与岛完全不变。
- 摘要文案走预设 `aggregation.summaryTitleTemplate` / `summaryTextTemplate`，
  占位 `{count}` / `{kind}`（通道名）/ `{latest}`（最新一条正文）。
- 每次 post / cancel 后重算；应用启动 `resyncGroups()` 兜底重建。

## 底层契约

- `NotificationPresenter.probeIslandCapability()`：纯读探测，返回 `READY` / `FALLBACK` /
  `OTHER_ANDROID`，进程内缓存。
- `NotificationPresenter.publishIsland(spec)`：suspend，执行「切 XMSF → 焦点通知 →
  校验窗口 → 恢复」原子事务；返回 `Posted` / `Rejected` / `Unsupported` / `Failed`。
  调用方按结果执行回退链（LIVE → STANDARD），内容与通道始终归调用方。
- `IslandNotificationSpec`：通道、通知 id、标题 / 正文 / 胶囊摘要、展开与超时、**强调色与背景色分开**
  （`accentColor` 只用于标题 / 高亮，`backgroundColor` 才是 `bgInfo.colorBg`；默认都不染，跟随系统）、
  点击 Intent URI、最多 2 个动作。PendingIntent 不进契约层，由 `NotificationActionIntents` 统一构建。
- `NotificationActionSpec` 是按钮的**语义**：`target` 只说「做什么」——
  `Broadcast` / `Activity`（调用方 intent URI）、`Dismiss`（关闭通知）、`Collapse`（收起岛）。
  高亮 / 显隐 / 排序 / 图标 / 文案模板 / 收起行为全在预设的 `NotificationActionStyle` 里，
  调用方不要设置 `highlighted`。
- `NotificationActionSpec.collapseOnClick`：动作自身的收起语义。需要展示结果的
  动作（习惯「+1」）传 `false`；预设槽位显式设置时覆盖它。

## 按钮（预设槽位 + 统一分发）

- 预设固定 **2 个槽位**：每个槽位选来源（调用方第 1/2 个动作、预设动作 1/2），可以关闭显示、
  选按钮样式（颜色只对超级岛生效；通知栏按钮只有图标与文案）、覆盖图标与文案模板。排序 = 改来源，
  隐藏后后面的槽位顺位上移；来源缺失 / 重复会跳过。
- **槽位样式**（`NotificationActionButtonStyle`）：`PLAIN` / `TEXT_COLOR` / `FILLED_SYSTEM` /
  `FILLED_ACCENT`（跟随通知强调色，文字按相对亮度自动黑 / 白）/ `FILLED_CUSTOM`。颜色解析在
  `NotificationActionPalette`（纯函数，JVM 单测覆盖）；协议只吃「底色 + 文字色」一对，没有
  描边 / 圆角 / 字号。
- **不做图标按钮**：`textButton.actionIcon` 在真机上会让 SystemUI 直接丢掉整个按钮（不是
  不显示图标）；裸 `miui.focus.actions`（不写 `textButton`）也不会被渲染成动作行。所以整行按钮
  只有「文字 + 可选底色 / 文字色」。
- **底部提示行**（`IslandNotificationSpec.hint` → `hintInfo`）：协议里两个组件共用这一行，
  **不占 `textButton` 整行**，标签和提示文字并排。槽位把 `place` 设为 `HINT` 时，该动作
  走这条通道（`hintInfo.actionInfo` 引用 `miui.focus.actions` 的同名 Action），提示文字取
  `IslandCard.hintTemplate`、标签文字取动作标题（槽位的文案模板同样生效；可用 `hintContentTemplate` 覆盖）。
  `IslandCard.hintSubtitleTemplate` 非空时提示行换成「圆头图文按钮」组件（`type=2`：标题 + 副标题
  两行 + `hintContentTemplate` / `hintSubContentTemplate` 两段前置文本，动作渲染在右侧）。
  **标签底色不可自定义**：`colorContentBg` 与 `actionInfo.actionBgColor` 均不生效（真机验证），
  所以提示行标签只有系统默认底。
  - `TYPE_TAG`（`type=1`，默认）：`title` 主要文本 + 图文特殊标签（`content` 标签文字、
    `picContent` 图标取 `miui.focus.pics` 的 logo key、`colorContentBg` 标签底色）+ 动作；
  - `TYPE_ROUND_BUTTON`（`type=2`）：`title` / `subTitle` 两行主要文本 + `content` /
    `subContent` 两段前置文本 + 动作（`subTitle` 就是这一行的副标题）。
  - 动作走 `actionInfo.action` 引用 `miui.focus.actions` 里的同名 `Notification.Action`；
    `hint` 存在时整行 `textButton` 不写（空数组会撑出一行空按钮）。
- **岛行为 / 小岛 / 动效**：`smallIslandArea` 右侧可配文字与图标；`picInfo` 的
  `loop` / `autoplay` / `number` 暴露成「图标动效」；`islandOrder` / `maxSize` /
  `dismissIsland` / `needCloseAnimation` 作为实验开关直接透传。分割线拆成
  `showDivider`（主行/副行）与 `showContentDivider`（副行/提示行）。
- **预设动作**（`PresetAction`）只做通知本地动作：`DISMISS`（撤通知）/ `COLLAPSE`（只收岛，
  通知留在通知栏）；不绑定动作库，因此没有 extras 需要序列化。
- 分发：`Broadcast` / `Activity` 直接建 PendingIntent；`Dismiss` / `Collapse` 编码成显式广播投给
  `:app` 的 `hunoia.luno.notify.NotificationActionReceiver`（清单里不导出）：前者撤通知（并取消
  进度移除排程），后者是空操作，收岛由 SystemUI 的 `clickWithCollapse` 完成。
- PendingIntent 的 requestCode 用 `notificationId * 10 + index`：两个按钮必须分开，否则
  `FLAG_UPDATE_CURRENT` 会让后建的覆盖前一个的 extras。

## 实现要点

- **能力条件**：Xiaomi + `notification_focus_protocol >= 3` + `persist.sys.feature.island`
  + `com.xiaomi.xmsf` 可见（`IslandProbe`）。
- **绕过**：`XmsfGate` 经 `:core:bridge` 的 `ShizukuManager.executeShell` 执行
  `cmd connectivity`，用 OEM_DENY_3 防火墙链切断 XMSF 网络，使 SystemUI 的焦点通知鉴权
  失败放行；事务结束恢复。aurogon 规则已实测无效（见 archive.md §13），不再是路径。
- **串行化**：`publishIsland` 同实例用 `Mutex`，跨实例（habit / backup / 设置页各持一个
  presenter）由 `IslandPublisher` 的进程锁兜底；同一时刻最多一个绕过事务。
- **payload 约束**（调用方无感，构造内强制）：`miui.focus.param` ≤ 3072 字节；布尔必须是
  JSON 布尔（protocol=3 严格反序列化）；文本 HTML 转义；动作最多 2 个；超时上限
  12 小时 / 720 分钟。
- **前台不建岛**：应用在前台时，SystemUI 对焦点通知连小岛胶囊都不给（2026-12 真机验证）。
  首帧浮出判定发生在**投递瞬间**，所以「发送测试通知」必须**先切走再投递**，否则永远看不到
  展开效果（生产提醒都在后台发，没这个问题）。
- **浮出开关必须同值**：`param_v2.enableFloat` 与 `islandFirstFloat`（以及 extras 的
  `miui.enableFloat` / `miui.island.firstFloat`）都写成 `spec.autoExpand`。历史上把
  `enableFloat` 恒写 true、只让 `islandFirstFloat` 跟随开关，结果是「自动展开开关拨了
  没反应」。`enableFloat=false` 时小岛胶囊照常出现（真机复核，旧结论「首发 noFloat 就
  不出胶囊」不成立）。
- **首帧展开时长**：`param_island.expandedTime` 随 `autoExpand` 给 5 秒，0 = 不展开；
  到时大岛自动收回胶囊（真机验证）。
- **动作形态**：`textButton[i]` 用 `type`（默认 2 = 文字按钮；样式里可选 0 圆按钮，实验）
  + `actionIntentType=1` + `action` 键；对应 `miui.focus.actions` Bundle 的值必须是
  `Notification.Action`（含有效 Icon）。
  **裸 PendingIntent 不行**：按钮能渲染，点击零反应（无广播、无异常日志）。
  `clickWithCollapse` 按解析后的按钮给：默认 `true`（一按就收），需要展示结果的动作
  （习惯「+1」）最终解析成 `false`，否则点击瞬间岛就被收走，用户看不到重投的进度。
- **进度呈现**：
  - 岛上进度默认走**顶层** `param_v2.progressInfo{progress, colorProgress}`：真机渲染成卡片内
    横条。**`colorProgress` 必填**——缺了整段组件被静默丢弃（`progress` 单给无效），所以没
    强调色时也写默认色 `DEFAULT_PROGRESS_COLOR`。`bigIslandArea.progressTextInfo` 不需要
    （单独给也不出）；`multiProgressInfo` / 小岛 `combinePicInfo` 环仍无效果。
    预设进度样式新增 `placement = BIG_AREA`，改走 `bigIslandArea.progressTextInfo`
    （`progressInfo{progress,colorReach,colorUnReach}` + `textInfo` 三段文本），与顶层进度条互斥。
    进度条出现时卡片切成进度版式，分割线与 `hintInfo` 提示行都不显示（两者不要同时配）。
  - 通知栏：`NotificationProgress`（本模块）用 API 36 原生 `Notification.ProgressStyle`，
    但**只能用于标准模式**：实时 / 岛模式下系统会按进度卡渲染，把岛和动作按钮吃掉。
  - `target ≤ 1` 不表现进度（没有进度语义）。
- **背景与强调色分开**：`bgInfo{type:1,colorBg}` 只由 `backgroundColor` 驱动。曾把业务强调色
  （习惯色）当背景，整块岛被染成习惯颜色；现在默认不染背景，跟随系统。**强调色可以进预设**
  （`NotificationStyle.accentColor`）：null = 跟随调用方，非空则覆盖调用方，只染
  `colorTitle` / `colorTitleDark` / `highlightColor` 与进度色；预设也提供 `backgroundColor`
  写 `bgInfo.colorBg`，以及 `IslandCard.hintBgColor` 写 `hintInfo.colorContentBg`（旧版记录为真机不生效，现按协议字段透传）。
- **收起态 / 展开态两套组件**（2026-12 真机复核）：
  - **收起态浮岛**（图标 + 文字那条）由 `param_island.bigIslandArea.imageTextInfoLeft/Right`
    渲染：左块 `type:1` 可同时带 `picInfo` + `textInfo`（文本贴图标）；右块 `type:3`
    纯文本、`type:2` 图标；`textInfo.content` 是副行。版式由 `IslandLayout` 配置
    （默认左图标 + 右侧胶囊摘要、单行；左右都为空回退默认）。
  - **展开态大卡**由 `param_v2.iconTextInfo` / `baseInfo{type:2}` 渲染，版式由 `IslandCard`
    配置。两套字段互不覆盖；`bigIslandArea` 同时仍是「出不出浮岛」的判定信号。
- **展开态主卡**（`IslandCard`）：
  - `iconTextInfo`：左侧应用图标（`animIconInfo`）+ 主行 + 副行；
  - `baseInfo{type:2}`：标题在上、正文在下，可带 `picFunction`（**右侧功能图标**）、
    `showDivider`/`showContentDivider`（副行与提示之间的分割线）与逐行配色；
    不写 `picFunction` 即**纯文本卡**（无图标）。
  三档同写会互相压制图标槽，按 `IslandCard.icon` 三选一（左 / 右 / 无图标）；
  `hintInfo{type:1,title}` 提供卡片底部提示行（`IslandCard.hintTemplate`，空 = 不显示）。
- **两套版式都可配**：
  - 收起态 `NotificationIslandStyle.layout` → `IslandLayout`（左块 / 右块各自独立的
    `IslandLayoutSide`：块内容 / 主行 / 副行 / 前置小标题模板），组装在文件级纯函数
    `islandCollapsedArea`；
  - 展开态 `NotificationIslandStyle.card` → `IslandCard`（图标位置 / 展开主行 / 展开副行 /
    分割线 / 底部提示模板），组装在 `islandCardJson`。
  JVM 单测 `IslandLayoutPayloadTest` / `IslandCardPayloadTest` 直接断言 JSON。约束：默认版式
  与历史 payload 一致；收起态左右各自独立取文案，模板为空即不显示对应字段；岛上文本一律
  单行化；右块的「图标+文本」协议上不生效，不暴露。最小化小岛（`smallIslandArea`）协议上
  只有图标槽，**文本位置由 SystemUI 决定，不参与排版**。

- **底部提示不是按钮**：`hintInfo` 只渲染一行文字，不给点击行为；要可点动作仍用
  `textButton` + `miui.focus.actions`。
- `islandProperty` 有按钮用 2、纯信息用 1；`isShowNotification` 由调用方按
  `islandKeepShadeNotification` 给（关掉 = 只上岛、通知栏不留条目）。
- **可选呈现**（都在 `IslandNotificationSpec` 上，由通用通知设置驱动）：
  `outerGlow` → `outEffectSrc=outer_glow`；`expandedSeconds` → `expandedTime`（1..60 clamp）；
  `share` → `param_island.shareData{title,content,shareContent}`（长按岛卡片拖拽分享，
  三段都是纯文本，`shareContent` 是最终插入聊天框的文本）。
- **断网时长可配**：`spec.blockWindowMs`（设置页「断网时间」，默认 100ms，clamp 50..2000）。
  事务是「block → notify → 睡 blockWindowMs → **先恢复网络** → 再等 120ms 校验」：
  断网只服务 SystemUI 的鉴权失败放行，恢复后再看有没有被撤回，因此短断网不会误判成
  Rejected，也不会把被撤回的岛当成 Posted。
- **鉴权预热**：`prewarmIslandAuth(channelId)` 用同一绕过事务投一条最小焦点通知再撤掉，
  让 SystemUI 缓存本包鉴权结果；首次真实投递因此不必等 XMSF 回包。通道不存在时跳过
  （通道归调用方创建）。`:app` 在 `MainActivity` 启动时按「配置里是否会用到岛」触发一次。
- **通道悬浮探测（不可依赖）**：HyperOS 4.0 的 `NotificationChannel` 上**没有**
  `canShowFloat()`（实测 101 个字段全是 AOSP 的，无 float 相关方法/字段；部分 ROM 才有），
  所以 `canChannelFloat()` 实际只会退化成 `importance ≥ HIGH`。真值（渠道「悬浮通知」开关）
  不下发到应用侧。**只做诊断，不参与决策**：拿它否决 `islandAutoExpand` 会把用户开关弄死。
- **常驻 / 一次性**：`NotificationSpec.ongoing` 决定通知栏语义（并决定岛是否 ongoing）；
  `islandOngoing` 单独覆盖岛（识别通知 = 通知栏可划掉、岛仍 ongoing 才能展开）。
  一次性事件同时设 `setAutoCancel` 与 `setTimeoutAfter`，岛与通知栏一起收走。
- **展开必须 ongoing（真机结论，勿回退）**：HyperOS 把非 ongoing 的焦点通知当瞬时 toast
  按**小胶囊**渲染，`enableFloat` / `islandFirstFloat` 的展开指令被忽略——想「首发展开大岛」
  （识别「挂到超级岛」）必须 `ongoing=true`，与记录项提醒同路；`ongoing=false` 只留给设计上
  就弹胶囊的一次性事件（备份失败）。代价：`setTimeoutAfter` 只在 `!ongoing` 时设，所以
  `ongoing=true` 的岛设了 `timeoutSeconds>0` 时，岛到点收起、通知栏条目留到用户点「完成」。
- **小图标**：默认 `:core:bridge` 的 `ic_notification_luno`（单色）；类型设置或调用方给了
  PNG 就用它，解码失败静默回退 Luno。岛 logo 仍默认用应用图标（彩色品牌标记）。

## 设置模型

`NotificationDisplaySettings`：

- `presets: List<NotificationPreset>` — **样式的唯一存放处**：一条预设 = 名字 + 一份完整
  `NotificationStyle`（模式、`timeoutSeconds`、`progressDismissSeconds`、`island`（自动展开 / 停留 / 断网 / 外发光 /
  通知栏 / 拖拽分享 / 卡片排版 / 进度条（顶部 / 大岛 B 区 progressTextInfo）/ ticker / islandProperty / updatable /
  filterWhenNoPermission / islandPriority / reopen / tickerIcon / aodIcon）、
  `shade`（大图标 / 颜色 / 时间戳 / 锁屏可见性 / 分类 / 点击响应 / 静默 / 仅一次 / 头部小字 / 着色 / 数量 / 仅本机 / 角标图标）、
  `live`（计时器 / 倒计时）、`actions`（2 个按钮槽位 + 预设动作 + 默认收起，见「按钮」）、
  `aggregation`（阈值 / 摘要模板）、
  `toastSeconds`、`icon` + `iconPath`、`titleTemplate` / `textTemplate` / `capsuleTemplate`、
  `capsuleMaxChars`、`accentColor`、`backgroundColor`）。**通道行为不在预设里**（见「通道注册表」）。
  展开卡额外支持 `baseInfo` 的 `subTitle` / `extraTitle` / `specialTitle` 模板与 `hintBgColor`；
  预设编辑页提供占位菜单与按模式裁剪的分组（Toast 不显示图标 / 行为 / 进度 / 按钮 / 聚合）。
- 引用：`globalPresetId`（全局）、`kindPresetIds`（按 `NotificationKind`，含 `PROMPT`；
  缺键 = 跟随全局，**PROMPT 缺键回退提示预设**）、`RecognitionNotifySpec.presetId`
  （识别规则逐规则引用，null = 跟随识别类型）。改样式只能改预设；引用处只换 id。
- `DEFAULT_PRESET_ID` 与 `PROMPT_PRESET_ID` 恒存在、可编辑但不可删；全局 / 类型引用缺失
  回退默认，**规则引用缺失回退识别类型的预设**；删除预设时会顺手把规则引用清成 null。
  旧配置没有提示预设时 `normalized()` 读时兜底补齐。
- `capsuleMaxChars` 为 null = 按类型默认（PROMPT 20、其他 8）；`timeoutSeconds` 对一次性
  通知到点移除，常驻提醒只在超级岛模式作为岛超时。`progressDismissSeconds` 是**预设字段**：
  进度类通知点击后按该类型引用预设里的延时自动移除（编排在 `:capability:notify` 的
  `ProgressNotificationDismisser`，0 = 不移除）。
- 模板占位由调用方声明（`NotificationPlaceholder`：token + 本地化含义），再叠加内置直给
  内容 token `{title}` / `{body}` / `{capsule}`（同名时调用方占位优先）；未提供的 token
  直接删除，渲染为空 = 隐藏，不回落直给文案。
- 默认值 = 迁移前各通知器硬编码的行为；通道重要级缺省按类型（提醒类 / 提示 HIGH、
  一次性 DEFAULT），提示默认静音 / 不震（都在注册表）。

**通道行为创建后不可变**：重要级 / 声音 / 震动只对新建通道生效；`ensureChannel` 发现通道
已存在就不动。设置页只提供系统通道深链，用户直接在系统设置里调整。

## 使用方

- `EntryReminderNotifier`（`:feature:records`）：REMINDER，两个 broadcast 动作——「完成」（打卡，幂等）、
  「推迟 N 分钟」（N 取自记录项设置，收起当前提醒并挂一次性闹钟）。多次记录项的「+1」声明
  `collapseOnClick = false`（预设槽位没强制时生效），点击后由调用方重投新进度；「点击后到时移除」由
  `ProgressNotificationDismisser` 编排（延时读该类型引用预设的 `progressDismissSeconds`），
  不属于本模块。记录项（打卡 / 步进 / 记数 / 随记）的定时提醒共用它。
- `TodoReminderNotifier`（`:feature:records`）：REMINDER，常驻，「完成」/「推迟」两个动作。
- `AutoBackupNotifier`（`:app`）：SYSTEM，一次性短岛（「岛超时 = 不限」时兜底 5 分钟），无动作。
- `IncidentNotifier`（`:app`）：SYSTEM，崩溃 / ANR 汇总成一条，文案不开放模板。
- `RecognitionNotifier`（`:feature:link`）：RECOGNITION，每规则模板与**预设引用**；
  通知栏可划掉、岛仍 ongoing（`islandOngoing = true`），带「完成」按钮。
- `ConfigurableToastPresenter`（`:app`）：动作提示，构造 `NotificationKind.PROMPT` 交给门面，
  默认预设「提示」是 Toast 模式；只传文本 / 图标 / 是否长提示。
- `NotificationSettingsScreen`（`:app`）：全局 / 各类型（含 Toast）的**预设引用**页。
  预设列表直接内联在「通知预设」组里（点一条进 `NotificationPresetEditorScreen` 改样式），
  「新建预设」在页面底栏；不再有独立的预设库二级页。测试发送入口已从设置页删除，调试走
  debug 变体的 `NotificationProbeActivity`。

页面操作反馈的系统 Toast 是平台原语，唯一入口在 `:core:bridge`
（`bridge.ui.showToast` / `showToastLong`），不走通知设置；动作提示走 `showActionToast`
并按 `NotificationKind.PROMPT` 呈现（默认 Toast 模式），归位理由见 `docs/archive.md` §14。

## 调试

debug 变体里有独立的通知探针页 `NotificationProbeActivity`（不写用户配置，直接验证标准 /
实时 / 超级岛 / Toast 的参数）：

```
adb shell am start -n hunoia.luno.debug/hunoia.luno.notification.NotificationProbeActivity
```

设置页不再提供测试发送入口；记录项提醒的进度组件 / 多动作布局 / 自动移除由该探针的进度选项
覆盖（`NotificationProbeSender`）。

日志 tag：`NotifyPresenter`（判定链 / 结果）、`XmsfGate`（防火墙链与恢复）、
`IslandProbe`（能力条件）。

## 规范下沉：预设 / 按钮 / 类型 / 呈现（2026-12）

2026-12 规范瘦身时从 `docs/architecture.md` §3.4 搬来的原文：规范只留判据，字段清单、回退规则、真机限制与默认值在这里。文中的 `§` 指原规范的章节。

- **设置 = 预设库 + 引用（单处编辑）**：`NotificationDisplaySettings.presets` 是样式的**唯一存放处**，一条 `NotificationPreset` 是一份完整 `NotificationStyle`（模式 / 通知超时 / 进度移除延时 / 岛细节 / 图标 / 各呈现面独立文案模板 / 胶囊长度 / 强调色 / 通知栏外观 / 实时 / 动作槽位与预设动作 / 聚合 / Toast 模板与停留；**通道行为不在预设里**）；全局（`globalPresetId`）、各 `NotificationKind`（`kindPresetIds`，缺键 = 跟随全局，**PROMPT 缺键回退提示预设**）、识别规则（`RecognitionNotifySpec.presetId`）都只存预设 id，不存样式本身。改样式只能进预设编辑页改预设，引用处只能换引用——不允许再出现「每个类型一份覆盖」的第二处编辑入口。默认预设 `default` 与提示预设 `prompt` 恒存在、可编辑但不可删除；全局 / 类型引用已删除 / 缺失的 id 读时回退默认，**规则引用缺失时回退识别类型的预设**；写入方不必清理（删除预设仍会顺手把规则引用清成 null）。任意预设可「另存为副本」（复制完整样式，已有引用不动）。**模板占位由调用方声明**（记录提醒取习惯 / 待办 / 趋势的并集，识别各自维护 `List<NotificationPlaceholder>`），设置页菜单再叠加内置直给内容 token `{title}` / `{body}` / `{capsule}`（同名时调用方占位优先）；**调用方没提供的占位直接隐藏**，不把 `{name}` 字面量露给用户，模板为空或渲染为空 = 隐藏。**强调色** `NotificationStyle.accentColor` 只染标题 / 高亮，null = 跟随调用方（如习惯色）；岛背景色真机无效，不进模型，且只在超级岛模式生效。**模式适用范围由模型派生**：`NotificationStyle.usesCapsule`（实时 / 超级岛）、`usesIsland`（仅超级岛）与 `usesToast`（仅 Toast）是编辑页、预览、库摘要的唯一判据。**岛卡排版分两态**：**收起态浮岛**由 `IslandLayout`（左块 / 右块各自独立的 `IslandLayoutSide`：块内容 / 主行 / 副行 / 前置小标题模板，`bigIslandArea` 左右图文块）控制；**展开态大卡**由 `IslandCard`（三档图标位置：左应用图标 / 右功能图标 / 无图标纯文本，加展开主·副行模板、分割线、底部提示模板）控制。两套字段互不覆盖；右块的「图标+文本」协议上不生效，不暴露；最小化小胶囊只有图标，文字位置由 SystemUI 定。
- **按钮 = 调用方声明语义、预设管呈现（硬）**：`NotificationActionSpec.target` 只有 `Broadcast` / `Activity` / `Dismiss` / `Collapse` 四种，调用方不设高亮；预设固定 2 个槽位，来源可在「调用方第 1/2 个动作」与「预设动作 1/2」之间选，槽位负责显隐 / 排序 / 样式（无底色 / 彩色文字 / 实底系统蓝 / 跟随强调色 / 自定义；颜色仅超级岛生效）/ 图标 / 文案模板 / 收起三态（null = 跟随动作）。按钮文案模板默认 `{actionTitle}`（动作自身标题），为空或渲染为空 = 隐藏该按钮。岛按钮只有文字：`textButton.actionIcon` 会让 SystemUI 丢掉整个按钮，裸 `miui.focus.actions` 也不会被渲染成动作行（均真机验证）。槽位的 `place` 决定动作落在整行（`textButton`）还是底部提示行标签（`hintInfo.actionInfo`）；提示行标签只有系统默认底色（`colorContentBg` / `actionBgColor` 真机不生效）。卡片文字色（`colorTitle` / `colorContent`）、窄体字（`narrowFont`）、息屏文案（`aodTitle`）与实时活动短文案（`shortCriticalText`）都是预设项，模板走同一套占位表。小岛右侧文字/图标、图标动效、`islandOrder` / `maxSize` / `dismissIsland` / `needCloseAnimation` 与两条分割线同理；预设编辑页顶部有岛卡 / 收起态预览，点预览文字会在下方设置行标出对应项。解析由 `NotificationActionStyle.resolveActions` 纯函数完成（缺失 / 重复来源跳过，截断 2 个）。**预设动作只做通知本地动作**（关闭通知 / 收起岛），不绑定动作库；`Dismiss` / `Collapse` 统一编码成显式广播投给 `:app` 的 `NotificationActionReceiver`（不导出），按钮行为在投递时就固定。
- **通知类型收敛为 4 个（封闭枚举）**：`REMINDER`（记录提醒：习惯 / 待办 / 趋势共用一份预设与一个通道）、`SYSTEM`（系统事件：备份失败 / 运行故障共用）、`RECOGNITION`、`PROMPT`（动作执行提示，原名 TOAST）。类型只决定设置页覆盖行、预设回退、通道、占位与聚合分组；同类型内的行为差异由 `NotificationSpec` 表达，不再按业务拆类型。**旧枚举名不兼容**：删值会让 `AdvancedSettings` 整域重置（D11，先留 `.bak`），不写 serializer / 迁移。
- **同类聚合只补通知栏摘要**：`NotificationAggregationStyle.from`（默认 3，0 = 关）达到阈值时门面补一条 `setGroupSummary` 摘要（永远静默、`GROUP_ALERT_CHILDREN`），个体通知与岛完全不变；每次 post / cancel 后重算，启动 `resyncGroups()` 兜底。
- **Toast 是呈现方式，不是类型**：`NotificationMode.TOAST`（**系统 Toast 浮层**，不需要通知权限、不建通道、不进通知栏，时长只有短 / 长两档）可以被任意类型引用的预设选择；动作执行提示的类型是 `PROMPT`（枚举原名 `TOAST` 已删，不兼容旧数据），默认预设「提示」就是 Toast 模式，缺引用回退提示预设而不是全局预设。`showActionToast` 只给文本 / 图标。**页面操作反馈**（保存 / 复制 / 失败提示等，用户正对前台页面）仍恒系统 Toast，不走通知设置——岛 / 胶囊 / 实时通知在页面前台不显示，读了设置会把这类反馈静默丢掉。通知权限关闭或投递被跳过时，动作提示回退系统 Toast。**胶囊长度** `NotificationStyle.capsuleMaxChars` 为 null 时按类型默认（提示 20、其他 8）；**通知超时** `NotificationStyle.timeoutSeconds` 对一次性通知到点移除，常驻提醒只在超级岛模式作为岛超时。识别规则的**直接执行提示**不再按规则覆盖呈现方式，只保留开关 / 文案 / 图标；通知输出则改为按规则引用预设。
- **一次性通知不展开**：HyperOS 只有 `ongoing` 的焦点通知才肯展开大岛，门面对 `islandOngoing=false` 的 spec 强制关掉自动展开，避免「开关开了没反应」。需要「通知栏可划掉 + 岛可展开」时传 `islandOngoing=true`（识别通知即此形态）。
- **通道行为创建后不可变**：重要级 / 声音 / 震动只在通道首次创建时生效；门面幂等建通道，已存在就不动（重建会清掉用户在系统里对该通道的设置）。设置页必须写明这条限制。
- **一次性通知不展开**：HyperOS 只有 `ongoing` 的焦点通知才展开大岛，门面对 `islandOngoing=false` 的 spec 强制关掉自动展开；需要「通知栏可划掉 + 岛可展开」时传 `islandOngoing=true`（识别通知即此形态）。
- **小图标单源**：默认 `:core:bridge` 的 `ic_notification_luno`（单色）；per-kind 图标是光栅化后的 PNG。不得把 adaptive launcher 图标或彩色图标当小图标（系统会渲染成空白块），也不得在各调用方硬编码图标资源。
