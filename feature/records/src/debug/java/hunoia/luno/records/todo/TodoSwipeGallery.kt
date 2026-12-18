package hunoia.luno.records.todo

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListRowMinHeight
import hunoia.luno.ui.theme.LocalPageCardOpacity
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * 待办行「滑动背景」候选画廊（**仅 debug 源集，不进 release**）。
 *
 * 目的：把现状 V0 与两种改法并排放在半透明列表上对比，再决定落地哪一种：
 *  - V0 · 现状：整块 primaryContainer / errorContainer + 图标（线上现有表现）。
 *  - A  · 图标徽章：背景层透明，仅在边缘露一个圆形 tonal 徽章，不再整块铺色。
 *  - C  · 自定义手势：视觉同 A 的徽章，但用自绘拖动重写——完成 / 删除不同阈值，
 *         完成时「绿色闪一下再回弹」而非整行滑没。
 *
 * 三个变体都跑在模拟的「半透明列表 + 彩色页背景」上（`LocalPageCardOpacity = 0.65`），
 * 这样才能看清「卡片透出底色」这个突兀点在每种方案下消没消。整组用真实可拖手势。
 *
 * 真机入口：`adb shell am start -n hunoia.luno.debug/hunoia.luno.ui.theme.DesignGalleryActivity`
 * （画廊里「待办滑动背景」分块；不单独开 Activity）。
 */

private val GalleryBadgeSize = 44.dp
private val GalleryBadgeIconSize = 22.dp
private val GalleryCheckSize = 22.dp

@Composable
fun TodoSwipeGallery(modifier: Modifier = Modifier) {
    var translucent by remember { mutableStateOf(true) }
    val scheme = MaterialTheme.colorScheme

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "待办滑动背景（对比）",
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            modifier = Modifier.padding(start = PageGutter, top = 8.dp),
        )
        Text(
            text = "在半透明列表上看三档效果；左右拖动每条都能试。",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = PageGutter, top = 2.dp, end = PageGutter),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PressTextButton(onClick = { translucent = false }, enabled = translucent) { Text("不透明卡片") }
            PressTextButton(onClick = { translucent = true }, enabled = !translucent) { Text("半透明 65%") }
        }

        // 模拟页面背景：彩色渐变，让半透明卡片的「透色」看得见。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter)
                .clip(LargeShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            scheme.primary.copy(alpha = 0.28f),
                            scheme.tertiary.copy(alpha = 0.20f),
                            scheme.surface,
                        ),
                    ),
                )
                .padding(12.dp),
        ) {
            CompositionLocalProvider(
                LocalPageCardOpacity provides if (translucent) 0.65f else 1f,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VariantLabel("V0 · 现状（整块色）")
                    DismissDemo { state -> SolidBackdrop(state) }

                    VariantLabel("A · 图标徽章（透明背景）")
                    DismissDemo { state -> BadgeFromState(state) }

                    VariantLabel("C · 自定义手势（非对称阈值 + 完成闪回）")
                    CustomSwipeRow()
                }
            }
        }
        Spacer(Modifier.size(12.dp))
    }
}

@Composable
private fun VariantLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

/* ----------------------------- 共用仿真卡体 ----------------------------- */

/** 仿真待办卡体：与真实 TodoCardBody 同底色 / 同形状 / 同内边距，够看滑动透色即可。 */
@Composable
private fun FauxTodoBody(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LargeShape,
        color = cardSurfaceColor(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ListRowMinHeight)
                .padding(
                    start = TileInnerPadding,
                    end = CardContentHorizontalPadding,
                    top = TileInnerPadding,
                    bottom = TileInnerPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(GalleryCheckSize)
                    .clip(CircleShape)
                    .border(2.dp, scheme.primary, CircleShape),
            )
            Spacer(Modifier.width(CardInnerSpacing))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SegmentedGap),
            ) {
                Text(
                    text = "示例待办 · 记得带伞和午饭",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "今天 · 高优先级",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* --------------------------- SwipeToDismissBox 版 --------------------------- */

/** 用官方 SwipeToDismissBox 跑一条；松手滑走后停 ~0.85s 再 reset，方便反复试。 */
@Composable
private fun DismissDemo(backdrop: @Composable (SwipeToDismissBoxState) -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { total -> total * 0.4f },
    )
    LaunchedEffect(state.settledValue) {
        if (state.settledValue != SwipeToDismissBoxValue.Settled) {
            delay(850)
            state.reset()
        }
    }
    SwipeToDismissBox(
        state = state,
        backgroundContent = { backdrop(state) },
        onDismiss = {},
    ) {
        FauxTodoBody()
    }
}

/** V0：复刻线上现状——整块随方向变色的实底 + 图标淡入放大。 */
@Composable
private fun SolidBackdrop(state: SwipeToDismissBoxState) {
    val scheme = MaterialTheme.colorScheme
    val direction = state.dismissDirection
    val completing = direction == SwipeToDismissBoxValue.StartToEnd
    val progress = abs(state.progress).coerceIn(0f, 1f)

    if (direction == SwipeToDismissBoxValue.Settled) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(LargeShape)
            .background(if (completing) scheme.primaryContainer else scheme.errorContainer),
        contentAlignment = if (completing) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Icon(
            imageVector = if (completing) LunoIcons.Check.vector else LunoIcons.Delete.vector,
            contentDescription = null,
            tint = if (completing) scheme.onPrimaryContainer else scheme.onErrorContainer,
            modifier = Modifier
                .padding(horizontal = TodoCheckHorizontalPadding)
                .size(GalleryCheckSize)
                .graphicsLayer {
                    alpha = 0.35f + 0.65f * progress
                    val scale = 0.8f + 0.2f * progress
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

/** A：只有图标徽章，背景透明——空隙透出的是页面背景而不是实色块。 */
@Composable
private fun BadgeFromState(state: SwipeToDismissBoxState) {
    val direction = state.dismissDirection
    if (direction == SwipeToDismissBoxValue.Settled) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    BadgeBackdrop(
        completing = direction == SwipeToDismissBoxValue.StartToEnd,
        progress = abs(state.progress).coerceIn(0f, 1f),
    )
}

/** 透明底 + 边缘一枚圆形 tonal 徽章（图标随 progress 淡入放大）。 */
@Composable
private fun BadgeBackdrop(completing: Boolean, progress: Float, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (completing) scheme.primary else scheme.error
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = if (completing) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        if (progress > 0.01f) {
            Box(
                modifier = Modifier
                    .padding(horizontal = TodoCheckHorizontalPadding)
                    .size(GalleryBadgeSize)
                    .graphicsLayer {
                        alpha = (0.25f + 0.75f * progress).coerceIn(0f, 1f)
                        val scale = 0.7f + 0.3f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (completing) LunoIcons.Check.vector else LunoIcons.Delete.vector,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(GalleryBadgeIconSize),
                )
            }
        }
    }
}

/* ---------------------------- 自定义手势版（C） ---------------------------- */

/**
 * C：自绘横向拖动。相比 SwipeToDismissBox（双向共用阈值、整行滑走）：
 *  - 完成 / 删除**不同阈值**（右滑 ~88dp 完成，左滑 ~140dp 删除）；
 *  - 完成不是整行滑没，而是「绿色闪一下 + 弹回原位」；
 *  - 删除才滑出，滑出后归位以便反复试。
 */
@Composable
private fun CustomSwipeRow() {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var offsetX by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    var flashAlpha by remember { mutableFloatStateOf(0f) }

    // 阈值 dp → px；非对称（完成比删除更容易触发）。
    val density = LocalDensity.current
    val completeThresholdPx = with(density) { 96.dp.toPx() }
    val deleteThresholdPx = with(density) { 140.dp.toPx() }

    val completing = offsetX > 0f
    val progress = if (widthPx > 0f) (abs(offsetX) / widthPx).coerceIn(0f, 1f) else 0f

    suspend fun settle(target: Float) {
        animate(
            initialValue = offsetX,
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) { value, _ -> offsetX = value }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width.toFloat() },
    ) {
        // 背景徽章：跟随拖动方向与行程。
        BadgeBackdrop(completing = completing, progress = progress)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX }
                .pointerInput(completeThresholdPx, deleteThresholdPx, widthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {},
                        onDragCancel = { scope.launch { settle(0f) } },
                        onDragEnd = {
                            val v = offsetX
                            when {
                                v >= completeThresholdPx -> scope.launch {
                                    // 完成闪回：整卡绿色闪一下再弹回。
                                    launch {
                                        animate(0f, 0.22f, animationSpec = tween(90)) { a, _ -> flashAlpha = a }
                                        animate(0.22f, 0f, animationSpec = tween(280)) { a, _ -> flashAlpha = a }
                                    }
                                    settle(0f)
                                }

                                v <= -deleteThresholdPx -> scope.launch {
                                    // 删除滑出后再归位，方便反复试。
                                    animate(offsetX, -widthPx, animationSpec = tween(180)) { a, _ -> offsetX = a }
                                    offsetX = 0f
                                }

                                else -> scope.launch { settle(0f) }
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            offsetX = (offsetX + amount).coerceIn(-widthPx, widthPx)
                        },
                    )
                },
        ) {
            FauxTodoBody()
            if (flashAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(LargeShape)
                        .background(scheme.primary.copy(alpha = flashAlpha)),
                )
            }
        }
    }
}

/** 徽章左右内边距与真实 TodoRow 一致（20dp）。 */
private val TodoCheckHorizontalPadding = 20.dp
