package hunoia.luno.clipboard.ui

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 剪贴板管理页路由：由本模块自己声明，`:app` 只负责导航。
 *
 * 页面身份同时登记在 [ClipboardFeature]（`PageCatalog`），供动作 / 搜索 / 手势直达。
 */
@Keep
@Serializable
data object ClipboardRoute
