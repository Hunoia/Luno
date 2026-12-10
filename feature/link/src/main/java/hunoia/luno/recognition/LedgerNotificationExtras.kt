package hunoia.luno.recognition

/** 记账通知的公开载荷键与入口：`:app` 的 MainActivity 消费「失败重试」草稿时用。 */
object LedgerNotificationExtras {
    /** 失败通知「手动记一笔」携带的 LedgerEntry JSON（接收方转成 LedgerEntryDraft）。 */
    const val EXTRA_DRAFT_JSON = "hunoia.luno.extra.LEDGER_DRAFT_JSON"

    /** 「打开记一笔」携带的 LedgerEntryPrefill JSON（金额可为空）。 */
    const val EXTRA_OPEN_ENTRY_JSON = "hunoia.luno.extra.LEDGER_OPEN_ENTRY_JSON"

    /**
     * 主 Activity 的全限定类名：`feature:link` 不能引用 `:app` 的类，所以用显式组件名拉起。
     *
     * **不用** `getLaunchIntentForPackage`：桌面图标可能是「隐藏」状态（alias 全禁用），
     * 那样拿不到入口、按钮会静默消失。**也不加隐式 Action 的 intent-filter**：MainActivity
     * 已导出，多一个可被外部构造的入口等于允许别的应用伪造记账草稿。
     * 类名漂移由 `MainActivityClassNameTest` 守住。
     */
    const val MAIN_ACTIVITY_CLASS = "hunoia.luno.ui.MainActivity"
}
