package hunoia.luno.annotate.ui.gesture

import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import hunoia.luno.annotate.model.AnnotateDocument
import hunoia.luno.annotate.model.CloneStampElement
import hunoia.luno.annotate.model.ContainFit
import hunoia.luno.annotate.model.Pt
import hunoia.luno.annotate.model.RemoveMode
import hunoia.luno.annotate.model.ToolKind
import hunoia.luno.annotate.model.strokeWidthInImagePx

/**
 * BACKGROUND_ERASER · REMOVE 的手势（从 `ToolGestures` 拆出以控制文件体量）。
 * 路由入口仍在 `ToolGestures.routeToolGesture`。
 */

// ---------------------------------------------------------------------------
// BACKGROUND_ERASER · REMOVE：内容感知消除（涂掩膜 / 点选泛洪）与克隆图章
// ---------------------------------------------------------------------------

/**
 * REMOVE 模式：
 * - OBJECT：拖动 = 往消除掩膜里涂笔刷 dab；单击 = 复用魔法擦的泛洪选物并入掩膜。
 *   掩膜随后由宿主的「消除」按钮交给本模块 `capability.inpaint` 的 [hunoia.luno.capability.inpaint.InpaintEngine]。
 * - CLONE：还没设源点时落一次点设源；已设源点时沿轨迹盖章（抬起提交一个元素）。
 */
internal suspend fun AwaitPointerEventScope.handleRemoveDown(
    host: GestureHost,
    fit: ContainFit,
    down: PointerInputChange,
    startImage: Pt,
    gestureGeneration: Int,
) {
    val document = host.document
    document.selectElement(null)
    if (document.state.removeMode == RemoveMode.CLONE) {
        handleCloneStampDown(host, fit, down, startImage, gestureGeneration)
        return
    }

    val style = document.state.styleFor(ToolKind.BACKGROUND_ERASER)
    val strokeImageWidth = strokeWidthInImagePx(style.strokeWidth, host.density, fit)
    val brushRadiusPx = style.strokeWidth * host.density / 2f
    val step = (strokeImageWidth / 4f).coerceAtLeast(0.5f)
    val stepSq = step * step

    host.gesture.brushCursor = BrushCursor(down.position.asPt(), brushRadiusPx)
    var moved = false
    var lastPt = startImage
    // 落笔先给一个 dab：小物件单击涂抹也能留下有效掩膜。
    document.addRemoveMaskDab(startImage, strokeImageWidth)
    drag(down.id) { change ->
        moved = true
        host.gesture.brushCursor = BrushCursor(change.position.asPt(), brushRadiusPx)
        val p = fit.viewToImage(change.position.asPt()).clampToImageDoc(document)
        val dx = p.x - lastPt.x
        val dy = p.y - lastPt.y
        if (dx * dx + dy * dy >= stepSq) {
            document.addRemoveMaskDab(p, strokeImageWidth)
            lastPt = p
        }
        change.consume()
    }
    host.gesture.brushCursor = null
    if (gestureGeneration != host.gesture.viewTransformGeneration) return

    // 单击（未拖动）：泛洪选中同色区域并入掩膜，覆盖「点一下去掉整块」的操作。
    if (!moved) {
        val base = host.base()
        if (base != null) {
            val flood = hunoia.luno.annotate.model.MagicErase.buildMask(
                base.bitmap,
                startImage.x.toInt(),
                startImage.y.toInt(),
                style.magicTolerance,
            )
            if (flood != null) {
                document.mergeRemoveMask(flood)
                flood.recycle()
            }
        }
    }
}

/** 克隆图章：设源点 / 盖章。源点保留到用户清除或切走工具。 */
private suspend fun AwaitPointerEventScope.handleCloneStampDown(
    host: GestureHost,
    fit: ContainFit,
    down: PointerInputChange,
    startImage: Pt,
    gestureGeneration: Int,
) {
    val document = host.document
    val source = document.state.cloneSource
    if (source == null) {
        // 还没有源点：这次落点就是设源。
        document.setCloneSource(startImage)
        drag(down.id) { it.consume() }
        return
    }

    val style = document.state.styleFor(ToolKind.BACKGROUND_ERASER)
    val strokeImageWidth = strokeWidthInImagePx(style.strokeWidth, host.density, fit)
    val brushRadiusPx = style.strokeWidth * host.density / 2f
    val step = (strokeImageWidth / 4f).coerceAtLeast(0.5f)
    val stepSq = step * step

    host.gesture.brushCursor = BrushCursor(down.position.asPt(), brushRadiusPx)
    val points = ArrayList<Pt>()
    points.add(startImage)
    var lastPt = startImage
    drag(down.id) { change ->
        host.gesture.brushCursor = BrushCursor(change.position.asPt(), brushRadiusPx)
        val p = fit.viewToImage(change.position.asPt()).clampToImageDoc(document)
        val dx = p.x - lastPt.x
        val dy = p.y - lastPt.y
        if (dx * dx + dy * dy >= stepSq) {
            points.add(p)
            lastPt = p
        }
        change.consume()
    }
    host.gesture.brushCursor = null
    if (gestureGeneration != host.gesture.viewTransformGeneration) return

    document.add(
        CloneStampElement(
            id = document.nextElementId(),
            points = points.toList(),
            width = strokeImageWidth,
            sourceOffset = Pt(source.x - startImage.x, source.y - startImage.y),
        ).sanitized(),
    )
}

private fun Pt.clampToImageDoc(document: AnnotateDocument): Pt = Pt(
    x = x.coerceIn(0f, document.imageWidth.toFloat()),
    y = y.coerceIn(0f, document.imageHeight.toFloat()),
)
