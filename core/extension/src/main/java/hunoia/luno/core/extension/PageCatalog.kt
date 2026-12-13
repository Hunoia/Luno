package hunoia.luno.core.extension

/**
 * 页面注册表：模块通过 [PageContributor] 声明，`:app` 启动时统一灌入。
 *
 * 只做聚合与 `id` 唯一校验，不承载导航逻辑；`:service` 进程用它生成
 * `internal.openPage` 的动作变体，主进程用它解析 `PageTarget`。
 */
object PageCatalog {

    private val pages = LinkedHashMap<String, PageEntry>()

    @Synchronized
    fun install(entries: List<PageEntry>) {
        entries.forEach { entry ->
            require(entry.id.isNotBlank()) { "page id must not be blank" }
            require(!pages.containsKey(entry.id)) { "duplicate page id: ${entry.id}" }
            pages[entry.id] = entry
        }
    }

    @Synchronized
    fun all(): List<PageEntry> = pages.values.toList()

    @Synchronized
    fun byId(id: String): PageEntry? = pages[id]
}
