package hunoia.luno.annotate.model

/** 工具类型。序号即工具条顺序，持久化只存风格，不存笔迹。 */
enum class ToolKind {
    PEN,
    HIGHLIGHT,
    ERASER,
    TEXT,
    MOSAIC,
    SELECT,

    // 形状已合并为单个工具（子类型见 [ShapeKind]），裁剪接管导出选区。
    SHAPE,
    CROP,
    NUMBER,

    // 局部模糊（真模糊，非马赛克）。
    BLUR,

    // 背景擦除：直接擦底图（变透明），导出透明 PNG；与 ERASER（只擦标注层）不同。
    BACKGROUND_ERASER,

    // 图片贴纸。
    STICKER,
}

/**
 * 形状工具的子类型。选择 SHAPE 工具后在样式面板里切换，
 * 实际元素类型映射到 [elementKind]。
 */
enum class ShapeKind {
    RECT,
    ELLIPSE,
    ROUND_RECT,
    TRIANGLE,
    LINE,
    DASHED_LINE,
    ARROW,
    CHECK,
    CROSS,
    ;

    val elementKind: ElementKind get() = when (this) {
        RECT -> ElementKind.RECT
        ELLIPSE -> ElementKind.ELLIPSE
        ROUND_RECT -> ElementKind.ROUND_RECT
        TRIANGLE -> ElementKind.TRIANGLE
        LINE -> ElementKind.LINE
        DASHED_LINE -> ElementKind.DASHED_LINE
        ARROW -> ElementKind.ARROW
        CHECK -> ElementKind.CHECK
        CROSS -> ElementKind.CROSS
    }
}

/**
 * 背景擦除的次级模式（切走工具时复位为 [ERASE]）。
 * - [ERASE]：手动笔刷把底图涂抹区擦成透明；
 * - [RESTORE]：笔刷把原图补回（撤销式修补）；
 * - [MAGIC]：点按泛洪擦除连通的相近颜色区域；
 * - [REMOVE]：内容感知消除——涂抹 / 点选掩膜后按「消除」用周围内容补齐（去物 / 去线 / 克隆）。
 *   与 [ERASE] 的区别：结果不留透明镂空，底图被合成内容替换，可继续导出不透明图。
 */
enum class BackgroundEraseMode {
    ERASE,
    RESTORE,
    MAGIC,
    REMOVE,
}

/**
 * REMOVE 模式的次级模式（切走工具时复位为 [OBJECT]）。
 *
 * 线条消除不单列模式：引擎按掩膜形态自动识别细长洞并走向快速插值路径，
 * 用 [OBJECT] 沿线条涂抹即可。
 */
enum class RemoveMode {
    /** 物体 / 线条消除（掩膜驱动的内容感知填充）。 */
    OBJECT,

    /** 克隆图章：先点一下画布设源点，再沿轨迹从源区域取样盖章。 */
    CLONE,
}
