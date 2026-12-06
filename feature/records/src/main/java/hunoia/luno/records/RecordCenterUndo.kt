package hunoia.luno.records

/** 记录中心撤销：完成 / 归档动作后的条内撤销状态（原先内联在 `RecordCenterScreen`）。 */

internal const val CenterUndoMillis = 4_000L

internal enum class CenterUndoKind { Complete }

internal class CenterUndo(
    val text: String,
    val kind: CenterUndoKind,
    val onUndo: () -> Unit,
)
