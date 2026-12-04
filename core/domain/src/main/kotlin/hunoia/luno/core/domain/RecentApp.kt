package hunoia.luno.core.domain

/**
 * 最近应用条目：同包名的主应用与分身（XSpace / 工作资料）靠 [userId] 区分。
 *
 * a11y 事件只给包名，userId 由运行时在应用成为前台后解析并回填；
 * 解析失败 / 旧数据按主用户（0）处理。
 */
data class RecentApp(
    val packageName: String,
    val userId: Int = 0,
) {
    /** 黑名单持久化键：统一 `pkg#userId`，主用户也带 `#0`。 */
    val blockKey: String get() = blockKey(packageName, userId)

    companion object {
        fun blockKey(
            packageName: String,
            userId: Int,
        ): String = "$packageName#$userId"
    }
}
