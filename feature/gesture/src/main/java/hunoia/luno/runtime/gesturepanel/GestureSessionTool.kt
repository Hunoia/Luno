package hunoia.luno.runtime.gesturepanel

/**
 * 手势会话自己消费、不进执行口的内置动作（architecture §8.3 第 5 条）。
 *
 * 管线按这里的声明分派，不在调度实现里对 typeId 字符串特判；
 * 新增一个会话级工具 = 加一个枚举项并在管线补对应分支（`when` 穷举会逼着补）。
 */
enum class GestureSessionTool(val typeId: String) {
    SUB_GESTURE("internal.subGesture"),
    VOLUME_SCRUB("internal.volumeScrub"),
    POINTER("internal.pointer"),
    RECENTS_PICKER("internal.recentsPicker"),
    ;

    companion object {
        private val byTypeId = entries.associateBy { it.typeId }

        /** 不是会话级工具时返回 null，交给常规执行口。 */
        fun of(typeId: String): GestureSessionTool? = byTypeId[typeId]
    }
}
