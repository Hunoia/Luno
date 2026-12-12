package hunoia.luno.action.controller

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import hunoia.luno.actions.R
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.TextInsertResult
import hunoia.luno.core.LunoLog as Log

/**
 * 把文本「拖到」屏幕某点，直接写进落点下（或当前焦点）的输入框。
 *
 * 默认**不碰剪贴板**：用 `ACTION_SET_TEXT` 在光标处插入（必要时用 `ACTION_SET_SELECTION`
 * 把光标移到插入末尾）。只有目标输入框不支持 SET_TEXT（WebView / 自定义编辑器、
 * 密码框）时，才退回「写剪贴板 + ACTION_PASTE」，并用 [TextInsertResult.InsertedViaClipboard]
 * 告知调用方（UI 可以提示这次动了剪贴板）。
 *
 * 为什么不用系统拖放：跨应用拖放要求系统把 drop 事件派给悬浮窗**下面**的窗口，
 * 而网格面板是一整块全屏可触摸浮窗（不这么做就接不到卡片外的触摸），drop 会被
 * 它自己吞掉。所以输入只能走无障碍节点。
 *
 * 三个容易踩的点：
 * - **不能只信 `rootInActiveWindow`**：面板自己可获焦，active window 就是面板窗口，
 *   它下面的焦点查询永远落到本应用（结果是「明明有输入框却报告找不到」）。
 *   必须在应用窗口列表里逐窗查 `findFocus(FOCUS_INPUT)`。
 * - **排除的是 overlay，不是「本应用」**：面板 / 悬浮球 / 悬浮卡 / 小窗都是
 *   `TYPE_APPLICATION_OVERLAY` / `TYPE_ACCESSIBILITY_OVERLAY`，靠窗口类型就能排掉。
 *   按包名跳过会把 Luno 自己的 Activity 一起排掉，Luno 内「拖到输入框」整条失效。
 * - **焦点切换是异步的**：`ACTION_FOCUS` 发出后立刻写文本，目标往往还没拿到焦点。
 *   先等一拍再写。
 */
object TextInserter {

    private const val TAG = LOG_TAG

    /** 焦点切换后的等待：太短目标还没拿到焦点，太长用户能感受到延迟。 */
    internal const val FocusSettleMs = 60L
    internal const val PasteRetryMs = 40L

    /** 面板刚关掉时应用窗口要过一拍才重新变成可交互窗口：查找失败时重试几次。 */
    internal const val FindAttempts = 4
    internal const val FindRetryMs = 120L

    /** 把文本写入当前焦点输入框。 */
    fun insertFocused(service: AccessibilityService, text: String): TextInsertResult {
        if (text.isEmpty()) return TextInsertResult.Failed
        repeat(FindAttempts) { attempt ->
            val node = focusedInput(service)
                ?: activeRootInput(service, 0, 0)
                ?: singleInputInTopWindow(service)
            if (node != null) return writeText(service, node, text)
            if (attempt < FindAttempts - 1) SystemClock.sleep(FindRetryMs)
        }
        return TextInsertResult.NoTarget
    }

    /**
     * 在焦点输入框上按 IME 回车（提交/搜索）；无焦点输入框返回 false（调用方据此跳过）。
     */
    fun submitFocused(service: AccessibilityService): Boolean {
        repeat(FindAttempts) { attempt ->
            val node = focusedInput(service)
                ?: activeRootInput(service, 0, 0)
                ?: singleInputInTopWindow(service)
            if (node != null) {
                return node.performAction(
                    AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id,
                )
            }
            if (attempt < FindAttempts - 1) SystemClock.sleep(FindRetryMs)
        }
        return false
    }

    /**
     * 能否作为输入定位窗口（纯函数，单测钉住）：只认**应用窗口**。
     *
     * 不看包名：Luno 自己的 Activity 也是合法输入目标（管理页搜索框 / OCR 编辑框 /
     * 自家弹层）。面板、悬浮球、悬浮卡、小窗都是 overlay 类型，由类型本身排除。
     */
    internal fun isInputLocatableWindow(windowType: Int): Boolean = windowType == AccessibilityWindowInfo.TYPE_APPLICATION

    /** 可承载输入框的应用窗口（顺序沿用 `windows`，与各查找入口的反向遍历一致）。 */
    private fun applicationWindows(service: AccessibilityService): List<AccessibilityWindowInfo> = runCatching { service.windows }
        .getOrNull()
        .orEmpty()
        .filterNotNull()
        .filter { isInputLocatableWindow(it.type) }

    fun insertAt(service: AccessibilityService, text: String, x: Int, y: Int): TextInsertResult {
        if (text.isEmpty()) return TextInsertResult.Failed
        repeat(FindAttempts) { attempt ->
            val node = editableNodeAt(service, x, y)
                ?: focusedInput(service)
                ?: activeRootInput(service, x, y)
                ?: singleInputInTopWindow(service)
            if (node != null) {
                val bounds = Rect().also { runCatching { node.getBoundsInScreen(it) } }
                Log.i(
                    TAG,
                    "drag drop at ($x,$y): target pkg=${node.packageName} cls=${node.className} " +
                        "bounds=$bounds editable=${node.isEditable} focused=${node.isFocused} attempt=$attempt",
                )
                return writeText(service, node, text)
            }
            if (attempt < FindAttempts - 1) SystemClock.sleep(FindRetryMs)
        }
        Log.i(TAG, "drag drop at ($x,$y): no editable node, windows=${describeWindows(service)}")
        return TextInsertResult.NoTarget
    }

    /** 先拿到焦点，然后优先直接写文本；不行才退回剪贴板粘贴。 */
    private fun writeText(service: AccessibilityService, node: AccessibilityNodeInfo, text: String): TextInsertResult {
        if (!node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            if (!node.isFocused) node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            // 焦点切换异步生效，等一拍再写。
            SystemClock.sleep(FocusSettleMs)
        }
        if (setTextInserting(node, text)) return TextInsertResult.Inserted
        // 仅剩「目标只认粘贴」的编辑器（WebView/自定义）才动剪贴板。
        if (!ClipboardCenter.writeTextImmediate(text, service.getString(R.string.clipboard_label))) return TextInsertResult.Failed
        repeat(2) { attempt ->
            if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return TextInsertResult.InsertedViaClipboard
            if (attempt == 0) SystemClock.sleep(PasteRetryMs)
        }
        Log.i(TAG, "drag drop: paste rejected after setText unsupported")
        return TextInsertResult.Failed
    }

    /**
     * 在光标处插入文本（有选区则替换选区），再把光标移到插入内容之后。
     * 密码框读不到明文（`node.text` 是掩码），不走这条避免抹掉已输字符。
     */
    private fun setTextInserting(node: AccessibilityNodeInfo, text: String): Boolean {
        if (node.isPassword) return false
        if (node.actionList.none {
                it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT.id
            }
        ) {
            return false
        }
        // 占位提示词（hint）在部分 ROM / 编辑器里会直接出现在 `text` 里。
        // 直接拼进去会把「发送消息」「输入内容」这类提示一起写进正文，所以先认作空框。
        val rawText = node.text?.toString().orEmpty()
        val hint = node.hintText?.toString()
        val hintOnly = !hint.isNullOrEmpty() && rawText.trim() == hint.trim()
        val current = if (hintOnly) "" else rawText
        val selStart = node.textSelectionStart
        val selEnd = node.textSelectionEnd
        val hasSelection = !hintOnly && selStart >= 0 && selEnd >= selStart && selEnd <= current.length
        val insertAt = if (hasSelection) selStart else current.length
        val replaceEnd = if (hasSelection) selEnd else current.length
        val merged = current.substring(0, insertAt) + text + current.substring(replaceEnd)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, merged)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok) {
            val caret = insertAt + text.length
            val selection = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
        }
        Log.i(
            TAG,
            "drag drop: setText ok=$ok len=${merged.length} at=$insertAt " +
                "hintOnly=$hintOnly hint=${hint?.take(20)}",
        )
        return ok
    }

    /**
     * 落点下最深的输入节点。只看**应用窗口**（悬浮窗是 overlay 类型，不属于应用窗口）；
     * 本应用自己的 Activity 同样是应用窗口，照常参与（见 [isInputLocatableWindow]）。
     */
    internal fun editableNodeAt(service: AccessibilityService, x: Int, y: Int): AccessibilityNodeInfo? {
        for (window in applicationWindows(service).asReversed()) {
            val root = runCatching { window.root }.getOrNull() ?: continue
            deepestInputContaining(root, x, y)?.let { return it }
        }
        return null
    }

    /**
     * 最后一个兵底：落点没命中、也没有焦点输入框时，若**最上层应用窗口只有一个**输入节点，
     * 就用它（常见于只有一个搜索框的应用）。多于一个就不猜，避免往错的地方写。
     */
    internal fun singleInputInTopWindow(service: AccessibilityService): AccessibilityNodeInfo? {
        val root = applicationWindows(service).asReversed()
            .firstNotNullOfOrNull { window -> runCatching { window.root }.getOrNull() }
            ?: return null
        val found = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty() && found.size < 2) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser && isInputNode(node)) found.add(node)
            for (i in 0 until node.childCount) {
                runCatching { node.getChild(i) }.getOrNull()?.let(queue::add)
            }
        }
        return found.singleOrNull()
    }

    internal fun describeWindows(service: AccessibilityService): String {
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        return windows.joinToString(prefix = "[", postfix = "]") { window ->
            val pkg = window?.root?.packageName?.toString()
            "${window?.type}:$pkg"
        }
    }

    /**
     * 当前激活窗口（`rootInActiveWindow`）里的输入框：面板关掉后它通常就是目标应用。
     *
     * 不用包名判断：面板 / 悬浮球等自家 overlay 被顶成活动窗口时，
     * `rootInActiveWindow` 的 `windowId` 不在应用窗口集合里，据此排除；
     * Luno 自己的 Activity 成为活动窗口时照常参与。
     */
    internal fun activeRootInput(service: AccessibilityService, x: Int, y: Int): AccessibilityNodeInfo? {
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return null
        if (applicationWindows(service).none { it.id == root.windowId }) return null
        return deepestInputContaining(root, x, y)
            ?: runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }
                .getOrNull()
                ?.takeIf { it.isVisibleToUser && isInputNode(it) }
    }

    /**
     * 当前焦点输入框：**逐个应用窗口**查 `findFocus(FOCUS_INPUT)`。
     * `service.rootInActiveWindow` 会被本面板自己的窗口顶掉，不能直接用。
     */
    internal fun focusedInput(service: AccessibilityService): AccessibilityNodeInfo? {
        for (window in applicationWindows(service).asReversed()) {
            val root = runCatching { window.root }.getOrNull() ?: continue
            val focused = runCatching {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            }.getOrNull() ?: continue
            if (focused.isVisibleToUser && isInputNode(focused)) return focused
        }
        return null
    }

    /**
     * 输入节点判定不只靠 [AccessibilityNodeInfo.isEditable]：Compose/WebView 的输入框
     * 未必置这个标志，但都会声明 `ACTION_SET_TEXT`；原生的写 `EditText` 类名。
     */
    private fun isInputNode(node: AccessibilityNodeInfo): Boolean = node.isEditable ||
        node.actionList.any {
            it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT.id
        } ||
        node.className?.toString()?.contains("EditText") == true

    /** 迭代遍历：取包含落点、可见且是输入节点的最深节点。 */
    private fun deepestInputContaining(
        root: AccessibilityNodeInfo,
        x: Int,
        y: Int,
    ): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestDepth = -1
        val bounds = Rect()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>().apply { add(root to 0) }
        while (queue.isNotEmpty()) {
            val (node, depth) = queue.removeFirst()
            bounds.setEmpty()
            runCatching { node.getBoundsInScreen(bounds) }
            val contains = bounds.contains(x, y)
            if (contains && depth >= bestDepth && node.isVisibleToUser && isInputNode(node)) {
                best = node
                bestDepth = depth
            }
            // 落点不在这个子树的范围里就不必往下找（bounds 是子树并集，粗筛即可）。
            if (!contains) continue
            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                queue.add(child to (depth + 1))
            }
        }
        return best
    }
}
