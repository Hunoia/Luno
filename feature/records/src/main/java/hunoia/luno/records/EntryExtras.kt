package hunoia.luno.records

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * 记录项面板部件 / 桌面部件 / 提醒通知 → 主应用跳转链路的跨层常量。
 *
 * 网格面板是独立窗口（服务侧 overlay），部件不能直接拿 NavController；复用链接分发的
 * `LinkExtras` 模式：部件经 `LocalContext` 发一个显式 `Intent` 拉起
 * [hunoia.luno.ui.MainActivity]，Activity 写入 [PendingEntryDetail]，导航图消费一次即进详情页。
 * 组件名与 extra key 收口于此，避免 feature 层 import app 层。
 */
object EntryExtras {

    /** 主界面 Activity（显式组件名，跨进程可用）。 */
    const val ACTIVITY_MAIN = "hunoia.luno.ui.MainActivity"

    /** 要打开的记录项详情 id（`String`）。 */
    const val EXTRA_DETAIL_ENTRY_ID = "hunoia.luno.extra.DETAIL_ENTRY_ID"

    /** 打开详情后立即弹出快速记录（`Boolean`）。 */
    const val EXTRA_OPEN_RECORD = "hunoia.luno.extra.ENTRY_OPEN_RECORD"

    /** 拉起主界面并进指定记录项详情页；内置部件、桌面部件、提醒通知共用同一个 Intent 口径。 */
    fun detailIntent(context: Context, entryId: String, openRecord: Boolean = false): Intent = Intent().apply {
        component = ComponentName(context.packageName, ACTIVITY_MAIN)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        putExtra(EXTRA_DETAIL_ENTRY_ID, entryId)
        putExtra(EXTRA_OPEN_RECORD, openRecord)
    }
}
