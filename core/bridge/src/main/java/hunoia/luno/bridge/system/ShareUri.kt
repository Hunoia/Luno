package hunoia.luno.bridge.system

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog

/**
 * URI / 文件分享：搜索结果的图片/视频/文档分享共用。
 *
 * 必须同时带 `clipData` 与读授权 flag；[packageName] 非空时直达目标应用，不弹选择器。
 */
fun shareUri(
    context: Context,
    uri: Uri,
    mimeType: String = "*/*",
    label: String = "Luno",
    packageName: String = "",
): Boolean = runCatching {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, label, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (packageName.isNotBlank()) setPackage(packageName)
        }
    val launch =
        if (packageName.isNotBlank()) {
            send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent.createChooser(send, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    context.startActivity(launch)
}.onFailure {
    LunoLog.w(LOG_TAG, "share uri failed: ${it.message}")
}.isSuccess
