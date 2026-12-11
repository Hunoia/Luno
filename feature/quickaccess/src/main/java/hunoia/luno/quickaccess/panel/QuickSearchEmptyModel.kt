package hunoia.luno.quickaccess.panel

import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.quickaccess.query.SearchResult
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/** 空态授权入口：平铺渲染成行，大卡渲染成对应来源卡里的一张授权小卡。 */
internal data class GrantSpec(
    val key: String,
    val sourceTitle: String,
    val icon: LunoIcon,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 空态的一个条目：平铺与大卡共享同一份数据，只有渲染器不同。
 *
 * [key] 由内容身份决定（不带下标），列表重排不会整列重建；同一节内保证唯一。
 */
internal sealed interface EmptyEntry {
    val key: String

    data class Clip(
        val text: String,
        val pinned: Boolean,
        override val key: String,
    ) : EmptyEntry

    data class History(val text: String) : EmptyEntry {
        override val key: String = "h#$text"
    }

    data class App(val result: SearchResult) : EmptyEntry {
        override val key: String = "a#${result.key}"
    }

    data class Grant(val spec: GrantSpec) : EmptyEntry {
        override val key: String = "g#${spec.key}"
    }

    data object Locked : EmptyEntry {
        override val key: String = "c-locked"
    }
}

/** 空态的一节：平铺拍平成整列，大卡每节一张 `GroupCard`。 */
internal data class EmptySection(
    val key: String,
    val title: String,
    val icon: LunoIcon,
    val entries: List<EmptyEntry>,
)

/** 平铺空态只展最近一条剪贴；大卡走卡片统一上限。 */
internal const val EMPTY_FLAT_CLIP_LIMIT = 1

/**
 * 实时剪贴 + 历史投影合成同一份剪贴条目：实时项按 trim 去重（与记录去重键同口径）后
 * 始终排最前，记录开关关掉时两种样式仍能看到当前剪贴。
 */
internal fun buildEmptyClipItems(
    liveText: String?,
    recent: List<ClipboardEntry>,
    pinnedKeys: Set<String>,
): List<EmptyEntry.Clip> {
    val out = ArrayList<EmptyEntry.Clip>(recent.size + 1)
    val seen = HashSet<String>(recent.size + 1)
    fun add(
        text: String,
        pinned: Boolean,
    ) {
        val key = text.trim()
        if (key.isEmpty() || !seen.add(key)) return
        out += EmptyEntry.Clip(text = text, pinned = pinned, key = "c#$key")
    }
    liveText?.takeIf { it.isNotBlank() }?.let { add(it, it.trim() in pinnedKeys) }
    recent.forEach { add(it.text, it.pinned) }
    return out
}

/**
 * 按样式生成空态各节：剪贴（含锁屏占位）→ 搜索历史 → 最近应用 → 各来源授权。
 * 平铺与大卡只看同一份 sections，数量上限由调用方按样式传入。
 */
internal fun buildEmptySections(
    clipItems: List<EmptyEntry.Clip>,
    clipLocked: Boolean,
    history: List<String>,
    used: List<SearchResult>,
    grants: List<GrantSpec>,
    clipTitle: String,
    historyTitle: String,
    appsTitle: String,
    clipLimit: Int,
    historyLimit: Int,
    appLimit: Int,
): List<EmptySection> = buildList {
    val clips = if (clipLocked) listOf(EmptyEntry.Locked) else clipItems.take(clipLimit)
    if (clips.isNotEmpty()) {
        add(EmptySection(key = "clips", title = clipTitle, icon = LunoIcons.ContentPaste, entries = clips))
    }
    val historyShown = history.take(historyLimit)
    if (historyShown.isNotEmpty()) {
        add(
            EmptySection(
                key = "history",
                title = historyTitle,
                icon = LunoIcons.Search,
                entries = historyShown.map(EmptyEntry::History),
            ),
        )
    }
    val appsShown = used.take(appLimit)
    if (appsShown.isNotEmpty()) {
        add(
            EmptySection(
                key = "apps",
                title = appsTitle,
                icon = LunoIcons.Apps,
                entries = appsShown.map(EmptyEntry::App),
            ),
        )
    }
    // 授权入口各成一张卡（不合并，用户定的）；平铺拍平后就是各一行。
    grants.forEach { spec ->
        add(
            EmptySection(
                key = "grant-${spec.key}",
                title = spec.sourceTitle,
                icon = spec.icon,
                entries = listOf(EmptyEntry.Grant(spec)),
            ),
        )
    }
}
