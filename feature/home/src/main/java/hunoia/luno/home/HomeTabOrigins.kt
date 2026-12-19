package hunoia.luno.home

/**
 * 主页外壳里两类「回原页」来路，放在同一个状态里保存：
 * - [overscroll]：边缘继续滑打开的来路，回原页走纵向翻页；
 * - [link]：页内跳转（记录中心聚合卡 / 记录页添加菜单 / 设置页无入口页列表）打开的来路，
 *   系统返回键先回来源页，再按普通规则回配置主页。
 *
 * 两者都只记一层；与当前页重合视为过期。落盘成 `"<overscroll>|<link>"`，空段 = 无来路；
 * 旧版本只存过 overscroll 名字（没有 `|`），解码时自然落到 overscroll、link 为空。
 */
internal data class HomeTabOrigins(
    val overscroll: MainTab? = null,
    val link: MainTab? = null,
) {
    fun encode(): String = "${overscroll?.name.orEmpty()}|${link?.name.orEmpty()}"

    companion object {
        fun decode(raw: String): HomeTabOrigins = HomeTabOrigins(
            overscroll = tabOrNull(raw.substringBefore('|')),
            link = tabOrNull(raw.substringAfter('|', missingDelimiterValue = "")),
        )

        private fun tabOrNull(name: String): MainTab? = name.takeIf { it.isNotEmpty() }?.let { MainTab.fromSavedName(it) }
    }
}
