package hunoia.luno.config.model.notification

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 一份完整的呈现样式（模式 / 岛 / 图标 / 通知栏文案 / 胶囊 / 超时 / 进度移除 / 实时 / 动作 / 聚合）。
 *
 * 每个呈现面各自持有文案模板（通知栏 `shade.titleTemplate/textTemplate`、Toast
 * `toastTextTemplate`、实时短文案、岛 ticker / 收起态 / 展开卡 / 进度 / 小岛各字段），
 * 不再有全局标题 / 正文 / 胶囊模板。模板占位 = 调用方业务占位 + 内置直给内容 token
 * `{title}` / `{body}` / `{capsule}`（同名时调用方占位优先）；**模板为空或渲染为空 = 该字段
 * 不显示**，不回落其它文案。调用方没提供的占位直接删除，不把 `{name}` 露给用户。
 * 图标为 null = 默认 Luno 单色图标；[icon] 非空时 [iconPath] 是保存时落盘的 PNG
 * （路径失效自动回退默认图标）。
 *
 * **通道行为（重要级 / 声音 / 震动 / 角标）不在本模型里**：通道创建后不可变，归
 * `:capability:notify` 的通道注册表与系统设置页。
 */
@Serializable
@Keep
data class NotificationStyle(
    val mode: NotificationMode = NotificationMode.DEFAULT,
    val island: NotificationIslandStyle = NotificationIslandStyle(),
    val icon: String? = null,
    val iconPath: String? = null,
    /**
     * 胶囊 / 状态栏短文案上限（字符数）；null = 按类型默认
     * （[NotificationKind.defaultCapsuleMaxChars]：动作提示 20，其他 8）；0 = 不截断。
     */
    val capsuleMaxChars: Int? = null,
    /**
     * 通知超时秒数；0 = 不设超时。
     *
     * 一次性通知到点移除；常驻提醒只在超级岛模式作为岛超时生效（通知栏条目留到用户处理）。
     * Toast 模式读 [toastSeconds]，不读这里。
     */
    val timeoutSeconds: Int = 0,
    /**
     * 进度类通知（点了会更新进度的，如习惯「+1」）点击后自动移除整条通知的延时（秒）。
     *
     * 0 = 不移除（可继续点）。到点前再点一次会重置计时；达标立即移除。读的是**该类型引用
     * 的预设**，不是全局单列设置，所以每份预设可以有自己的收尾节奏。
     */
    val progressDismissSeconds: Int = DEFAULT_PROGRESS_DISMISS_SECONDS,
    /**
     * 强调色（ARGB）；null = 跟随调用方（如习惯色）。
     *
     * 真机只染 `colorTitle` / `highlightColor`（标题与高亮），**不改岛背景**——
     * `bgInfo.colorBg` 在 HyperOS 4 上不生效，故不进模型。只对超级岛生效。
     */
    val accentColor: Int? = null,
    /** 岛背景色（`bgInfo.colorBg`）；null = 跟随系统。 */
    val backgroundColor: Int? = null,
    /** 通知栏外观（标准 / 实时 / 岛的条目共用）。 */
    val shade: NotificationShadeStyle = NotificationShadeStyle(),
    /** 实时活动专属。 */
    val live: NotificationLiveStyle = NotificationLiveStyle(),
    /** 动作按钮的预设级默认。 */
    val actions: NotificationActionStyle = NotificationActionStyle(),
    /** 同类聚合。 */
    val aggregation: NotificationAggregationStyle = NotificationAggregationStyle(),
    /** Toast 模式停留秒数（2 / 3 / 5 / 10）。 */
    val toastSeconds: Int = DEFAULT_TOAST_SECONDS,
    /** Toast 文案模板；空 = 不弹（模板结果为空即隐藏）。 */
    val toastTextTemplate: String = "{body}",
) {
    /** 胶囊短文案只用于实时 / 超级岛；标准通知与 Toast 不读。 */
    val usesCapsule: Boolean get() = mode == NotificationMode.LIVE || mode == NotificationMode.ISLAND

    /** 超级岛专属设置（岛细节 / 版式 / 进度 / 强调色）只在超级岛模式生效。 */
    val usesIsland: Boolean get() = mode == NotificationMode.ISLAND

    /** Toast 模式：3 秒浮层、不进通知栏常驻、不响应动作。 */
    val usesToast: Boolean get() = mode == NotificationMode.TOAST

    /** 是否配置了任一条呈现文案模板；规则页用它提示「预设会覆盖规则文案」。 */
    val hasContentTemplates: Boolean
        get() = shade.titleTemplate != "{title}" ||
            shade.textTemplate != "{body}" ||
            toastTextTemplate != "{body}" ||
            island.tickerTemplate != "{capsule}" ||
            island.aodTitleTemplate.isNotBlank() ||
            island.layout != IslandLayout() ||
            island.card != IslandCard() ||
            island.smallArea.textTemplate.isNotBlank() ||
            island.progress != IslandProgressStyle()

    companion object {
        /** 非动作提示类型的默认胶囊长度；HyperOS 实测超过约 8 字会被系统裁掉。 */
        const val DEFAULT_CAPSULE_MAX_CHARS = 8

        /** 胶囊截断可选档位（字符）；null = 按类型默认，0 = 不截断。 */
        val CAPSULE_MAX_CHARS_OPTIONS = listOf<Int?>(null, 4, 6, 8, 10, 12, 0)

        /** 通知超时可选档位（秒）：不限 / 5 分钟 / 30 分钟 / 1 小时。 */
        val TIMEOUT_SECONDS_OPTIONS = listOf(0, 300, 1800, 3600)

        /** Toast 默认停留 3 秒。 */
        const val DEFAULT_TOAST_SECONDS = 3

        /** Toast 停留可选档位（秒）。 */
        val TOAST_SECONDS_OPTIONS = listOf(2, 3, 5, 10)

        /** 进度类通知点击后的自动移除延时默认 30 秒：够看清进度、也够补点。 */
        const val DEFAULT_PROGRESS_DISMISS_SECONDS = 30

        /** 自动移除延时可选档位（秒）；0 = 不移除。 */
        val PROGRESS_DISMISS_SECONDS_OPTIONS = listOf(0, 10, 30, 60, 120)
    }
}

/**
 * 一条通知预设：**完整**的一份呈现样式（模式 / 通知超时 / 岛 / 图标 / 模板 / 胶囊长度 /
 * 强调色 / 通知栏 / 实时 / 动作 / 聚合）。
 *
 * 预设是样式的唯一存放处：全局、各通知类型（含 [NotificationKind.PROMPT]）、识别规则都只引用
 * 预设 id，不各自存样式。改样式只能改预设（默认预设与动作提示预设除外——它们可编辑但不可删除；
 * 全局 / 类型引用删预设后回退默认，识别规则引用则回退识别类型的预设）。
 */
@Serializable
@Keep
data class NotificationPreset(
    val id: String,
    val name: String,
    val style: NotificationStyle = NotificationStyle(),
)

/**
 * 通用通知显示设置（D11：不做旧配置兼容，字段重排即迁移到默认值）。
 *
 * 结构 = 预设库 [presets] + 引用（全局 / 按 [NotificationKind]；识别规则另有
 * `RecognitionNotifySpec.presetId`）。所有通知都经过 `:capability:notify` 的统一门面，
 * 门面只读这里，调用方不各自解析设置。
 *
 * **引用语义**：类型引用为空 = 跟随全局；全局 / 类型引用一个已删除的 id = 回退默认预设
 * （读时兜底，不要求写入方清理）。[NotificationKind.PROMPT] 缺引用时回退「动作提示」预设，
 * 而不是全局预设。调用方的预设覆盖（[styleFor] 的 `presetIdOverride`）缺失时回退该类型的
 * 预设。默认预设恒存在，因此 [styleFor] 永远有结果。
 *
 * **通道行为不在本模型里**：重要级 / 声音 / 震动 / 角标归 `:capability:notify` 的通道注册表，
 * 通道创建后不可变，改行为只能在系统通道设置里调整。
 */
@Serializable
@Keep
data class NotificationDisplaySettings(
    val presets: List<NotificationPreset> = DEFAULT_PRESETS,
    /** 全局预设 id（未单独指定类型的通知都走它）。 */
    val globalPresetId: String = DEFAULT_PRESET_ID,
    /** 按类型的预设引用；缺键 = 跟随全局（[NotificationKind.PROMPT] 例外，缺键走提示预设）。 */
    val kindPresetIds: Map<NotificationKind, String> = emptyMap(),
) {
    /** 按 id 找预设；不存在返回 null。 */
    fun preset(id: String): NotificationPreset? = presets.firstOrNull { it.id == id }

    /** 按 id 取预设；缺失 / 已删除回退默认预设（默认预设总在）。 */
    fun effectivePreset(id: String): NotificationPreset = preset(id)
        ?: preset(DEFAULT_PRESET_ID)
        ?: presets.firstOrNull()
        ?: NotificationPreset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME)

    /** [kind] 的最终生效预设：类型引用 → （动作提示）提示预设 → 全局 → 默认。 */
    fun presetFor(kind: NotificationKind): NotificationPreset {
        val assignedId = kindPresetIds[kind]
        if (assignedId != null) preset(assignedId)?.let { return it }
        if (kind == NotificationKind.PROMPT) {
            preset(PROMPT_PRESET_ID)?.let { return it }
            return PROMPT_PRESET
        }
        return effectivePreset(globalPresetId)
    }

    /** [kind] 的最终生效样式：类型引用 → 全局 → 默认。 */
    fun styleFor(kind: NotificationKind): NotificationStyle = presetFor(kind).style

    /**
     * 带调用方预设覆盖的生效样式。
     *
     * [presetIdOverride] 非空且存在时用它；**不存在（预设已删除）回退 [kind] 的预设**，
     * 不是默认预设——规则的单独覆盖失效后应回到用户给该类型设的基线。
     */
    fun styleFor(
        kind: NotificationKind,
        presetIdOverride: String?,
    ): NotificationStyle = presetIdOverride?.let { preset(it)?.style } ?: styleFor(kind)

    /** 最终使用 [presetId] 的通知类型（含 PROMPT 缺键回退提示预设）。 */
    fun kindsReferencing(presetId: String): Set<NotificationKind> = NotificationKind.entries
        .filter { kind -> presetFor(kind).id == presetId }
        .toSet()

    /** 显式覆盖默认值的类型（PROMPT 指向提示预设不算覆盖）。 */
    fun overriddenKinds(): Set<NotificationKind> = kindPresetIds.filter { (kind, presetId) ->
        !(kind == NotificationKind.PROMPT && presetId == PROMPT_PRESET_ID)
    }.keys

    /**
     * 是否有任何被引用的预设会用到超级岛 —— 决定启动时要不要做鉴权预热。
     *
     * [extraPresetIds] 给调用方补「不在全局 / 类型引用里」的预设（如识别规则的逐规则
     * 预设引用），否则规则单独选岛预设时启动预热会漏。
     */
    fun usesIsland(extraPresetIds: Collection<String> = emptyList()): Boolean {
        if (NotificationKind.entries.any { presetFor(it).style.mode == NotificationMode.ISLAND }) {
            return true
        }
        return extraPresetIds.any { effectivePreset(it).style.mode == NotificationMode.ISLAND }
    }

    /** 改某条预设的样式（唯一修改入口）。 */
    fun updatePresetStyle(
        id: String,
        transform: (NotificationStyle) -> NotificationStyle,
    ): NotificationDisplaySettings = copy(
        presets = presets.map { if (it.id == id) it.copy(style = transform(it.style)) else it },
    )

    /** 重命名预设；空名保留原名（设置页允许输入中间态）。 */
    fun renamePreset(id: String, name: String): NotificationDisplaySettings = copy(
        presets = presets.map {
            if (it.id == id && name.isNotBlank()) it.copy(name = name) else it
        },
    )

    /** 追加预设（id 重复时替换）。 */
    fun addPreset(preset: NotificationPreset): NotificationDisplaySettings = copy(
        presets = presets.filterNot { it.id == preset.id } + preset,
    )

    /** 另存为副本：复制 [id] 的样式到 [newId]（新预设插在末尾，不改引用）。 */
    fun duplicatePreset(id: String, newId: String, name: String): NotificationDisplaySettings {
        val source = effectivePreset(id)
        return addPreset(NotificationPreset(id = newId, name = name, style = source.style))
    }

    /**
     * 删除预设：默认预设与动作提示预设不可删；全局 / 类型引用回退默认。
     *
     * 识别规则的逐规则引用不在本对象里，由调用方删除时一并清成 null（跟随识别类型）。
     */
    fun deletePreset(id: String): NotificationDisplaySettings {
        if (id == DEFAULT_PRESET_ID || id == PROMPT_PRESET_ID) return this
        return copy(
            presets = presets.filterNot { it.id == id },
            globalPresetId = if (globalPresetId == id) DEFAULT_PRESET_ID else globalPresetId,
            kindPresetIds = kindPresetIds.mapNotNull { (kind, presetId) ->
                when {
                    presetId != id -> kind to presetId

                    // PROMPT 被删引用时清键：读时回退「提示」预设，而不是落回默认预设。
                    kind == NotificationKind.PROMPT -> null

                    else -> kind to DEFAULT_PRESET_ID
                }
            }.toMap(),
        )
    }

    /** 给某个通知类型指定预设；`null` = 跟随全局（动作提示回退提示预设）。 */
    fun assignPreset(kind: NotificationKind, presetId: String?): NotificationDisplaySettings = copy(
        kindPresetIds = if (presetId == null) {
            kindPresetIds - kind
        } else {
            kindPresetIds + (kind to presetId)
        },
    )

    companion object {
        /** 默认预设 id：恒存在、不可删除，未配置时所有通知都用它。 */
        const val DEFAULT_PRESET_ID = "default"

        /** 默认预设显示名。 */
        const val DEFAULT_PRESET_NAME = "默认"

        /** 动作提示预设 id：缺引用时用它，默认呈现方式是 Toast。 */
        const val PROMPT_PRESET_ID = "prompt"

        /** 动作提示预设显示名。 */
        const val PROMPT_PRESET_NAME = "提示"

        /** 动作提示的兜底预设（配置里没有该预设时读时用）。 */
        val PROMPT_PRESET: NotificationPreset = NotificationPreset(
            id = PROMPT_PRESET_ID,
            name = PROMPT_PRESET_NAME,
            style = NotificationStyle(mode = NotificationMode.TOAST),
        )

        /** 出厂预设：默认（标准）+ 动作提示（Toast）。 */
        val DEFAULT_PRESETS: List<NotificationPreset> = listOf(
            NotificationPreset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME),
            PROMPT_PRESET,
        )
    }
}
