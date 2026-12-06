package hunoia.luno.runtime.floatball.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [LruSlots] 的淘汰语义：溢出淘汰最久未用、读取刷新访问序、覆盖不增容、remove / clear。
 *
 * 这是两个 intent 旁路对象共用的数据结构，抽出来后第一次能在 JVM 上直接验证。
 */
class LruSlotsTest {

    @Test
    fun evictsEldestOnOverflow() {
        val slots = LruSlots<Int>(2)
        slots.put("a", 1)
        slots.put("b", 2)
        slots.put("c", 3)
        assertNull(slots.get("a"))
        assertEquals(2, slots.get("b"))
        assertEquals(3, slots.get("c"))
        assertEquals(2, slots.size)
    }

    @Test
    fun getRefreshesAccessOrder() {
        val slots = LruSlots<Int>(2)
        slots.put("a", 1)
        slots.put("b", 2)
        slots.get("a") // a 变成最近使用，b 变最久未用
        slots.put("c", 3) // 淘汰 b
        assertNull(slots.get("b"))
        assertEquals(1, slots.get("a"))
        assertEquals(3, slots.get("c"))
    }

    @Test
    fun overwriteKeepsCapacity() {
        val slots = LruSlots<Int>(2)
        slots.put("a", 1)
        slots.put("a", 2)
        assertEquals(1, slots.size)
        assertEquals(2, slots.get("a"))
    }

    @Test
    fun removeAndClear() {
        val slots = LruSlots<Int>(3)
        slots.put("a", 1)
        slots.put("b", 2)
        slots.remove("a")
        assertNull(slots.get("a"))
        slots.clear()
        assertEquals(0, slots.size)
        assertNull(slots.get("b"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveCapacity() {
        LruSlots<Int>(0)
    }
}
