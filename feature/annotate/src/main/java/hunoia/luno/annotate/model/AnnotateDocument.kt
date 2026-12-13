package hunoia.luno.annotate.model

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hunoia.luno.annotate.render.BaseImage
import hunoia.luno.capability.inpaint.InpaintEngineProvider
import hunoia.luno.config.model.data.AnnotateToolStyle
import kotlin.math.max
import kotlin.math.roundToInt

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

    /** 背景擦除的次级模式切换（擦除 / 恢复 / 魔法 / 消除）。 */
    fun setBackgroundMode(mode: BackgroundEraseMode) {
        state = AnnotateOps.setBackgroundMode(state, mode)
    }

    /** 消除工具次级模式切换（物体 / 克隆）。 */
    fun setRemoveMode(mode: RemoveMode) {
        state = AnnotateOps.setRemoveMode(state, mode)
    }

    /** 克隆图章源点设置 / 清除。 */
    fun setCloneSource(source: Pt?) {
        state = AnnotateOps.setCloneSource(state, source)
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

    // ------------------------------------------------------------------
    // 消除掩膜（REMOVE 模式）：UI 瞬态，不进撤销 / 导出。
    // 掩膜位图原地涂抹，用 [removeMaskRevision] 驱动画布重绘。
    // ------------------------------------------------------------------

    /** 消除掩膜（ALPHA_8，最长边 ≤ [REMOVE_MASK_MAX]）；null = 未画。 */
    var removeMask: Bitmap? = null
        private set

    /** 掩膜版本：每次创建 / 涂抹 / 清空自增，画布与工具条读它触发重绘 / 刷新。 */
    var removeMaskRevision by mutableIntStateOf(0)
        private set

    private var removeMaskCanvas: Canvas? = null
    private var removeMaskPaint: Paint? = null
    private var removeMaskScaleX = 1f
    private var removeMaskScaleY = 1f

    /**
     * 往消除掩膜里点一个笔刷 dab（图片坐标 + 图片像素直径）。
     * 掩膜按需创建：ALPHA_8、最长边 ≤ 2048，避免大图上分配整幅 ARGB 掩膜。
     */
    fun addRemoveMaskDab(center: Pt, widthImagePx: Float) {
        val mask = ensureRemoveMask() ?: return
        val canvas = removeMaskCanvas ?: return
        val paint = removeMaskPaint ?: Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }.also { removeMaskPaint = it }
        canvas.drawCircle(
            center.x * removeMaskScaleX,
            center.y * removeMaskScaleY,
            (widthImagePx / 2f * removeMaskScaleX).coerceAtLeast(0.75f),
            paint,
        )
        removeMaskRevision++
    }

    /** 把一张区域掩膜（魔法擦返回的缩略图掩膜）并入消除掩膜。 */
    fun mergeRemoveMask(regionMask: Bitmap) {
        val mask = ensureRemoveMask() ?: return
        val canvas = removeMaskCanvas ?: return
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            regionMask,
            null,
            RectF(0f, 0f, mask.width.toFloat(), mask.height.toFloat()),
            paint,
        )
        removeMaskRevision++
    }

    /** 清空掩膜。位图不主动回收：上一帧可能仍有绘制引用，交给 GC。 */
    fun clearRemoveMask() {
        if (removeMask == null) return
        removeMask = null
        removeMaskCanvas = null
        removeMaskPaint = null
        removeMaskRevision++
    }

    private fun ensureRemoveMask(): Bitmap? {
        removeMask?.let { return it }
        val w = imageWidth
        val h = imageHeight
        if (w <= 0 || h <= 0) return null
        val longest = max(w, h)
        val scale = if (longest > REMOVE_MASK_MAX) REMOVE_MASK_MAX.toFloat() / longest else 1f
        val mw = (w * scale).roundToInt().coerceAtLeast(1)
        val mh = (h * scale).roundToInt().coerceAtLeast(1)
        val mask = Bitmap.createBitmap(mw, mh, Bitmap.Config.ALPHA_8)
        removeMask = mask
        removeMaskCanvas = Canvas(mask)
        removeMaskScaleX = mw.toFloat() / w
        removeMaskScaleY = mh.toFloat() / h
        removeMaskRevision++
        return mask
    }

    /**
     * 执行消除：掩膜为空或引擎返回 null 时返回 false；成功则加入一步可撤销的
     * [InpaintPatchElement] 并清空掩膜。调用方负责 busy 态与失败提示。
     */
    suspend fun applyRemove(base: BaseImage): Boolean {
        val mask = removeMask ?: return false
        val result = InpaintEngineProvider.get().inpaint(base.bitmap, mask) ?: return false
        add(
            InpaintPatchElement(
                id = nextElementId(),
                rect = PxRect(result.left, result.top, result.right, result.bottom).normalized(),
                patch = result.bitmap,
            ),
        )
        clearRemoveMask()
        return true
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
        // 换底图后掩膜坐标作废。
        clearRemoveMask()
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

    private companion object {
        /** 消除掩膜最长边上限（像素）：ALPHA_8 下 2048 长边 ≈ 4MB，足够边界精度。 */
        const val REMOVE_MASK_MAX = 2048
    }
}
