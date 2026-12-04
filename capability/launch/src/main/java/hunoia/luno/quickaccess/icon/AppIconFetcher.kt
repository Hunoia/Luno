package hunoia.luno.quickaccess.icon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import androidx.core.graphics.createBitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import hunoia.luno.bridge.system.AppIcons
import hunoia.luno.core.LunoLog

/**
 * 按目标像素栅格化应用图标。
 * **只缩不放**：`PackageManager.getApplicationIcon` 的原生 Drawable 通常已是 192×192（约 147KB），
 * 而网格格子在 density 2.75 上约 253px；盲目放大会比现状更差，故目标取
 * `min(渲染边长, 原生固有边长)`。
 *
 * **必须输出 shareable 的 BitmapImage**：Coil 3 的 `MemoryCacheService.setCacheValue` 只写
 * `Image.shareable == true` 的图。之前原生尺寸分支返回 `DrawableImage(shareable = false)`，
 * 图标于是永远不进内存缓存（`memoryCache.size` 恒为 0），每次滚动 / 重开都要重新走
 * PackageManager + 栅格化，表现为图标短暂空白；把缓存百分比调多大都无效。
 * 这里统一 `setBounds` + `Canvas.draw` 到新 Bitmap（`AdaptiveIconDrawable` 不是 BitmapDrawable，
 * 不能直接取 bitmap），再以 shareable 交给 Coil。不做 in-flight 去重：
 * Coil 的 `EngineInterceptor` 已按缓存键维护 in-flight 表。
 */
class AppIconFetcher(
    private val context: Context,
    private val packageName: String,
    private val targetPx: Int,
    private val userId: Int = 0,
) : Fetcher {
    private companion object {
        const val TAG = "LunoAppIcon"
    }

    override suspend fun fetch(): FetchResult? {
        val source =
            runCatching {
                AppIcons.drawable(context, packageName, userId = userId)
            }.onFailure {
                // 取图失败会直接渲染成空白格；留一条日志，区分「慢」和「真的取不到」。
                LunoLog.w(TAG, "drawable failed pkg=$packageName user=$userId: ${it.message}")
            }.getOrNull() ?: run {
                LunoLog.d(TAG, "drawable missing pkg=$packageName user=$userId")
                return null
            }

        val startedAt = SystemClock.elapsedRealtime()
        val result =
            runCatching {
                val intrinsic = maxOf(source.intrinsicWidth, source.intrinsicHeight)
                if (intrinsic <= 0) {
                    LunoLog.d(TAG, "intrinsic<=0 pkg=$packageName user=$userId")
                    return null
                }

                val side = if (targetPx > 0) minOf(targetPx, intrinsic) else intrinsic
                source.setBounds(0, 0, side, side)
                val bitmap = createBitmap(side, side, Bitmap.Config.ARGB_8888)
                source.draw(Canvas(bitmap))
                ImageFetchResult(
                    image = bitmap.asImage(shareable = true),
                    isSampled = side < intrinsic,
                    dataSource = DataSource.DISK,
                )
            }
        // 冷取图（PM 查询 + 栅格化）是图标空白的直接来源；只在明显慢时打点，避免刷屏。
        val cost = SystemClock.elapsedRealtime() - startedAt
        if (cost >= 8) {
            LunoLog.d(TAG, "fetch pkg=$packageName user=$userId ${cost}ms")
        }
        return result.getOrNull()
    }
}

class AppIconFetcherFactory : Fetcher.Factory<AppIconModel> {
    override fun create(
        data: AppIconModel,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher = AppIconFetcher(options.context, data.packageName, data.sizePx, data.userId)
}
