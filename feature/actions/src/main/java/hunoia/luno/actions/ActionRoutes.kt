package hunoia.luno.actions

import androidx.annotation.Keep
import hunoia.luno.actions.library.ACTION_LIBRARY_NEW_ENTRY_ID
import kotlinx.serialization.Serializable

/** 动作库条目编辑页；[typeId] 非空 = 从某个动作类型新建。 */
@Keep
@Serializable
data class ActionLibraryEdit(
    val entryId: String,
    val typeId: String? = null,
)

/** 动态快捷方式导入页：临时默认桌面 → 读取 pin → 切回。 */
@Keep
@Serializable
data object DynamicShortcutSettings

/** 新建动作库条目的哨兵 id（页面据此切到「新建」模式）。 */
const val ACTION_LIBRARY_ENTRY_ID: String = ACTION_LIBRARY_NEW_ENTRY_ID
