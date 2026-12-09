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

/**
 * 把 `pkg#userId` 形式的持久化键归一成裸包名；无 `#` 时原样返回。
 *
 * 只有「最近应用黑名单」需要区分主应用 / 分身（用 [RecentApp.blockKey]）；其余按应用
 * 匹配的配置（一键冻结名单 / 通知与动效黑名单 / 情景识别名单）一律用裸包名。
 * Android 包名不含 `#`，所以按最后一个 `#` 截断是安全的，也能兼容历史脏数据。
 */
fun barePackageName(entry: String): String = entry.substringBeforeLast('#')
