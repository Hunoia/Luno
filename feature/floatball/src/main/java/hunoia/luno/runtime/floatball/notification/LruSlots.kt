package hunoia.luno.runtime.floatball.notification

/**
 * 极简「访问序」LRU 槽：按 key 存取，超过容量淘汰最久未用的一条。
 *
 * `NotificationActionIntents` / `NotificationContentIntents` 原先各写一份「put + while 超限删首个」
 * 的淘汰循环，重复且只能靠集成测试覆盖。抽成独立纯类后可在 JVM 直接验证淘汰顺序（`LruSlotsTest`）。
 *
 * **不自身加锁**：调用方沿用既有 `synchronized(lock)` 口径包住读写；这里只管数据结构。
 */
internal class LruSlots<T>(private val maxEntries: Int) {

    init {
        require(maxEntries > 0) { "maxEntries must be positive: $maxEntries" }
    }

    /** accessOrder = true：读取也算一次访问，get 会把它挪到队尾。 */
    private val entries = LinkedHashMap<String, T>(16, 0.75f, true)

    val size: Int get() = entries.size

    /** 放入并淘汰到不超容量。同 key 覆盖（覆盖不改变访问序之外的行为）。 */
    fun put(key: String, value: T) {
        entries[key] = value
        while (entries.size > maxEntries) {
            val eldest = entries.entries.firstOrNull() ?: break
            entries.remove(eldest.key)
        }
    }

    fun get(key: String): T? = entries[key]

    fun remove(key: String) {
        entries.remove(key)
    }

    fun clear() {
        entries.clear()
    }
}
