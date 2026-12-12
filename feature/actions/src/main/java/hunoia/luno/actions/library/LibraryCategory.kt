package hunoia.luno.actions.library

import androidx.annotation.StringRes
import hunoia.luno.actions.R
import hunoia.luno.core.domain.AppLaunchAction

/**
 * 动作库自己的分类：与选择页的语义分类解耦。
 *
 * 动作库只收「有必填参数、需要先填再存」的动作；
 * 主页动作库与动作库页共用本分类，选择页仍用 `ActionCategory`。
 */
enum class LibraryCategory(@get:StringRes val displayNameRes: Int) {
    APP(R.string.action_library_category_app),
    LINK(R.string.action_library_category_link),
    TEXT(R.string.action_library_category_text),
    CUSTOM(R.string.action_library_category_custom),
}

/** 动作库可新建动作 → 动作库分类的登记表。新增库类型时必须在这里登记。 */
private val libraryCategories: Map<String, LibraryCategory> =
    mapOf(
        AppLaunchAction.TYPE_ID to LibraryCategory.APP,
        "intent.openUrl" to LibraryCategory.LINK,
        hunoia.luno.action.model.Action.InputText.TYPE_ID to LibraryCategory.TEXT,
        "shell.custom" to LibraryCategory.CUSTOM,
    )

/** 已登记分类的类型 id：测试用来校验登记表不残留非库类型。 */
internal fun registeredLibraryTypeIds(): Set<String> = libraryCategories.keys

/**
 * 类型对应的库分类；不是「可新建」类型返回 null。
 *
 * 页面展示用这个：旧配置里可能有已移出库新建的类型，
 * 不能因为一条陈旧数据让整页崩掉。
 */
fun libraryCategoryOfOrNull(typeId: String): LibraryCategory? = libraryCategories[typeId]

fun libraryCategoryOf(typeId: String): LibraryCategory = libraryCategoryOfOrNull(typeId) ?: error("unmapped action library category: $typeId")
