package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑页保存门禁（ui-guidelines §1 / §4.1）。
 *
 * 编辑页默认是显式保存草稿：字段回调只改本地草稿，返回走共享的放弃确认，保存才落盘。
 * 新增 `*EditScreen` / `*EditorScreen` 必须接入 `rememberEditPageGuard` + `EditDiscardDialog`
 * （或 `rememberEditDraft`）；纯实时设置 / 文档自动保存型编辑页进例外名单并写明理由。
 */
class EditPageSaveGateTest {
    private val editScreenFunction = Regex("""fun\s+[A-Za-z0-9_]*(?:Edit(?:or)?Screen|Edit(?:or)?Page)\s*\(""")
    private val explicitSaveAction = Regex("""LunoIcons\.(Save|Check)\b|R\.string\.(save|entry_save_now)\b""")

    /** 允许即时落盘的实时设置 / 文档编辑页；新增例外必须写明为什么不适合显式保存。 */
    private val liveEditors = mapOf(
        "feature/alert/src/main/java/hunoia/luno/floatball/settings/alert/AlertLayerEditorScreen.kt"
            to "到达提示单层参数实时调参 + 试播",
        "feature/alert/src/main/java/hunoia/luno/floatball/settings/alert/AlertPresetEditorScreen.kt"
            to "到达提示预设层结构实时编辑 + 试播",
        "feature/floatball/src/main/java/hunoia/luno/floatball/settings/FloatBallEditScreen.kt"
            to "悬浮球外观实时设置",
        "feature/gesture/src/main/java/hunoia/luno/gesture/settings/global/GlobalGestureZoneEditor.kt"
            to "识别区边界拖拽实时预览与触发配置",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/settings/GridPanelEditScreen.kt"
            to "网格面板外观 / 功能实时设置",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/settings/SinglePanelEditScreen.kt"
            to "单功能面板外观实时设置",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/settings/panel/ActionPanelEditScreen.kt"
            to "动作面板项拖拽排序实时落盘",
        "feature/notes/src/main/java/hunoia/luno/notes/NoteEditScreen.kt"
            to "笔记正文按文档自动保存（400ms 防抖），不适用表单显式保存",
    )

    @Test
    fun `edit screens use shared draft guard and discard dialog`() {
        val problems = mutableListOf<String>()
        liveEditors.forEach { (path, reason) ->
            if (reason.isBlank()) problems += "$path 的实时编辑例外缺少理由"
        }
        val seenLive = mutableSetOf<String>()
        productionFiles.forEach { file ->
            val code = file.codeText()
            if (!editScreenFunction.containsMatchIn(code)) return@forEach
            val path = file.repoPath()
            val reason = liveEditors[path]
            val hasSaveAction = explicitSaveAction.containsMatchIn(code)
            val hasGuard = "rememberEditPageGuard(" in code
            val hasDiscardDialog = "EditDiscardDialog(" in code
            when {
                reason != null -> {
                    seenLive += path
                    if (hasSaveAction) {
                        problems += "$path 已列入实时编辑例外，但页面出现显式保存动作；请改用共享草稿 API 或移除例外"
                    }
                }

                !hasGuard || !hasDiscardDialog -> {
                    problems += "$path 是编辑页但未接入 rememberEditPageGuard + EditDiscardDialog；" +
                        "显式保存型页面必须走共享草稿 API（实时设置型例外请登记理由）"
                }
            }
        }
        (liveEditors.keys - seenLive).forEach { path ->
            problems += "$path 例外名单已过期：文件里找不到 *EditScreen / *EditorScreen，请移除"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
