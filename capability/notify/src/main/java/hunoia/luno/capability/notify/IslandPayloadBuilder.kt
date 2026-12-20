package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.config.model.notification.IslandLogoAnim
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandProgressPlacement
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.core.domain.IslandHint
import hunoia.luno.core.domain.IslandNotificationSpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * `miui.focus.param`（FocusTemplate V3）payload 的纯函数构建器。
 *
 * 不碰 Android：JSON 组装、模板替换后的字段映射、颜色 / 转义全部在这里，
 * 发布事务（XMSF 绕过 / 校验窗口）留在 [IslandPublisher]。
 * 字段契约参考 HyperIsland-ToolKit / HyperNotification / SubwayIsland 的构建器。
 */
internal object IslandPayloadBuilder {

    const val KEY_LOGO = "miui.focus.pic_island_logo"
    const val BUSINESS_NAME = "custom_island"
    const val FOCUS_V3_SERIAL_NAME =
        "com.xzakota.hyper.notification.focus.FocusNotification.FocusTemplateFactory.V3"
    const val MAX_FOCUS_PARAM_BYTES = 3_072
    const val MAX_ISLAND_ACTIONS = 2
    const val BASE_INFO_TYPE = 2
    const val HINT_TYPE_TEXT = 1
    const val ACTION_INTENT_TYPE_PENDING = 1
    const val ACTION_TYPE_TEXT = 2
    const val DEFAULT_PROGRESS_COLOR = "#FF3D7EFF"
    const val DEFAULT_PROGRESS_UNREACH_COLOR = "#223482FF"
    const val OUT_EFFECT_OUTER_GLOW = "outer_glow"
    const val SHARE_TEXT_MAX = 32
    const val SHARE_CONTENT_MAX = 80

    /** 组装 `param_v2`（不包外层 `type / param_v2` 信封）。 */
    fun paramV2(
        spec: IslandNotificationSpec,
        accentHtml: String?,
        includeTextButton: Boolean,
    ): JSONObject = JSONObject()
        .put("protocol", 1)
        .put("business", BUSINESS_NAME)
        .put("ticker", islandEscapeHtml(spec.tickerText.ifBlank { spec.capsuleText.ifBlank { spec.title } }))
        .apply {
            if (spec.tickerIcon) put("tickerPic", IslandPayloadBuilder.KEY_LOGO)
        }
        .apply {
            if (spec.aodTitle.isNotBlank()) {
                put("aodTitle", islandEscapeHtml(spec.aodTitle))
                if (spec.aodIcon) put("aodPic", IslandPayloadBuilder.KEY_LOGO)
            }
        }
        // 保持通知可更新：不可更新的焦点通知被 SystemUI 视为一次性，点击即收走。
        .put("updatable", spec.updatable)
        .put("reopen", spec.reopen.jsonValue)
        .put("filterWhenNoPermission", spec.filterWhenNoPermission)
        // 浮出开关必须同值（README「浮出开关必须同值」）：enableFloat / islandFirstFloat
        // （及 extras 的 miui.enableFloat / miui.island.firstFloat）都写 spec.autoExpand。
        // enableFloat=false 时小岛胶囊照常出现、只是不展开（真机复核；旧结论
        // 「首发 noFloat 就不出胶囊」不成立）。曾把 enableFloat 恒 true 只让
        // islandFirstFloat 跟随开关 → 自动展开开关拨了没反应。
        .put("enableFloat", spec.autoExpand)
        .put("islandFirstFloat", spec.autoExpand)
        // 焦点通知默认可能不进通知栏；习惯提醒的正文与「完成」按钮还要在那里。
        .put("isShowNotification", spec.showInShade)
        .apply {
            if (spec.outerGlow) put("outEffectSrc", OUT_EFFECT_OUTER_GLOW)
            if (spec.timeoutSeconds > 0) {
                // `timeout` 单位是分钟（islandTimeout 才是秒），统一按秒值换算。
                put("timeout", islandTimeoutMinutes(spec.timeoutSeconds))
            }
            // 背景只认 backgroundColor：强调色（习惯色）只用于标题 / 高亮，不当背景。
            spec.backgroundColor?.let { bg ->
                put(
                    "bgInfo",
                    JSONObject().put("type", 1).put("colorBg", islandColorHtml(bg)),
                )
            }
        }.apply {
            // 主卡组件：左图标 = `iconTextInfo`，右图标 / 分割线 / 底部提示 / 进度 = `baseInfo`
            // + `hintInfo` + `progressInfo`（纯函数组装，JVM 单测直接断言 JSON）。
            val card = islandCardJson(spec, accentHtml, IslandPayloadBuilder.KEY_LOGO)
            card.keys().forEach { key -> put(key, card.get(key)) }
        }.put("param_island", islandPayload(spec, accentHtml))
        .apply {
            // 只有整行动作才写 textButton；仅提示行标签时整行必须留空，
            // 否则空数组会把岛撑成一行空按钮。
            if (includeTextButton) {
                put("textButton", actionsPayload(spec))
            }
        }

    /** 组装完整 `miui.focus.param` 字符串并校验 3KB 上限。 */
    fun focusParam(paramV2: JSONObject): String {
        val payload =
            JSONObject()
                .put("type", FOCUS_V3_SERIAL_NAME)
                .put("param_v2", paramV2)
                .toString()
        val bytes = payload.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_FOCUS_PARAM_BYTES) {
            "focus payload too large: $bytes bytes (limit $MAX_FOCUS_PARAM_BYTES)"
        }
        return payload
    }

    fun islandPayload(
        spec: IslandNotificationSpec,
        accentHtml: String?,
    ): JSONObject = JSONObject()
        // 「操作为主」：岛上有按钮时用 2；信息展示为主（无按钮，如备份失败）时用 1。
        // 预设可以把 islandProperty 固定成 1 / 2（实验项）。
        .put("islandProperty", islandProperty(spec))
        .put("islandOrder", spec.islandOrder)
        .put("islandPriority", spec.islandPriority)
        .put("dismissIsland", spec.dismissIsland)
        .put("needCloseAnimation", spec.needCloseAnimation)
        .put("maxSize", spec.maxSize)
        // 首帧展开后大岛停留秒数；0 = 不展开（此时 islandFirstFloat 也是 false）。
        .put("expandedTime", if (spec.autoExpand) expandedSeconds(spec.expandedSeconds) else 0)
        // 长按岛卡片拖拽分享：三段纯文本（预览卡 + 最终插入文本）。
        .apply {
            spec.share?.let { share ->
                put(
                    "shareData",
                    JSONObject()
                        .put("title", share.title.take(SHARE_TEXT_MAX))
                        .put("content", share.content.take(SHARE_CONTENT_MAX))
                        .put("shareContent", share.shareContent.take(SHARE_TEXT_MAX * 5)),
                )
            }
        }.apply { accentHtml?.let { put("highlightColor", it) } }
        .apply {
            val bigArea = islandCollapsedArea(spec, KEY_LOGO)
            if (spec.progress.placement == IslandProgressPlacement.BIG_AREA) {
                islandProgressTextInfoJson(spec, accentHtml)?.let { bigArea.put("progressTextInfo", it) }
            }
            put("bigIslandArea", bigArea)
        }
        .put("smallIslandArea", islandSmallArea(spec, KEY_LOGO)).apply {
            if (spec.timeoutSeconds > 0) {
                put("islandTimeout", islandTimeoutSeconds(spec.timeoutSeconds))
            }
        }

    /** `islandProperty`：预设固定值优先，AUTO 时按有无按钮推断。 */
    fun islandProperty(spec: IslandNotificationSpec): Int = when (spec.islandProperty) {
        IslandPropertyMode.INFO -> 1
        IslandPropertyMode.ACTION -> 2
        IslandPropertyMode.AUTO -> if (spec.actions.isEmpty()) 1 else 2
    }

    fun actionsPayload(spec: IslandNotificationSpec): JSONArray = JSONArray().apply {
        spec.actions.take(MAX_ISLAND_ACTIONS).forEach { action ->
            put(
                JSONObject()
                    // `action` 引用 miui.focus.actions Bundle 里的 [Notification.Action]（键同名）。
                    .put("type", ACTION_TYPE_TEXT)
                    .put("action", action.key)
                    .put("actionTitle", islandEscapeHtml(action.title))
                    // SystemUI 按这个值决定用 action 的 PendingIntent 拉起（而不是把 actionIntent 当 URI）。
                    .put("actionIntentType", ACTION_INTENT_TYPE_PENDING)
                    // 动作可以声明「不收起岛」：+1 这类要留在原地展示进度变化。
                    .put("clickWithCollapse", action.collapseOnClick ?: spec.defaultCollapseOnClick)
                    .apply {
                        // 颜色只对超级岛生效；两个主题用同一值（协议没有按主题分别取样的入口）。
                        action.bgColor?.let {
                            put("actionBgColor", islandColorHtml(it))
                            put("actionBgColorDark", islandColorHtml(it))
                        }
                        action.titleColor?.let {
                            put("actionTitleColor", islandColorHtml(it))
                            put("actionTitleColorDark", islandColorHtml(it))
                        }
                    },
            )
        }
    }
}

/** 岛超时上限 12 小时：小时级 payload 字段（秒 / 分钟）共用同一封顶。 */
private const val MAX_ISLAND_TIMEOUT_SECONDS = 43_200

/**
 * 按 [IslandTextSource] 取该来源的原文（不回退）；调用方决定缺文案的处理：
 * 主行走「来源 → 胶囊摘要 → 标题」链（现状口径 `capsuleText.ifBlank { title }` 的推广），
 * 副行缺文案直接省略（回退胶囊摘要会与主行重复，是噪音）。
 */
internal fun islandSourceText(
    source: IslandTextSource,
    spec: IslandNotificationSpec,
): String = when (source) {
    IslandTextSource.CAPSULE -> spec.capsuleText
    IslandTextSource.TITLE -> spec.title
    IslandTextSource.TEXT -> spec.text
    IslandTextSource.NONE -> ""
}

/** 主行的缺文案回退链：选定来源 → 胶囊摘要 → 标题（现状口径的推广）。 */
internal fun islandTitleText(source: IslandTextSource, spec: IslandNotificationSpec): String {
    val chosen = islandSourceText(source, spec)
    if (chosen.isNotBlank()) return chosen
    return spec.capsuleText.ifBlank { spec.title }
}

/**
 * 主卡组件 JSON（`iconTextInfo` / `baseInfo` / `hintInfo`）：文件级纯函数，JVM 单测直接断言。
 *
 * 实测约束（2026-12 HyperOS 4）：卡片正文由这两个主卡组件渲染，`bigIslandArea` 的左右
 * 图文块只决定「出不出浮岛」。`iconTextInfo` 带左应用图标；`baseInfo` 才能放
 * `picFunction`（右侧功能图标）、`showDivider` 与副行配色，两者同写会互相压制图标槽，
 * 因此按 [IslandCard.icon] 三选一（左 / 右 / 无图标纯文本）。默认排版（左图标 / 无分割线 /
 * 无提示）不写 `baseInfo`。
 */
internal fun islandCardJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
    logoKey: String,
): JSONObject {
    val card = spec.card
    val progress = islandProgressJson(spec, accentHtml)
    val json = JSONObject()
    when (card.icon) {
        IslandCardIcon.LEFT -> {
            json.put("iconTextInfo", islandIconTextInfoJson(spec, accentHtml, logoKey))
            // 进度条 / 分割线 / 底部提示 / baseInfo 额外文本要 `baseInfo` 卡才会渲染。
            val hasBaseExtras = spec.cardSubTitle.isNotBlank() ||
                spec.cardExtraTitle.isNotBlank() ||
                spec.cardSpecialTitle.isNotBlank()
            if (card.divider || card.hint.isNotBlank() || progress != null || hasBaseExtras) {
                json.put("baseInfo", islandBaseInfoJson(spec, accentHtml, logoKey))
            }
        }

        IslandCardIcon.RIGHT, IslandCardIcon.NONE -> json.put("baseInfo", islandBaseInfoJson(spec, accentHtml, logoKey))
    }
    progress?.let { json.put("progressInfo", it) }
    val hint = spec.hint
    if (hint != null) {
        json.put("hintInfo", islandHintJson(hint, logoKey))
    } else if (card.hint.isNotBlank()) {
        json.put(
            "hintInfo",
            JSONObject().put("type", IslandPayloadBuilder.HINT_TYPE_TEXT).put("title", islandEscapeHtml(card.hint)),
        )
    }
    return json
}

/**
 * `hintInfo`：底部提示行（字段见官方《小米超级岛模板库》「按钮组件 2 / 3」）。
 *
 * - [IslandHint.TYPE_TAG]（1）：主要文本 + 图文特殊标签（`content` 标签文字、
 *   `picContent` 图标、`colorContentBg` 底色）+ 动作；
 * - [IslandHint.TYPE_ROUND_BUTTON]（2）：`title` / `subTitle` 两行主要文本 +
 *   `content` / `subContent` 两段前置文本 + 动作。
 *
 * 底色两条口径（`colorContentBg` 与 `actionInfo.actionBgColor`）同值时都写，避免押错。
 */
internal fun islandHintJson(hint: IslandHint, logoKey: String): JSONObject = JSONObject()
    .put("type", hint.type)
    .put("title", islandEscapeHtml(hint.title))
    .apply {
        val action = hint.action
        val hintBg = hint.bgColor
        if (hint.type == IslandHint.TYPE_ROUND_BUTTON) {
            if (hint.subTitle.isNotBlank()) put("subTitle", islandEscapeHtml(hint.subTitle))
            if (hint.content.isNotBlank()) put("content", islandEscapeHtml(hint.content))
            if (hint.subContent.isNotBlank()) put("subContent", islandEscapeHtml(hint.subContent))
            if (hintBg != null) {
                put("colorContentBg", islandColorHtml(hintBg))
            }
        } else {
            // 标签只写 `content` 文本 + `colorContentBg`，**不带 `picContent`**
            // （带图标会走另一条渲染路径）。
            if (hint.content.isNotBlank()) put("content", islandEscapeHtml(hint.content))
            if (hintBg != null) {
                val bg = islandColorHtml(hintBg)
                put("colorContentBg", bg)
                // 标签文字色：深底配白字，动作自带文字色优先。
                val text = action?.titleColor ?: 0xFFFFFFFF.toInt()
                put("colorContent", islandColorHtml(text))
                put("colorContentDark", islandColorHtml(text))
            }
        }
        action?.let {
            put(
                "actionInfo",
                JSONObject().put("action", it.key)
                    .put("actionTitle", islandEscapeHtml(it.title))
                    .put("actionIntentType", IslandPayloadBuilder.ACTION_INTENT_TYPE_PENDING)
                    .apply {
                        hintBg?.let {
                            val bg = islandColorHtml(it)
                            put("actionBgColor", bg)
                            put("actionBgColorDark", bg)
                        }
                        it.titleColor?.let {
                            val text = islandColorHtml(it)
                            put("actionTitleColor", text)
                            put("actionTitleColorDark", text)
                        }
                    },
            )
        }
    }

/** 卡片主行颜色：显式 `titleColor` 优先，否则跟随强调色（都没设就不写键）。 */
private fun JSONObject.putTitleColors(card: IslandCard, accentHtml: String?) {
    card.titleColor?.let {
        val html = islandColorHtml(it)
        put("colorTitle", html)
        put("colorTitleDark", html)
    } ?: accentHtml?.let { put("colorTitle", it).put("colorTitleDark", it) }
}

/** 卡片副行颜色（`colorContent`）；只显式设置时才写。 */
private fun JSONObject.putContentColors(card: IslandCard) {
    card.contentColor?.let {
        val html = islandColorHtml(it)
        put("colorContent", html)
        put("colorContentDark", html)
    }
}

/** 岛内颜色统一 `#RRGGBB`（SystemUI 只认这一种写法）。 */
internal fun islandColorHtml(color: Int): String = "#%02X%02X%02X".format(
    java.util.Locale.US,
    (color shr 16) and 0xFF,
    (color shr 8) and 0xFF,
    color and 0xFF,
)

/** 带透明度的 `#AARRGGBB`（进度条 `colorReach` / `colorUnReach` 使用）。 */
internal fun islandColorHtmlArgb(color: Int): String = "#%08X".format(java.util.Locale.US, color)

/** `iconTextInfo`：左应用图标 + 主行 + 副行。 */
private fun islandIconTextInfoJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
    logoKey: String,
): JSONObject = JSONObject()
    .put("title", islandEscapeHtml(islandTitleText(spec.card.titleSource, spec)))
    .apply {
        val subtitle = islandSubtitleText(spec)
        if (subtitle.isNotBlank()) put("content", islandEscapeHtml(subtitle))
    }
    .put("animIconInfo", JSONObject().put("type", 0).put("src", logoKey))
    .apply {
        putTitleColors(spec.card, accentHtml)
        putContentColors(spec.card)
    }

/**
 * 岛内进度条（`param_v2.progressInfo`）：只有**顶层**组件会渲染（2026-12 实测），
 * 挂到 `bigIslandArea` 下不出。颜色跟随强调色（未设则不染色）。
 */
internal fun islandProgressJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
): JSONObject? {
    val progress = spec.progress
    if (progress.placement != IslandProgressPlacement.TOP_LEVEL) return null
    val percent = islandProgressPercent(spec) ?: return null
    // `colorProgress` 是必填项：缺失时整个 progressInfo 被 SystemUI 丢掉（实测不报错、不渲染），
    // 所以没有强调色也必须给默认色。
    return JSONObject()
        .put("progress", percent)
        .put("colorProgress", accentHtml ?: IslandPayloadBuilder.DEFAULT_PROGRESS_COLOR)
}

/** 计算岛内进度百分比（0..100）；无进度或关闭返回 null。 */
internal fun islandProgressPercent(spec: IslandNotificationSpec): Int? {
    val progress = spec.progress
    return when (progress.mode) {
        IslandProgressMode.OFF -> null
        IslandProgressMode.FIXED -> progress.fixedPercent
        IslandProgressMode.FOLLOW -> spec.progressPercent
    }?.coerceIn(0, 100)
}

/**
 * 大岛 B 区进度文本组件（`bigIslandArea.progressTextInfo`）。
 *
 * 结构与官方模板库第 5 套组合一致：环形进度 + 前置 / 主 / 副三段文本。
 */
internal fun islandProgressTextInfoJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
): JSONObject? {
    val progress = spec.progress
    if (progress.placement != IslandProgressPlacement.BIG_AREA) return null
    val percent = islandProgressPercent(spec) ?: return null
    val reach = progress.reachColor?.let(::islandColorHtmlArgb)
        ?: accentHtml
        ?: IslandPayloadBuilder.DEFAULT_PROGRESS_COLOR
    val unreach = progress.unreachColor?.let(::islandColorHtmlArgb)
        ?: IslandPayloadBuilder.DEFAULT_PROGRESS_UNREACH_COLOR
    val textInfo =
        JSONObject()
            .apply {
                val front = islandSingleLine(progress.frontTitle)
                if (front.isNotBlank()) put("frontTitle", islandEscapeHtml(front))
            }
            .put(
                "title",
                islandEscapeHtml(
                    islandSingleLine(
                        progress.textTitle.ifBlank { "$percent%" }.replace("{percent}", percent.toString()),
                    ),
                ),
            )
            .apply {
                val content = islandSingleLine(progress.content)
                if (content.isNotBlank()) put("content", islandEscapeHtml(content))
                if (progress.narrowFont) put("narrowFont", true)
                put("showHighlightColor", progress.highlightColor)
            }
    return JSONObject()
        .put(
            "progressInfo",
            JSONObject()
                .put("progress", percent)
                .put("colorReach", reach)
                .put("colorUnReach", unreach),
        )
        .put("textInfo", textInfo)
}

/** `baseInfo{type:2}`：标题在上、正文在下；可选右侧功能图标与分割线（[IslandCardIcon.NONE] 为纯文本卡）。 */
private fun islandBaseInfoJson(
    spec: IslandNotificationSpec,
    accentHtml: String?,
    logoKey: String,
): JSONObject = JSONObject()
    .put("type", IslandPayloadBuilder.BASE_INFO_TYPE)
    .put("title", islandEscapeHtml(islandTitleText(spec.card.titleSource, spec)))
    .apply {
        val subtitle = islandSubtitleText(spec)
        if (subtitle.isNotBlank()) put("content", islandEscapeHtml(subtitle))
        val subTitle = islandSingleLine(spec.cardSubTitle)
        if (subTitle.isNotBlank()) put("subTitle", islandEscapeHtml(subTitle))
        val extraTitle = islandSingleLine(spec.cardExtraTitle)
        if (extraTitle.isNotBlank()) put("extraTitle", islandEscapeHtml(extraTitle))
        val specialTitle = islandSingleLine(spec.cardSpecialTitle)
        if (specialTitle.isNotBlank()) put("specialTitle", islandEscapeHtml(specialTitle))
    }
    .apply {
        // 纯文本卡（NONE）不写 picFunction：baseInfo 不带图标槽，即「无图标」。
        if (spec.card.icon == IslandCardIcon.RIGHT) put("picFunction", logoKey)
        if (spec.card.divider) put("showDivider", true)
        if (spec.card.divider && spec.card.contentDivider) put("showContentDivider", true)
    }
    .apply {
        putTitleColors(spec.card, accentHtml)
        putContentColors(spec.card)
    }

/**
 * 收起态浮岛（`param_island.bigIslandArea`）：按 [IslandLayout] 逐槽组装
 * `imageTextInfoLeft` / `imageTextInfoRight`。
 *
 * - 左块 `type:1`（图标 + 可选 `textInfo`）；右块 `TEXT` 用 `type:3`，`ICON` 用 `type:2`。
 * - 左右都为空时回退默认版式：空 `bigIslandArea` 会让浮岛拿不到图文组件。
 * - 文本行按 [IslandLayout.titleSource] / [IslandLayout.subtitleSource] 取；主行缺文案
 *   回退「胶囊摘要 → 标题」，副行缺文案直接省略；文本一律单行化。
 * - **只管收起态**：展开大卡由 [islandCardJson] 的主卡组件渲染。
 */
internal fun islandCollapsedArea(spec: IslandNotificationSpec, logoKey: String): JSONObject {
    val layout = spec.layout
    val effective = if (layout.left == IslandLayoutSlot.NONE && layout.right == IslandLayoutSlot.NONE) {
        IslandLayout.DEFAULT
    } else {
        layout
    }
    val title = islandSingleLine(islandTitleText(effective.titleSource, spec))
    return JSONObject().apply {
        if (effective.left != IslandLayoutSlot.NONE) {
            put("imageTextInfoLeft", islandCollapsedLeftBlock(effective, spec, title, logoKey))
        }
        if (effective.right != IslandLayoutSlot.NONE) {
            put("imageTextInfoRight", islandCollapsedRightBlock(effective, spec, title, logoKey))
        }
    }
}

/** 左块：`type:1` 图文块；ICON 只给 `picInfo`，ICON_TEXT / TEXT 给 `textInfo`。 */
private fun islandCollapsedLeftBlock(
    layout: IslandLayout,
    spec: IslandNotificationSpec,
    title: String,
    logoKey: String,
): JSONObject = JSONObject()
    .put("type", 1)
    .apply {
        if (layout.left == IslandLayoutSlot.ICON || layout.left == IslandLayoutSlot.ICON_TEXT) {
            put("picInfo", islandPicInfo(logoKey, spec.logoAnim))
        }
        if (layout.left == IslandLayoutSlot.ICON_TEXT || layout.left == IslandLayoutSlot.TEXT) {
            put("textInfo", islandCollapsedTextInfo(layout, spec, title))
        }
    }

/** 右块：TEXT 用 `type:3`（纯文本）；ICON 用 `type:2` + `picInfo`。 */
private fun islandCollapsedRightBlock(
    layout: IslandLayout,
    spec: IslandNotificationSpec,
    title: String,
    logoKey: String,
): JSONObject = when (layout.right) {
    IslandLayoutSlot.ICON -> JSONObject()
        .put("type", 2)
        .put("picInfo", JSONObject().put("type", 1).put("pic", logoKey))

    else -> JSONObject()
        .put("type", 3)
        .put("textInfo", islandCollapsedTextInfo(layout, spec, title))
}

/** 收起态图文块内的文本行：主行 [title] + 可选副行（`content`，单行化）。 */
private fun islandCollapsedTextInfo(
    layout: IslandLayout,
    spec: IslandNotificationSpec,
    title: String,
): JSONObject = JSONObject()
    .apply {
        if (layout.frontTitle.isNotBlank()) put("frontTitle", islandEscapeHtml(layout.frontTitle))
    }
    .put("title", islandEscapeHtml(title))
    .apply {
        if (spec.card.narrowFont) put("narrowFont", true)
        if (layout.highlightColor) put("showHighlightColor", true)
        val subtitle = layout.subtitleSource
            .takeIf { it != IslandTextSource.NONE }
            ?.let { islandSingleLine(islandSourceText(it, spec)) }
            .orEmpty()
        if (subtitle.isNotBlank()) put("content", islandEscapeHtml(subtitle))
    }

/** 副行文案：按 [IslandCard.subtitleSource] 取并单行化；`NONE` = 空（卡内单行）。 */
internal fun islandSubtitleText(spec: IslandNotificationSpec): String {
    val source = spec.card.subtitleSource
    if (source == IslandTextSource.NONE) return ""
    return islandSingleLine(islandSourceText(source, spec))
}

/** 岛上文本一律单行：连续空白（含换行）折成单个空格（archive §15「岛上单行文案」）。 */
private fun islandSingleLine(text: String): String = text.replace(Regex("\\s+"), " ").trim()

/** HTML 转义（payload 内文本统一走它；类内 `escapeHtml` 也委托这里，单一实现）。 */
internal fun islandEscapeHtml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

/**
 * `param_island.islandTimeout`：秒，0 = 不设超时。
 *
 * 超过上限的配置按上限算，不向少量超时的调用方报错（超时不是安全边界）。
 */
internal fun islandTimeoutSeconds(configuredSeconds: Int): Int = configuredSeconds.coerceIn(0, MAX_ISLAND_TIMEOUT_SECONDS)

/**
 * `param_v2.timeout`：**分钟**（系统按分钟读）。向上取整，不缩短用户选定的超时。
 *
 * 两个字段必须同源换算：曾直接对秒值做分钟封顶，13 分钟以上的配置全被截成
 * 12 分钟，与 `islandTimeout` 不一致。
 */
internal fun islandTimeoutMinutes(configuredSeconds: Int): Long = (islandTimeoutSeconds(configuredSeconds) + 59) / 60L

/** 大岛停留秒数：限制在可感知且有界的区间（0 = 不展开）。 */
internal fun expandedSeconds(configuredSeconds: Int): Int = configuredSeconds.coerceIn(1, 60)

/**
 * 断网时长：spec 值优先（设置页「断网时间」），否则用发布器构造参数（调试窗口）。
 * 限制在 50..2000ms：低于 50 基本赶不上鉴权，高于 2s 只是白断网。
 */
internal fun blockWindowMs(
    configuredMs: Int,
    fallbackMs: Long,
): Long = configuredMs
    .takeIf { it > 0 }
    ?.toLong()
    ?.coerceIn(IslandPublisher.MIN_BLOCK_WINDOW_MS, IslandPublisher.MAX_BLOCK_WINDOW_MS)
    ?: fallbackMs

/**
 * 最小化小岛（`param_island.smallIslandArea`）：默认只有图标；配了右侧文字 / 图标时改走
 * `imageTextInfoRight{type:6}`（文字 + `picInfo{type:4}`）。
 */
internal fun islandSmallArea(spec: IslandNotificationSpec, logoKey: String): JSONObject {
    val area = spec.smallArea
    if (area.titleSource == IslandTextSource.NONE && !area.showIcon) {
        return JSONObject().put("picInfo", islandPicInfo(logoKey, spec.logoAnim))
    }
    val text = islandSingleLine(islandSourceText(area.titleSource, spec))
    return JSONObject().put(
        "imageTextInfoRight",
        JSONObject()
            .put("type", 6)
            .apply {
                if (text.isNotBlank()) {
                    put(
                        "textInfo",
                        JSONObject()
                            .put("title", islandEscapeHtml(text))
                            .put("showHighlightColor", spec.layout.highlightColor)
                            .put("narrowFont", spec.card.narrowFont),
                    )
                }
                if (area.showIcon) put("picInfo", JSONObject().put("type", 4).put("pic", logoKey))
            },
    )
}

/** `picInfo`：图标 + 可选动效（`loop` / `autoplay` / `number`）。 */
internal fun islandPicInfo(logoKey: String, anim: IslandLogoAnim): JSONObject = JSONObject()
    .put("type", 1)
    .put("pic", logoKey)
    .apply {
        if (anim.loop) put("loop", true)
        if (anim.autoplay) put("autoplay", true)
        if (anim.frames > 0) put("number", anim.frames)
    }
