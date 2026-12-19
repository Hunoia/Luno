package luno.arch

/**
 * 模块依赖的唯一事实源（Gradle 构建期强制，不再靠测试里的文本扫描）。
 *
 * 规则变更 = 修改本文件 + 过评审；`luno.arch` 插件在 configuration 阶段比对，
 * 不一致直接让构建失败（`-x test` 也绕不过）。
 */
object ModuleRules {

    /** 允许出现的模块。新增模块必须登记，否则构建失败。 */
    val knownModules: Set<String> = setOf(
        ":core:common", ":core:domain", ":core:config", ":core:bridge", ":core:data", ":core:clipboard-store", ":core:backup", ":core:runtime", ":core:facade", ":core:extension",
        ":ui:design", ":capability:launch", ":capability:ocr", ":capability:qr", ":capability:notify",
        ":capability:appcatalog", ":capability:cutout", ":capability:inpaint", ":capability:alert-effects",
        ":feature:execute", ":feature:actions",
        ":feature:link", ":feature:alert", ":feature:search", ":feature:quickaccess", ":feature:gesture-runtime", ":feature:gesture",
        ":feature:floatball", ":feature:gridpanel", ":feature:annotate",
        ":feature:appcontrol",
        ":feature:settings", ":feature:home",
        ":feature:clipboard",
        ":feature:widget",
        ":feature:picker",
        ":feature:records", ":feature:notes",
        ":app",
    )

    /** 模块 → 允许直接依赖的模块（必须与之完全一致：多一条或少一条都失败）。 */
    val allowList: Map<String, Set<String>> = mapOf(
        ":core:common" to emptySet(),
        ":core:domain" to emptySet(),
        ":core:config" to setOf(":core:domain"),
        ":core:bridge" to setOf(":core:config", ":core:common", ":core:domain"),
        ":core:data" to setOf(":core:config", ":core:common", ":core:domain", ":core:bridge"),
        ":core:backup" to setOf(":core:common", ":core:domain", ":core:config", ":core:data"),
        ":core:clipboard-store" to setOf(":core:common", ":core:domain", ":core:config", ":core:data", ":core:bridge"),
        ":core:runtime" to setOf(":core:clipboard-store", ":core:config", ":core:common", ":core:domain", ":core:bridge", ":core:data"),
        // 门面契约（UI 可见）：只放契约与 DTO，实现留在 :app
        // 效果播放契约：纯 JVM，不依赖任何模块（Request / Handle / 枚举）
        ":core:facade" to setOf(":core:backup", ":core:config", ":core:common", ":core:domain", ":core:data"),
        // 插件 API：所有贡献契约（功能 / 页面 / 动作 / 执行端口）的唯一归属；零实现、无 Compose。
        ":core:extension" to setOf(":core:common", ":core:domain"),
        ":ui:design" to setOf(":core:config", ":core:common", ":core:domain", ":core:extension", ":core:bridge"),
        ":capability:launch" to setOf(":core:config", ":core:common", ":core:domain", ":core:data", ":core:bridge", ":capability:appcatalog"),
        ":capability:appcatalog" to setOf(":core:config", 
            ":core:common", ":core:domain", ":core:bridge", ":ui:design",
        ),
        ":capability:ocr" to setOf(":core:config", ":core:common", ":core:domain"),
        ":capability:qr" to setOf(":core:common", ":core:domain"),
        // 主体分割（一键抠图）：与 ocr 同构，LiteRT 推理，模型随包内置（见 BundledCutoutModel）。
        ":capability:cutout" to setOf(":core:common", ":core:domain"),
        // 内容感知填充（去物）：纯 JVM 算法核心 + Android 位图外壳，无模型资产。
        ":capability:inpaint" to setOf(":core:common"),
        ":capability:alert-effects" to setOf(":core:config", ":core:domain", ":core:bridge", ":ui:design"),
        // 偏差：统一通知门面（LunoNotifier）直接读通用通知设置 NotificationDisplaySettings，
        // 存储门面 ConfigProvider 在 :core:data。否则每个调用方都要各读一遍配置并重抄
        // 「全局 + 按类型覆盖」的合并逻辑（这次统一要终结的正是这种重复）。
        ":capability:notify" to setOf(":core:common", ":core:domain", ":core:bridge", ":core:data"),
        ":feature:execute" to setOf(":core:common", ":core:domain", ":core:bridge", ":core:extension"),
        // 偏差：动作定义/执行器与展示元数据仍同模块（ActionDefinition 完全二分挂账）
        ":feature:actions" to setOf(":core:clipboard-store", ":core:config", 
            ":core:common", ":core:domain", ":core:bridge", ":core:data",
            ":core:runtime", ":feature:execute", ":core:extension", ":ui:design", ":capability:launch",
        ),
        // 识别器的「通知」输出走系统 Notification API（LIVE 胶囊 / 标准通知），
        // 超级岛模式用 :capability:notify 的 FocusTemplate 发布器；呈现机制属于平台能力。
        ":feature:link" to setOf(":core:clipboard-store", ":core:config", 
            ":capability:notify", ":core:extension",
            ":core:common", ":core:domain", ":core:bridge", ":core:data",
            ":core:facade", ":core:runtime", ":ui:design", ":feature:actions",
        ),
        ":feature:alert" to setOf(":core:clipboard-store", 
            ":capability:alert-effects", ":feature:floatball", ":feature:actions", ":feature:clipboard", ":core:extension",
            ":core:common", ":core:domain", ":core:config", ":core:data", ":core:bridge", ":core:facade",
            ":ui:design",
        ),
        ":feature:search" to setOf(":core:config", 
            ":core:common", ":core:domain", ":core:data", ":core:bridge",
            ":ui:design", ":capability:launch", ":capability:appcatalog",
        ),
        // 跨 feature 的聚合页面：只读别人，不被别人依赖
        ":feature:picker" to setOf(":core:clipboard-store", ":core:config", 
            ":core:common", ":core:domain", ":core:bridge", ":core:data",
            ":core:runtime", ":core:facade", ":core:extension", ":ui:design",
            ":feature:actions", ":feature:gridpanel", ":feature:floatball", ":feature:gesture-runtime",
            ":feature:records", ":feature:search", ":capability:appcatalog",
        ),
        ":feature:quickaccess" to setOf(":core:clipboard-store", ":core:config", 
            ":capability:launch", ":core:extension",
            ":core:common", ":core:domain", ":core:bridge", ":core:data",
            ":core:runtime", ":core:facade", ":feature:search", ":ui:design", ":feature:actions",
            ":capability:appcatalog",
        ),
        ":feature:gesture-runtime" to setOf(":core:clipboard-store", ":core:config", 
            ":capability:ocr",
            ":capability:qr",
            ":core:common", ":core:domain", ":core:data", ":core:bridge",
            ":core:runtime", ":feature:actions", ":ui:design",
        ),
        ":feature:gesture" to setOf(
            ":feature:gesture-runtime", ":feature:actions", ":feature:alert",
            ":core:common", ":core:domain", ":core:config", ":core:extension", ":core:facade",
            ":core:data", ":core:bridge", ":core:runtime", ":ui:design",
        ),
        ":feature:floatball" to setOf(":core:clipboard-store", ":capability:alert-effects", ":core:config", 
            ":core:common", ":core:domain", ":core:extension", ":core:bridge", ":core:data",
            ":core:runtime", ":feature:gesture-runtime", ":feature:actions",
            ":feature:link", ":ui:design", ":core:facade",
        ),
        ":feature:gridpanel" to setOf(":core:clipboard-store", ":core:config", 
            ":core:extension", ":capability:launch",
            ":capability:notify",
            ":capability:appcatalog",
            ":core:common", ":core:domain", ":core:bridge", ":core:data",
            ":core:runtime", ":feature:actions",
            ":feature:execute", ":feature:quickaccess", ":feature:search",
            ":ui:design", ":feature:records",
        ),
        ":feature:annotate" to setOf(":core:clipboard-store", ":core:common", ":core:domain", ":core:bridge", ":core:data", ":ui:design", ":capability:cutout", ":capability:inpaint"),
        // 剪贴板管理页：读写唯一入口在 :core:data，OCR 结果页经 :core:facade 注入
        ":feature:clipboard" to setOf(":core:clipboard-store", ":core:config", 
            ":core:common", ":core:domain", ":core:extension", ":core:bridge", ":core:data",
            ":core:facade", ":ui:design",
        ),
        // 应用冻结管理页：清单/禁用状态/写入点都在 capability:launch，不自建 PackageManager 扫描。
        ":feature:appcontrol" to setOf(
            ":core:extension",
            ":capability:launch",
            ":capability:appcatalog",
            ":core:common", ":core:domain", ":core:bridge", ":core:data",
            ":ui:design",
        ),
        // 通用设置页（通知 / 权限 / 状态栏 / 小窗 / 指针 / 图标包 / 模型 / 日志 / 自动备份）。
        // 只经门面读写配置，不依赖 `:app` 的 domain 组装；设置行（`SettingsContributor`）
        // 也由本模块声明，`:feature:home` 只聚合渲染。
        ":feature:settings" to setOf(":core:backup", 
            ":core:common", ":core:config", ":core:domain", ":core:extension", ":core:bridge",
            ":core:data", ":core:runtime", ":core:facade", ":ui:design",
            ":feature:actions", ":feature:records", ":feature:link", ":feature:quickaccess", ":feature:search",
            ":capability:appcatalog", ":capability:notify", ":feature:gesture-runtime",
        ),
        // 主页 + 设置 tab：跨 feature 的聚合页，但只依赖「自己渲染的内容 + 带参路由」：
        // 一级 tab 的内容来自 records / actions，外观页复用 floatball 的调色板行，
        // 手势编辑与调色板查看是带参页（只能持 route）。其余入口一律走页面 id。
        ":feature:home" to setOf(":feature:notes", ":core:clipboard-store", 
            ":core:common", ":core:config", ":core:domain", ":core:extension", ":core:bridge",
            ":core:data", ":core:runtime", ":core:facade", ":ui:design",
            ":feature:actions", ":feature:alert", ":feature:floatball",
            ":feature:gesture-runtime", ":feature:gesture", ":feature:records",
        ),
        // 记录域（待办 / 习惯 / 趋势 / 记账）：四类记录共享记录中心聚合、撤销条与提醒调度，
        // 因此同模块；面板内嵌小部件（gridpanel/internal）反过来依赖本模块，方向只能
        // gridpanel → records。记账图标选择复用 feature:actions 的单一实现（已知边）。
        // 笔记域：从记录中心抽出；records 单向依赖 notes。
        ":feature:notes" to setOf(":core:bridge", ":core:clipboard-store", ":core:config", ":core:data", ":ui:design"),
        ":feature:records" to setOf(":feature:notes", ":core:clipboard-store", ":core:config", 
            ":core:common", ":core:domain", ":core:extension", ":core:data", ":core:bridge",
            ":ui:design", ":feature:actions", ":capability:notify",
        ),
        // 桌面小部件（Glance）：主进程运行，直读 MultiProcess DataStore；复用 gridpanel 域门面
        // 与跳转 extras（HabitExtras/TodoExtras），不触碰 app 层。
        ":feature:widget" to setOf(":core:config", ":core:common", ":core:domain", ":feature:gridpanel", ":feature:records", ":ui:design"),
        ":app" to (knownModules - ":app"),
    )

    /** 插件进程归属。 */
    enum class PluginProcess { MAIN, SERVICE, BOTH }

    /**
     * 一条插件声明：功能模块 → 贡献者对象 FQN + 进程归属。
     *
     * 这是「模块自声明」的唯一登记点：`:app` 构建期据此生成注册表，
     * 新增插件不改 `:app` 的任何 Kotlin 文件。
     */
    data class PluginSpec(
        val contributor: String,
        val process: PluginProcess = PluginProcess.BOTH,
    )

    /** 已登记的功能插件；键必须是 `:feature:*` 模块。 */
    val plugins: Map<String, PluginSpec> = mapOf(
        // 页面清单要在 :service 的搜索索引里可见，因此两边都装（页面是纯数据，不含 UI）。
        ":feature:records" to PluginSpec("hunoia.luno.records.RecordsFeature", PluginProcess.BOTH),
        ":feature:clipboard" to PluginSpec("hunoia.luno.clipboard.ui.ClipboardFeature", PluginProcess.BOTH),
        ":feature:link" to PluginSpec("hunoia.luno.link.RecognitionFeature", PluginProcess.BOTH),
        ":feature:quickaccess" to PluginSpec("hunoia.luno.quickaccess.QuickAccessFeature", PluginProcess.MAIN),
        ":feature:floatball" to PluginSpec("hunoia.luno.floatball.FloatBallFeature", PluginProcess.MAIN),
        ":feature:alert" to PluginSpec("hunoia.luno.alert.AlertFeature", PluginProcess.MAIN),
        ":feature:gesture" to PluginSpec("hunoia.luno.gesture.settings.GestureSettingsFeature", PluginProcess.MAIN),
        ":feature:gridpanel" to PluginSpec("hunoia.luno.gridpanel.GridPanelFeature", PluginProcess.MAIN),
        ":feature:appcontrol" to PluginSpec("hunoia.luno.appcontrol.AppControlFeature", PluginProcess.MAIN),
        ":feature:actions" to PluginSpec("hunoia.luno.actions.ActionsFeature", PluginProcess.MAIN),
        ":feature:picker" to PluginSpec("hunoia.luno.picker.PickerFeature", PluginProcess.MAIN),
        ":feature:settings" to PluginSpec("hunoia.luno.settings.SettingsFeature", PluginProcess.MAIN),
        ":feature:home" to PluginSpec("hunoia.luno.home.HomeFeature", PluginProcess.MAIN),
    )

    /** 允许用 `api(project(...))` 做契约性再导出的模块（其余一律 `implementation`）。 */
    val apiProjectExporters: Set<String> = setOf(
        // LunoScreen/LunoSheet 的公开参数含 HazeState
        ":ui:design",
        // 门面接口的签名里直接出现 domain / data 的 DTO，属于契约性再导出；LocalFacades 也在这里
        ":core:facade",
        // ConfigProvider（配置读取入口）的公共签名直接暴露 config 模型，属于契约性再导出：
        // 消费者（notify / feature:*）经 :core:data 拿到配置类型，无需各自重复声明 :core:config。
        ":core:data",
        // runtime 的公开快照 / 事件类型里出现 config 模型，同理再导出。
        ":core:runtime",
    )

    /**
     * 模块角色。决定「谁能依赖谁」的层法定向，独立于 [allowList] 的逐边白名单：
     * 即使有人同步改 [allowList]，也不能让低层反向依赖高层。
     *
     * 角色由模块路径前缀唯一决定（见 [roleOf]）：
     * `:core:*` → CORE，`:capability:*` → CAPABILITY，`:feature:*` → FEATURE，
     * `:ui:*` → UI，`:app` → APP。
     */
    enum class ModuleRole { CORE, CAPABILITY, FEATURE, UI, APP }

    fun roleOf(module: String): ModuleRole =
        when {
            module == ":app" -> ModuleRole.APP
            module.startsWith(":core:") -> ModuleRole.CORE
            module.startsWith(":capability:") -> ModuleRole.CAPABILITY
            module.startsWith(":feature:") -> ModuleRole.FEATURE
            module.startsWith(":ui:") -> ModuleRole.UI
            else -> error("未知模块角色：$module（模块路径必须以 :core:/:capability:/:feature:/:ui: 开头，或是 :app）")
        }

    /** 源角色 → 允许直接依赖的目标角色集合。低层不得反向依赖高层。 */
    val allowedDependencyRoles: Map<ModuleRole, Set<ModuleRole>> = mapOf(
        // core 只能依赖 core（保持层内单向：common/domain/bridge/data/runtime/facade/config）
        ModuleRole.CORE to setOf(ModuleRole.CORE),
        // ui 只渲染，只能依赖 core 契约 / 平台边界 / 渲染原语
        ModuleRole.UI to setOf(ModuleRole.CORE),
        // capability 只依赖 core / ui（渲染原语）/ 其他 capability，禁止依赖任何 feature
        ModuleRole.CAPABILITY to setOf(ModuleRole.CORE, ModuleRole.UI, ModuleRole.CAPABILITY),
        // feature 可依赖 core / ui / capability / 其他 feature
        ModuleRole.FEATURE to
            setOf(ModuleRole.CORE, ModuleRole.UI, ModuleRole.CAPABILITY, ModuleRole.FEATURE),
        // 组装根可依赖全部
        ModuleRole.APP to ModuleRole.entries.toSet(),
    )
}
