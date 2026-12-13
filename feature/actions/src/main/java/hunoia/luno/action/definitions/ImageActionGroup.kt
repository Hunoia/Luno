package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.ui.icon.LunoIcons

/**
 * 图片 / 屏幕标注动作组（计划 2026-11-04-annotate）。
 *
 * 两个动作共用 `:feature:annotate` 的引擎，只是宿主不同：
 * 屏幕标注挂无障碍浮层（需要 a11y 截屏回退），图片编辑走透明 Activity。
 */
internal object ImageActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            "screen.annotate",
            "屏幕标注",
            ActionCategory.ANNOTATION,
            Capability.Accessibility,
            iconId = LunoIcons.Brush.id,
        ),
        ActionDefinition(
            "image.edit",
            "图片标注",
            ActionCategory.ANNOTATION,
            Capability.None,
            iconId = LunoIcons.Image.id,
        ),
        ActionDefinition(
            "image.recognize",
            "拍照识别",
            ActionCategory.RECOGNITION,
            Capability.None,
            iconId = LunoIcons.Camera.id,
        ),
        ActionDefinition(
            "image.recognizeGallery",
            "从相册选图",
            ActionCategory.RECOGNITION,
            Capability.None,
            iconId = LunoIcons.PhotoLibrary.id,
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register("screen.annotate") { Action.ScreenAnnotate }
        ActionMappingRegistry.register("image.edit") { Action.ImageEdit }
        ActionMappingRegistry.register("image.recognize") { Action.PhotoRecognize }
        ActionMappingRegistry.register("image.recognizeGallery") { Action.ImageRecognizeGallery }
    }
}
