package hunoia.luno.runtime.floatball.inbox

/**
 * 展示行：收件箱条目是扁平的，胶囊按「应用」折叠后得到它。
 *
 * 纯投影，不改 reducer 队列语义：[Single] 包一条内容，[Group] 是同包多条通知的簇头。
 * 结果项永不分组（它没有「同一应用的多条会话」语义）。
 */
internal sealed interface CapsuleRow {
    val id: String

    /** 行对应的条目；组头为 null（点按是展开 / 收起，不是打开通知）。 */
    val item: BallItem?

    data class Single(val ballItem: BallItem) : CapsuleRow {
        override val id: String get() = ballItem.id
        override val item: BallItem get() = ballItem
    }

    data class Group(
        val packageName: String,
        val members: List<NotificationItem>,
        val expanded: Boolean,
    ) : CapsuleRow {
        override val id: String get() = "group:$packageName"
        override val item: BallItem? get() = null
        val count: Int get() = members.size
    }
}

internal object CapsuleRows {

    /**
     * 按应用折叠同包通知；[expandedGroups] 里的包展开成组头 + 成员。
     *
     * 顺序以「包第一次出现」为准：组头占第一次出现的位置，成员紧跟在组头之后
     * （展开时），其余来源 / 结果项保持原来的相对顺序。
     */
    fun project(
        items: List<BallItem>,
        groupByApp: Boolean,
        expandedGroups: Set<String>,
    ): List<CapsuleRow> {
        if (!groupByApp) return items.map { CapsuleRow.Single(it) }
        val notificationsByPackage = items.filterIsInstance<NotificationItem>()
            .groupBy { it.packageName }
            .filterValues { it.size > 1 }
        if (notificationsByPackage.isEmpty()) return items.map { CapsuleRow.Single(it) }

        val result = ArrayList<CapsuleRow>(items.size)
        val emittedGroups = HashSet<String>()
        for (item in items) {
            val pkg = (item as? NotificationItem)?.packageName
            if (pkg != null && pkg in notificationsByPackage) {
                if (!emittedGroups.add(pkg)) continue
                val members = notificationsByPackage.getValue(pkg)
                result += CapsuleRow.Group(
                    packageName = pkg,
                    members = members,
                    expanded = pkg in expandedGroups,
                )
                if (pkg in expandedGroups) {
                    members.forEach { result += CapsuleRow.Single(it) }
                }
            } else {
                result += CapsuleRow.Single(item)
            }
        }
        return result
    }
}
