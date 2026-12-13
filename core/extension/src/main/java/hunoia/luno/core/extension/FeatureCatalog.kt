package hunoia.luno.core.extension

/**
 * 功能注册表：模块声明的功能身份 / 设置入口 / 首页卡片在此聚合。
 *
 * 一次 `install` 把贡献者的三张表一起灌入：`entry` 取功能身份，`SettingsContributor`
 * 取设置行，`HomeContributor` 取首页卡。聚合只做 id 唯一校验与排序，不承载 UI 决策。
 */
object FeatureCatalog {

    private val features = LinkedHashMap<String, FeatureEntry>()
    private val settings = LinkedHashMap<String, SettingsEntry>()
    private val cards = LinkedHashMap<String, HomeCard>()

    @Synchronized
    fun install(contributors: List<FeatureContributor>) {
        contributors.forEach { contributor ->
            contributor.entry?.let { entry ->
                require(entry.id.isNotBlank()) { "feature id must not be blank" }
                require(!features.containsKey(entry.id)) { "duplicate feature id: ${entry.id}" }
                features[entry.id] = entry
            }
            (contributor as? SettingsContributor)?.entries?.forEach { entry ->
                require(entry.id.isNotBlank()) { "settings id must not be blank" }
                require(!settings.containsKey(entry.id)) { "duplicate settings id: ${entry.id}" }
                settings[entry.id] = entry
            }
            (contributor as? HomeContributor)?.cards?.forEach { card ->
                require(card.id.isNotBlank()) { "home card id must not be blank" }
                require(!cards.containsKey(card.id)) { "duplicate home card id: ${card.id}" }
                cards[card.id] = card
            }
        }
    }

    @Synchronized
    fun all(): List<FeatureEntry> = features.values.toList()

    @Synchronized
    fun byId(id: String): FeatureEntry? = features[id]

    /** 设置行：按分组顺序 + 组内 order 排好，渲染方不再自己排序。 */
    @Synchronized
    fun settings(): List<SettingsEntry> = settings.values.sortedWith(
        compareBy({ it.group.ordinal }, { it.order }, { it.id }),
    )

    /** 首页卡片：声明顺序即设置页候选池顺序，用户编排另存 `HomeFeatureBar`。 */
    @Synchronized
    fun homeCards(): List<HomeCard> = cards.values.toList()

    @Synchronized
    fun homeCard(id: String): HomeCard? = cards[id]
}
