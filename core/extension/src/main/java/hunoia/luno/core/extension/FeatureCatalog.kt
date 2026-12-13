package hunoia.luno.core.extension

/**
 * 功能注册表：模块声明的 [FeatureEntry] 在此聚合。
 *
 * 首页功能卡候选池、设置页入口、功能开关都从这里取；`:app` 启动时统一灌入。
 */
object FeatureCatalog {

    private val features = LinkedHashMap<String, FeatureEntry>()

    @Synchronized
    fun install(entries: List<FeatureEntry>) {
        entries.forEach { entry ->
            require(entry.id.isNotBlank()) { "feature id must not be blank" }
            require(!features.containsKey(entry.id)) { "duplicate feature id: ${entry.id}" }
            features[entry.id] = entry
        }
    }

    @Synchronized
    fun all(): List<FeatureEntry> = features.values.toList()

    @Synchronized
    fun byId(id: String): FeatureEntry? = features[id]
}
