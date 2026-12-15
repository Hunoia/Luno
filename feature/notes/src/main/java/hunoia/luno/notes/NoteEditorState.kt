package hunoia.luno.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 笔记编辑页的可变状态（architecture §8.4「一屏一个状态类型」）。
 *
 * 模式 / 最近编辑模式放在页面 `rememberSaveable`：它们是纯 UI 偏好，本轮不落配置；
 * 标题 / 正文 / 落库基线随页面生命周期存在，离开页面即由自动保存逻辑收尾。
 */
internal class NoteEditorState {
    var title by mutableStateOf("")
    var body by mutableStateOf("")

    /** 已落库的 id：新建笔记首次自动保存后才有值。 */
    var savedId by mutableStateOf<String?>(null)

    /** 已落库基线（归一化后的文本）：判断「有没有新内容」只跟它比。 */
    var savedTitle by mutableStateOf("")
    var savedBody by mutableStateOf("")

    /** 置顶态（跟落库值同步；新建笔记固定 false）。 */
    var pinned by mutableStateOf(false)

    /** 草稿是否已全部落库：页面底部「保存中… / 已保存」直接读它。 */
    var saved by mutableStateOf(true)

    /** 读取完成前不写盘，避免把空草稿覆盖到已有笔记上。 */
    var loaded by mutableStateOf(false)
}
