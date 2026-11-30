# capability:notify — 通知呈现（超级岛 / 实时 / 标准）

提醒类通知的统一呈现能力。**业务通知的唯一入口是 `LunoNotifier`**（本模块）；
底层契约在 `:core:domain`（`NotificationPresenter` / `IslandNotificationSpec` /
`IslandPublishResult` / `NotificationSpec`）。绕过机制的否决路线与最终结论见
[docs/archive.md](../../docs/archive.md) §13。

## 门面（LunoNotifier）

所有业务通知都经这里发，调用方只交 `NotificationSpec`（内容 + 业务行为）：

- 门面负责：读 `NotificationDisplaySettings`（预设库 + 全局 / 类型 / Toast 引用）、
  套标题 / 正文 / 胶囊模板、按类型的胶囊截断、幂等建通道、岛 → 实时 → 标准回退链、
  小图标选择（调用方 PNG → 类型设置 PNG → Luno 默认）。
- 调用方负责：通道 id / 名称、通知 id、占位表、常驻语义（`ongoing` / `islandOngoing`）、
  动作、点击 Intent、强调色、进度、静默标志。门面不按 kind 写业务分支。
- 生命周期也归门面：`post` / `cancel` / `isActive` / `ensureChannel` / `warmupIsland`，
  进程内单例（`LunoNotifier.get(context)`）。
- 门禁：`app/src/test/.../arch/NotificationSinglePortTest.kt` —— 除本模块与两个前台服务外，
  任何文件 import `Notification.Builder` / `NotificationChannel` 直接失败。

## 底层契约

- `NotificationPresenter.probeIslandCapability()`：纯读探测，返回 `READY` / `FALLBACK` /
  `OTHER_ANDROID`，进程内缓存。
- `NotificationPresenter.publishIsland(spec)`：suspend，执行「切 XMSF → 焦点通知 →
  校验窗口 → 恢复」原子事务；返回 `Posted` / `Rejected` / `Unsupported` / `Failed`。
  调用方按结果执行回退链（LIVE → STANDARD），内容与通道始终归调用方。
- `IslandNotificationSpec`：通道、通知 id、标题 / 正文 / 胶囊摘要、展开与超时、**强调色与背景色分开**
  （`accentColor` 只用于标题 / 高亮，`backgroundColor` 才是 `bgInfo.colorBg`；默认都不染，跟随系统）、
  点击 Intent URI、最多 2 个动作。PendingIntent 不进契约层，由发布器按
  `IslandIntentKind`（ACTIVITY / BROADCAST）构建。
- `IslandActionSpec.collapseOnClick`：点击后是否让 SystemUI 立刻收岛。需要展示结果的
  动作（习惯「+1」）传 `false`，由发布方重投新内容。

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
- **动作形态**：`textButton[i]` 用 `type=2`（文字按钮）+ `actionIntentType=1` + `action`
  键；对应 `miui.focus.actions` Bundle 的值必须是 `Notification.Action`（含有效 Icon）。
  **裸 PendingIntent 不行**：按钮能渲染，点击零反应（无广播、无异常日志）。
  `clickWithCollapse` 按动作给（`IslandActionSpec.collapseOnClick`）：默认 `true`（一按就收），
  需要展示结果的动作写 `false`，否则点击瞬间岛就被收走，用户看不到重投的进度。
- **进度呈现**（实测结论）：
  - 岛上进度只认**顶层** `param_v2.progressInfo{progress, colorProgress}`：真机渲染成卡片内
    横条。**`colorProgress` 必填**——缺了整段组件被静默丢弃（`progress` 单给无效），所以没
    强调色时也写默认色 `DEFAULT_PROGRESS_COLOR`。`bigIslandArea.progressTextInfo` 不需要
    （单独给也不出）；`multiProgressInfo` / 小岛 `combinePicInfo` 环仍无效果。
    进度条出现时卡片切成进度版式，分割线与 `hintInfo` 提示行都不显示（两者不要同时配）。
  - 通知栏：`NotificationProgress`（本模块）用 API 36 原生 `Notification.ProgressStyle`，
    但**只能用于标准模式**：实时 / 岛模式下系统会按进度卡渲染，把岛和动作按钮吃掉。
  - `target ≤ 1` 不表现进度（没有进度语义）。
- **背景与强调色分开**：`bgInfo{type:1,colorBg}` 只由 `backgroundColor` 驱动。曾把业务强调色
  （习惯色）当背景，整块岛被染成习惯颜色；现在默认不染背景，跟随系统。**强调色可以进预设**
  （`NotificationStyle.accentColor`）：null = 跟随调用方，非空则覆盖调用方，只染
  `colorTitle` / `colorTitleDark` / `highlightColor` 与进度色；`bgInfo.colorBg` 真机不生效，
  所以预设里不提供背景色。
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
  `hintInfo{type:1,title}` 提供卡片底部提示行（`IslandCard.hint`，空 = 不显示）。
- **两套版式都可配**：
  - 收起态 `NotificationIslandStyle.layout` → `IslandLayout`（左块 / 右块 / 收起主行 /
    收起副行），组装在文件级纯函数 `islandCollapsedArea`；
  - 展开态 `NotificationIslandStyle.card` → `IslandCard`（图标位置 / 展开主行 / 展开副行 /
    分割线 / 底部提示），组装在 `islandCardJson`。
  JVM 单测 `IslandLayoutPayloadTest` / `IslandCardPayloadTest` 直接断言 JSON。约束：默认版式
  与历史 payload 一致；主行缺文案按「来源 → 胶囊摘要 → 标题」回退（主行下拉不含「无」，
  避免死选项）；副行缺文案直接省略（回退会与主行重复）；岛上文本一律单行化；右块的
  「图标+文本」协议上不生效，不暴露。最小化小岛（`smallIslandArea`）协议上只有图标槽，
  **文本位置由 SystemUI 决定，不参与排版**。
- **Toast 胶囊长度独立**：`NotificationDisplaySettings.toastCapsuleMaxChars`（默认 20，
  档位 12/16/20/24/28/不截断）只作用于 Toast 的岛 / 胶囊呈现，不跟预设的
  `capsuleMaxChars`（默认 8）混用。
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
  （识别「挂到超级岛」）必须 `ongoing=true`，与习惯提醒同路；`ongoing=false` 只留给设计上
  就弹胶囊的一次性事件（备份失败）。代价：`setTimeoutAfter` 只在 `!ongoing` 时设，所以
  `ongoing=true` 的岛设了 `timeoutSeconds>0` 时，岛到点收起、通知栏条目留到用户点「完成」。
- **小图标**：默认 `:core:bridge` 的 `ic_notification_luno`（单色）；类型设置或调用方给了
  PNG 就用它，解码失败静默回退 Luno。岛 logo 仍默认用应用图标（彩色品牌标记）。

## 设置模型

`NotificationDisplaySettings`：

- `presets: List<NotificationPreset>` — **样式的唯一存放处**：一条预设 = 名字 + 一份完整
  `NotificationStyle`（模式、`island`（自动展开 / 停留 / 断网 / 外发光 / 通知栏 / 拖拽分享 /
  超时 / 卡片排版 / 进度条）、`channel`（重要级 / 声音 / 震动）、`icon` + `iconPath`、
  `titleTemplate` / `textTemplate` / `capsuleTemplate`、`capsuleMaxChars`）。
- 引用：`globalPresetId`（全局）、`kindPresetIds`（按 `NotificationKind`，缺键 = 跟随全局）、
  `toastPresetId`（Toast）。改样式只能改预设；引用处只换 id。
- `DEFAULT_PRESET_ID` 恒存在、可编辑但不可删；引用到已删除 / 缺失的 id 读时回退默认。
- `toastPresentation` / `progressDismissSeconds` 是单列设置（Toast 不是 kind）。
- 默认值 = 迁移前各通知器硬编码的行为；通道重要级缺省按类型（提醒类 HIGH、一次性 DEFAULT）。

**通道行为创建后不可变**：重要级 / 声音 / 震动只对新建通道生效；`ensureChannel` 发现通道
已存在就不动（重建会清掉用户在系统里的通道设置）。设置页对此有明确提示。

## 使用方

- `HabitReminderNotifier`（`:gridpanel`）：HABIT，两个 broadcast 动作——「完成」（打卡，幂等）、
  「推迟 N 分钟」（N 取自习惯设置，收起当前提醒并挂一次性闹钟）。多次习惯的「+1」按
  `collapseOnClick = false` 投递，点击后由调用方重投新进度；「点击后到时移除」由
  `ProgressNotificationDismisser` 编排（延时读通用通知设置），不属于本模块。
- `TodoReminderNotifier`（`:gridpanel`）：TODO，常驻，「完成」/「推迟」两个动作。
- `TrendReminderNotifier`（`:gridpanel`）：TREND，一次性、默认标准通知，可被用户改成岛/实时。
- `AutoBackupNotifier`（`:app`）：BACKUP，一次性短岛（「岛超时 = 不限」时兜底 5 分钟），无动作。
- `IncidentNotifier`（`:app`）：INCIDENT，崩溃 / ANR 汇总成一条，文案不开放模板。
- `RecognitionNotifier`（`:feature:link`）：RECOGNITION，每规则模板与呈现档覆盖；
  通知栏可划掉、岛仍 ongoing（`islandOngoing = true`），带「完成」按钮。
- `ConfigurableToastPresenter`（`:app`）：Toast 提示，传显式 `style`（读 Toast 预设，
  不参与按类型引用）。
- `NotificationSettingsScreen`（`:app`）：全局 / 各类型 / Toast 的**预设引用**页；
  `NotificationPresetLibraryScreen` + `NotificationPresetEditorScreen` 是样式的唯一编辑入口
  （新建 / 改名 / 删除 / 编辑）。「发送测试通知」有普通与进度两条（进度测试假数据 1/3，
  点 +1 只改内存计数，验进度组件 / 多动作布局 / 自动移除）。

Toast 不在此模块：系统 Toast 是平台原语，唯一入口在 `:core:bridge`
（`bridge.ui.showToast` / `showToastLong`），归位理由见 `docs/archive.md` §14。

## 调试

真机验证「测试发送」在 `NotificationSettingsScreen` 的「发送测试通知」入口
（`HabitReminderNotifier.showTest`，progress 参数走进度组件 / 多动作布局 / 自动移除）。
调试构建的 `IslandProbeReceiver`（adbd 直接投递 focus 通知）已随提醒栈迁入
`:feature:gridpanel` 的调试变体移除，不再保留 adb 广播入口。

日志 tag：`NotifyPresenter`（判定链 / 结果）、`XmsfGate`（防火墙链与恢复）、
`IslandProbe`（能力条件）。
