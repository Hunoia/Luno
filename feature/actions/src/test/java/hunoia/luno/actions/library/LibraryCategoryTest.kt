package hunoia.luno.actions.library

import hunoia.luno.domain.action.ActionCatalog
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动作库分类登记门禁（architecture §14.1）。
 *
 * 动作库页按 `libraryCategoryOf` 排序 / 分组；漏登记的类型以前只会在运行时
 * 抛 `unmapped action library category`，把整页打崩。这里把两端钉住：
 * 库新建列表里的每个类型都必须有分类，登记表也不许残留已不在库里的类型。
 */
class LibraryCategoryTest {

    private val libraryTypeIds = ActionCatalog.libraryDefinitions().map { it.typeId }.toSet()

    @Test
    fun `动作库可新建的每个类型都有分类`() {
        val missing = libraryTypeIds.filter { libraryCategoryOfOrNull(it) == null }
        assertTrue("以下类型缺少动作库分类：$missing", missing.isEmpty())
    }

    @Test
    fun `分类登记表不残留非库类型`() {
        val stale = registeredLibraryTypeIds() - libraryTypeIds
        assertTrue("登记表里有多余类型：$stale", stale.isEmpty())
    }
}
