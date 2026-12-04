package hunoia.luno.floatball.settings.alert

import hunoia.luno.config.model.alert.AlertLimits

/** 移动一个颜色，并把锁定下标一起搬过去（纯函数，可单测）。 */
internal fun movePaletteColor(
    colors: List<Int>,
    from: Int,
    to: Int,
): List<Int> {
    if (from !in colors.indices || to !in colors.indices || from == to) return colors
    return colors.toMutableList().apply { add(to, removeAt(from)) }
}

internal fun remapLockedColors(
    locked: Set<Int>,
    from: Int,
    to: Int,
): Set<Int> {
    if (from == to) return locked
    return locked.map { index ->
        when {
            index == from -> to
            from < to && index in (from + 1)..to -> index - 1
            to < from && index in to until from -> index + 1
            else -> index
        }
    }.toSet()
}

/** 缩容结果：颜色 + 收缩后的锁定下标（可能因锁定色太多而没减到目标）。 */
internal data class PaletteShrinkResult(
    val colors: List<Int>,
    val locked: Set<Int>,
)

/**
 * 把颜色数缩到 [target]：从末尾删除未锁定色；锁定的色优先保留，必要时跳过它继续往前删。
 * 锁定色数量已经超过目标时返回能保留的最小集合（数量可能大于 target）。
 */
internal fun shrinkPaletteColors(
    colors: List<Int>,
    locked: Set<Int>,
    target: Int,
): PaletteShrinkResult {
    val goal = target.coerceIn(1, AlertLimits.MaxPaletteColors)
    val kept = colors.mapIndexed { index, color -> index to color }.toMutableList()
    while (kept.size > goal) {
        val index = kept.indexOfLast { it.first !in locked }
        if (index < 0) break
        kept.removeAt(index)
    }
    return PaletteShrinkResult(
        colors = kept.map { it.second },
        // 锁定集合用收缩后的**新下标**（调用方直接喂给色块网格）。
        locked = kept.mapIndexedNotNull { newIndex, item ->
            if (item.first in locked) newIndex else null
        }.toSet(),
    )
}

/**
 * 把颜色数增到 [target]：新增槽位按第一个未锁定色生成和谐色（与「生成配色」同一算法）；
 * 已有色原位不动。全锁时返回原列表。
 */
internal fun growPaletteColors(
    colors: List<Int>,
    locked: Set<Int>,
    target: Int,
): List<Int> {
    val goal = target.coerceIn(colors.size, AlertLimits.MaxPaletteColors)
    if (goal <= colors.size) return colors
    val baseIndex = colors.indices.firstOrNull { it !in locked } ?: return colors
    val generated = generatePalette(
        baseArgb = colors[baseIndex],
        algo = PaletteGenerateAlgo.Analogous,
        count = goal,
    )
    return List(goal) { index -> colors.getOrNull(index) ?: generated[index % generated.size] }
}
