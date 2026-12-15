package hunoia.luno.bridge.system

import android.content.Context
import android.content.Intent

/** 打开笔记编辑页的 Intent extra：主进程 MainActivity 消费后写 PendingNote。 */
const val EXTRA_OPEN_NOTE_ID = "luno.note.id"

/**
 * 本应用主界面入口（只带 extra，不带业务语义）。
 *
 * `:service` 的面板 / 浮层只能带 Intent extra 拉起主进程，不 import `:app` 的任何类；
 * 主界面用系统主入口（launcher）解析，避免在功能区硬编码 Activity 类名。
 */
fun mainActivityIntent(context: Context, extras: Map<String, String> = emptyMap()): Intent? = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    extras.forEach { (key, value) -> putExtra(key, value) }
}
