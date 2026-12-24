package hunoia.luno.runtime.floatball.notification

import androidx.collection.LruCache

/**
 * 极简「访问序」LRU 槽：按 key 存取，超过容量淘汰最久未用的一条。
 *
 * 用 `androidx.collection.LruCache`（线程安全）而不是手写 `LinkedHashMap` 淘汰循环；
 * 调用方仍可用 `synchronized(lock)` 把「查 + 改 + 写」作为一个整体包住。
 */
internal class LruSlots<T : Any>(
    private val maxEntries: Int,
) {
    private val entries: LruCache<String, T> = run {
        require(maxEntries > 0) { "maxEntries must be positive: $maxEntries" }
        LruCache(maxEntries)
    }

    val size: Int get() = entries.size()

    fun put(key: String, value: T) {
        entries.put(key, value)
    }

    fun get(key: String): T? = entries.get(key)

    fun remove(key: String) {
        entries.remove(key)
    }

    fun clear() {
        entries.evictAll()
    }
}
