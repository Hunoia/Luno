package hunoia.luno.quickaccess.icon

import android.content.Context
import androidx.collection.LruCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import hunoia.luno.bridge.system.AppIcons

/**
 * 应用图标的 Coil 请求工厂（主进程页面 / 面板共用）。
 *
 * 请求对象按 (包名, 边长, userId, 图标包版本) 复用：`ImageRequest` 不重写 equals，每次 new 一个都会
 * 让 `AsyncImage` 的 model 参数恒变，Compose 跳过失效后再逐帧重组就会闪。
 * 图标包版本进键：改包后同一格会拿到新请求，旧图不再命中 Coil 内存缓存。
 */
object AppIconRequests {
    private const val CAP = 128
    private val cache = LruCache<String, ImageRequest>(CAP)

    fun request(
        context: Context,
        packageName: String,
        sizePx: Int,
        userId: Int = 0,
    ): ImageRequest {
        val revision = AppIcons.iconPackRevision
        val key =
            buildString {
                append(packageName).append('@').append(sizePx)
                if (userId != 0) append('@').append(userId)
                if (revision != 0) append('#').append(revision)
            }
        cache.get(key)?.let { return it }
        // ImageRequest 会保存构建时的 Context；这是进程级 LRU，绝不能持 Activity，
        // 否则每次开搜索/应用页都会把已销毁的 Activity 连同 View 树钉在进程里。
        val appContext = context.applicationContext ?: context
        val request =
            ImageRequest
                .Builder(appContext)
                .data(AppIconModel(packageName, sizePx, userId, revision))
                .size(sizePx, sizePx)
                .crossfade(false)
                .build()
        cache.put(key, request)
        return request
    }

    /** 图标包 / 覆盖变化后清空请求缓存（键里已带版本，这里顺手回收旧对象）。 */
    fun clear() {
        cache.evictAll()
    }
}
