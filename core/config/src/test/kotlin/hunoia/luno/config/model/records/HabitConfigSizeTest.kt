package hunoia.luno.config.model.records

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 存储体积基线：明文明细保留期必须让整份 `HabitConfig` 的 JSON 保持在一个数量级内，
 * 防止「保留期悄悄变长 / 压缩摘要退化」把 DataStore 整文件重写拖垮。
 *
 * 上限按「20 个习惯 × 365 天全打卡」估算：实测约 7 万字节，留一倍余量。
 */
class HabitConfigSizeTest {

    private val maxBytes = 200_000

    @Test
    fun `二十个习惯一年全打卡的 JSON 不超过体积上限`() {
        assertEquals(365, HabitDetailDays)
        val start = LocalDate.of(2025, 1, 1).toEpochDay()
        var config = HabitConfig()
        repeat(20) { index ->
            val habit = Habit(id = "habit-$index", name = "习惯 $index")
            config = config.addHabit(habit)
            for (offset in 0 until HabitDetailDays) {
                config = config.withCheck(habit.id, start + offset)
            }
        }
        val json = Json.encodeToString(HabitConfig.serializer(), config)
        assertTrue(
            "HabitConfig JSON ${json.length} 字节，超过上限 $maxBytes：明细保留期或摘要结构退化了",
            json.length <= maxBytes,
        )
    }
}
