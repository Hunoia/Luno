package hunoia.luno.annotate.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hunoia.luno.config.model.AnnotateToolStyle

/**
 * 宿主持有的可变文档包装。所有写入口都走 [AnnotateOps]，
 * 保证撤销语义、选区 clamp 与「破坏性清空不进历史」只有一份实现。
 */
class AnnotateDocument(initial: AnnotateState) {

    var state by mutableStateOf(initial)
        private set

    /**
     * 双指缩放/平移。与 [state] 分开存：捏合只更新这一项，
     * 不会让内容绘制/工具条因文档快照变化而重组或重绘。
     */
    var viewTransform by mutableStateOf(AnnotateViewTransform())
        private set

    /** 当前画布安全区域对应的适配缩放，仅用于工具条的适应按钮，不落入文档状态。 */
    var safeViewZoom by mutableFloatStateOf(1f)
        private set

    private var nextId: Long = (initial.elements.maxOfOrNull { it.id } ?: 0L) + 1L

    val imageWidth: Int get() = state.imageWidth
    val imageHeight: Int get() = state.imageHeight

    fun nextElementId(): Long = nextId++

    fun add(element: AnnotationElement) {
        state = AnnotateOps.addElement(state, element)
    }

    fun replace(element: AnnotationElement) {
        state = AnnotateOps.replaceElement(state, element)
    }

    fun undo() {
        state = AnnotateOps.undo(state)
    }

    fun redo() {
        state = AnnotateOps.redo(state)
    }

    /**
     * 清除全部（工具条按钮，可撤销）。
     * 破坏性清空（重截换图）走 `replaceImage(keepElements = false)`，语义不同。
     */
    fun clearAll() {
        state = AnnotateOps.clearAll(state)
    }

    /** 矩形橡皮：擦除与矩形相交的笔迹/形状，一步撤销。 */
    fun eraseInRect(rect: PxRect) {
        state = AnnotateOps.eraseInRect(state, rect)
    }

    /** 单点橡皮：移除点中的那一个元素，一步撤销。 */
    fun removeElement(id: Long) {
        state = AnnotateOps.removeElement(state, id)
    }

    /** SELECT 工具点选 / 取消选中元素（不产生撤销步）。 */
    fun selectElement(id: Long?) {
        state = AnnotateOps.selectElement(state, id)
    }

    /** 工具条删除按钮：删除当前选中的元素，一步撤销。 */
    fun removeSelected() {
        state = AnnotateOps.removeSelected(state)
    }

    /** 图层上移一层（选中元素），一步撤销。 */
    fun raiseSelected() {
        state.selectedElementId?.let { state = AnnotateOps.raiseElement(state, it, toTop = false) }
    }

    /** 图层置顶（选中元素），一步撤销。 */
    fun raiseSelectedToTop() {
        state.selectedElementId?.let { state = AnnotateOps.raiseElement(state, it, toTop = true) }
    }

    /**
     * 复制选中的元素（P2c）：副本按图片短边 2% 平移（至少 8px），生成后选中副本，
     * 一步撤销。没有选中元素时不动。
     */
    fun duplicateSelected() {
        val id = state.selectedElementId ?: return
        val newId = nextElementId()
        val shift = (minOf(imageWidth, imageHeight).toFloat() * 0.02f).coerceAtLeast(8f)
        state = AnnotateOps.duplicateElement(state, id, newId, Pt(shift, shift))
        state = AnnotateOps.selectElement(state, newId)
    }

    /** 选区填充马赛克（B6），一步撤销。 */
    fun fillSelectionMosaic(cellSize: Float) {
        state = AnnotateOps.fillSelectionMosaic(state, nextElementId(), cellSize)
    }

    /** 双指缩放/平移（B7），不进撤销。 */
    fun setViewTransform(zoom: Float, pan: Pt) {
        viewTransform = AnnotateViewTransform(zoom, pan).sanitized()
    }

    fun updateSafeViewZoom(zoom: Float) {
        safeViewZoom = zoom.coerceIn(AnnotateOps.MIN_VIEW_ZOOM, 1f)
    }

    /** 适应按钮：安全区域适配 ↔ 全屏适配。 */
    fun toggleViewZoom() {
        viewTransform = viewTransform.toggled(safeViewZoom)
    }

    fun setSelection(rect: PxRect?) {
        state = AnnotateOps.setSelection(state, rect)
    }

    fun clearSelection() {
        state = AnnotateOps.clearSelection(state)
    }

    fun selectTool(tool: ToolKind) {
        state = AnnotateOps.selectTool(state, tool)
    }

    /** SHAPE 工具的形状子类型切换。 */
    fun setActiveShape(shape: ShapeKind) {
        state = AnnotateOps.setActiveShape(state, shape)
    }

    /** 橡皮的矩形擦开关（工具条次级按钮）。 */
    fun setEraserRect(enabled: Boolean) {
        state = AnnotateOps.setEraserRect(state, enabled)
    }

    /** 背景擦除的次级模式切换（擦除 / 恢复 / 魔法）。 */
    fun setBackgroundMode(mode: BackgroundEraseMode) {
        state = AnnotateOps.setBackgroundMode(state, mode)
    }

    /** 选区擦除：把当前选区整块擦成透明，一步撤销。 */
    fun eraseSelection() {
        state = AnnotateOps.eraseSelection(state, nextElementId())
    }

    /** 加入一个区域擦除元素（魔法擦 / ML 抠图），一步撤销。 */
    fun addBackgroundRegion(mask: android.graphics.Bitmap) {
        state = AnnotateOps.addElement(
            state,
            BackgroundEraseElement(
                id = nextElementId(),
                rect = PxRect.full(imageWidth, imageHeight),
                regionMask = mask,
            ),
        )
    }

    fun updateStyle(tool: ToolKind, style: AnnotateToolStyle) {
        state = AnnotateOps.updateStyle(state, tool, style)
    }

    /** 打开标注时应用持久化偏好（每工具风格）；不进撤销历史。 */
    fun applySettings(styles: Map<ToolKind, AnnotateToolStyle>) {
        state = AnnotateOps.applySettings(state, styles)
    }

    fun replaceImage(width: Int, height: Int, keepElements: Boolean) {
        state = AnnotateOps.replaceImage(state, width, height, keepElements)
        // 换底图后旧视口没有意义，回到适应屏幕。
        viewTransform = viewTransform.reset()
    }

    fun exportCropRect(): PxRect = AnnotateOps.exportCropRect(state)

    /**
     * 画布内联文字编辑器注册的「未提交文本」回调。
     * 导出/退出/重截前先调 [commitPendingText]，否则正在编辑的文字（还没失焦）
     * 会被漏掉：工具栏按钮不一定抢焦点。
     */
    internal var pendingTextCommit: (() -> Unit)? = null

    fun commitPendingText() {
        pendingTextCommit?.invoke()
    }
}
