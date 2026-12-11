package hunoia.luno.quickaccess.query

import hunoia.luno.config.model.MAX_PINS_PER_QUERY
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.SRC_CLIP

/** query 归一化：Pin 以 trim + lowercase 为键，避免大小写/尾空格产生重复桶。 */
fun normalizePinQuery(query: String): String = query.trim().lowercase()

/**
 * 当前 query 的 Pin 键（已截断到 [MAX_PINS_PER_QUERY]）。
 * 索引层裁剪与菜单固定态必须用同一份，否则被裁掉的结果永远留不住。
 */
fun QuickSearchSettings.pinnedKeyList(query: String): List<String> = pinnedResults[normalizePinQuery(query)].orEmpty().take(MAX_PINS_PER_QUERY)

/** 引擎/URL/计算器/剪贴板行随 query 变化或已有独立 Pin 语义，不参与结果级 Pin。 */
fun SearchResult.isPinnable(): Boolean = when (source) {
    SOURCE_ENGINE, SOURCE_URL, SOURCE_CALC, SRC_CLIP -> false
    else -> true
}
