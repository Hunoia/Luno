package hunoia.luno.bridge.system

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import hunoia.luno.core.LunoLog as Log

/**
 * 位图落地 / 分享的唯一出口：识屏拾取与 OCR 结果页共用。
 *
 * 之前这套逻辑只长在 `ScreenPickOverlay` 里；结果页也要「复制/分享/保存图片」，
 * 第二份实现必然漂移（图库路径、FileProvider authority、clipData 授权），所以上收到 bridge。
 */
object ImageOutput {

    private const val Tag = "ImageOutput"

    /** 缓存目录保留的分享图数量。 */
    private const val CacheKeepFiles = 5

    /** JPEG 编码质量：92 兼顾速度与截图文字边缘（有损，文字细处可能有轻微振铃）。 */
    private const val JPEG_QUALITY = 92

    /**
     * 写入系统图库（Pictures/Luno），返回 content URI。
     * 用 MediaStore 而非 FileProvider：接收方/粘贴方按普通图片（带 MIME、可被系统预览）处理。
     */
    fun saveToGallery(context: Context, bitmap: Bitmap, prefix: String = "luno"): Uri? = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/Luno",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            Log.w(Tag, "save image: MediaStore insert failed")
            return@runCatching null
        }
        val written = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            } ?: false
        }.getOrDefault(false)
        if (!written) {
            Log.w(Tag, "save image: compress/write failed")
            runCatching { resolver.delete(uri, null, null) }
            return@runCatching null
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    }.onFailure {
        Log.e(Tag, "save image failed: ${it.message}")
    }.getOrNull()

    /** 无损 PNG 写入图库（色卡导出用；JPEG 会把纯色块压出振铃/色带）。 */
    fun savePngToGallery(context: Context, bitmap: Bitmap, prefix: String = "palette"): Uri? = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/Luno",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching null
        val written = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
        }.getOrDefault(false)
        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return@runCatching null
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    }.onFailure {
        Log.e(Tag, "save png failed: ${it.message}")
    }.getOrNull()

    /** PNG 写入缓存，经 FileProvider 分享。 */
    fun savePngToCache(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "palette",
        dirName: String = "palette",
    ): Uri? = runCatching {
        val dir = File(context.cacheDir, dirName).apply { mkdirs() }
        cleanCache(dir)
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.onFailure {
        Log.e(Tag, "save png cache failed: ${it.message}")
    }.getOrNull()

    /** MIME → 图库文件扩展名；识别不了的落 `.img`（媒体扫描仍按 MIME 入库）。 */
    private fun mimeToExtension(mime: String): String = when (mime.substringBefore('/').lowercase()) {
        "image" -> when (mime.substringAfter('/').lowercase()) {
            "jpeg", "jpg" -> "jpg"
            "png" -> "png"
            "webp" -> "webp"
            "gif" -> "gif"
            "bmp" -> "bmp"
            "heic", "heif" -> "heif"
            else -> "img"
        }

        else -> "img"
    }

    /**
     * 已编码的图片字节写入图库（Pictures/Luno），返回 content URI。
     * WebView 长按存图等「拿到的就是原始字节」的路径共用：不再要求先解码成 Bitmap
     * （动图/大图重编码既慢又损质量）。
     */
    fun saveToGallery(
        context: Context,
        bytes: ByteArray,
        mime: String,
        prefix: String = "luno",
    ): Uri? = runCatching {
        val safeMime = mime.takeIf { it.isNotBlank() } ?: "image/*"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                "${prefix}_${System.currentTimeMillis()}.${mimeToExtension(safeMime)}",
            )
            put(MediaStore.Images.Media.MIME_TYPE, safeMime)
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/Luno",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            Log.w(Tag, "save image bytes: MediaStore insert failed")
            return@runCatching null
        }
        val written = runCatching {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } != null
        }.getOrDefault(false)
        if (!written) {
            Log.w(Tag, "save image bytes: write failed")
            runCatching { resolver.delete(uri, null, null) }
            return@runCatching null
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    }.onFailure {
        Log.e(Tag, "save image bytes failed: ${it.message}")
    }.getOrNull()

    /** 写入缓存目录，经 FileProvider 供分享；顺手清理旧文件，不污染图库。 */
    fun saveToCache(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "luno",
        dirName: String = "screen_pick",
    ): Uri? = runCatching {
        val dir = File(context.cacheDir, dirName).apply { mkdirs() }
        cleanCache(dir)
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.onFailure {
        Log.e(Tag, "save cache image failed: ${it.message}")
    }.getOrNull()

    /**
     * 系统分享图片。
     *
     * 必须同时带 clipData：只给 EXTRA_STREAM 时部分应用拿不到读取授权，
     * 会把图片当普通文件/附件显示。
     */
    fun share(
        context: Context,
        uri: Uri,
        label: String = "luno",
        mime: String = "image/jpeg",
    ): Boolean {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, label, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(share, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { context.startActivity(chooser) }
            .onFailure { Log.w(Tag, "share chooser failed: ${it.message}") }
            .isSuccess
    }

    /** 清理分享图缓存，只保留最近 [keep] 张。 */
    fun cleanCache(
        dir: File,
        keep: Int = CacheKeepFiles,
    ) {
        runCatching {
            if (!dir.isDirectory) return
            dir.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(keep)
                ?.forEach { it.delete() }
        }
    }
}
