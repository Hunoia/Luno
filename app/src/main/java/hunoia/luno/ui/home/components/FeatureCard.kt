package hunoia.luno.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.config.model.HomeFeature
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.BadgeIconSize
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.FeatureCardPreviewHeight
import hunoia.luno.ui.theme.FeatureCardWidth
import hunoia.luno.ui.theme.FeatureScrollHintSize
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.PaletteDotSize
import hunoia.luno.ui.theme.PaletteDotSpacing
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.StatusBadgeMediumSize
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.raisedSurfaceColor
import hunoia.luno.ui.theme.subtleSurfaceColor
import hunoia.luno.ui.theme.trackSurfaceColor

/**
 * 主页「功能」横向卡片行：数量 / 顺序由 [features] 决定（可调，非固定两张）。
 *
 * - 只有 1 个功能：不横滑，直接铺满内容宽（竖版）。
 * - ≥2 个功能：固定卡宽横滑；还能滑动的一侧浮出「渐隐 + 箭头」提示。
 * - 每个功能一种预览构图（调色板色带 / 涟漪环 / 主题色点 / 搜索框 / 分发流），不再统一渐变。
 */
@Composable
fun HomeFeatureCardRow(
    features: List<HomeFeature>,
    onOpen: (HomeFeature) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (features.isEmpty()) return
    if (features.size == 1) {
        val feature = features.first()
        val spec = feature.spec()
        HomeFeatureCard(
            title = stringResource(spec.titleRes),
            icon = spec.icon,
            preview = spec.preview,
            onClick = { onOpen(feature) },
            modifier = modifier.fillMaxWidth(),
        )
        return
    }

    val state = rememberLazyListState()
    val canScrollBackward by remember { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember { derivedStateOf { state.canScrollForward } }
    Box(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            items(features, key = { it.name }) { feature ->
                val spec = feature.spec()
                HomeFeatureCard(
                    title = stringResource(spec.titleRes),
                    icon = spec.icon,
                    preview = spec.preview,
                    onClick = { onOpen(feature) },
                    modifier = Modifier.width(FeatureCardWidth),
                )
            }
        }
        ScrollHint(visible = canScrollBackward, alignEnd = false)
        ScrollHint(visible = canScrollForward, alignEnd = true)
    }
}

/**
 * 缘头滑动提示：只在还有内容的一侧出现，纯视觉（不挂 clickable，手势仍交给 LazyRow）。
 * 渐隐接到卡片底色上，箭头用抬升层胶囊底，避免与自定义页面背景打架。
 */
@Composable
private fun BoxScope.ScrollHint(visible: Boolean, alignEnd: Boolean) {
    if (!visible) return
    val alignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart
    Box(
        modifier = Modifier
            .align(alignment)
            .size(FeatureScrollHintSize)
            .clip(CircleShape)
            .background(raisedSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = LunoIcons.ChevronRight.vector,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(CompactControlIconSize)
                .graphicsLayer { if (!alignEnd) rotationZ = 180f },
        )
    }
}

@Composable
private fun HomeFeatureCard(
    title: String,
    icon: LunoIcon,
    preview: HomeFeaturePreviewKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(LargeShape)
            .background(cardSurfaceColor())
            .pressClickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(FeatureCardPreviewHeight),
        ) {
            FeaturePreview(preview = preview)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon.vector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(RowIconSize),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = CardInnerSpacing),
            )
        }
    }
}

@Composable
private fun FeaturePreview(preview: HomeFeaturePreviewKind) {
    when (preview) {
        HomeFeaturePreviewKind.PaletteBand -> PaletteBandPreview()
        HomeFeaturePreviewKind.RippleRings -> RippleRingsPreview()
        HomeFeaturePreviewKind.ThemeDots -> ThemeDotsPreview()
        HomeFeaturePreviewKind.SearchPill -> SearchPillPreview()
        HomeFeaturePreviewKind.DispatchFlow -> DispatchFlowPreview()
        HomeFeaturePreviewKind.ClipboardLines -> ClipboardLinesPreview()
        HomeFeaturePreviewKind.FreezeBadge -> FreezeBadgePreview()
    }
}

@Composable
private fun PaletteBandPreview() {
    val colors = BuiltinAlertPalettes.CatppuccinMocha.colors
    Row(modifier = Modifier.fillMaxSize()) {
        colors.forEach { argb ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(argb)),
            )
        }
    }
}

@Composable
private fun RippleRingsPreview() {
    val colors = BuiltinAlertPalettes.Dracula.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(trackSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension * 0.42f
            val rings = 3
            repeat(rings) { index ->
                drawCircle(
                    color = Color(colors[index % colors.size]),
                    radius = maxRadius * (index + 1) / rings,
                    center = center,
                    style = Stroke(width = CanvasStrokeWidth.toPx()),
                )
            }
            drawCircle(
                color = Color(colors.first()),
                radius = maxRadius * 0.14f,
                center = center,
            )
        }
    }
}

@Composable
private fun ThemeDotsPreview() {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(subtleSurfaceColor()))
            Box(Modifier.weight(1f).fillMaxHeight().background(trackSurfaceColor()))
        }
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(PaletteDotSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(scheme.primary, scheme.tertiary, scheme.secondary).forEach { color ->
                Box(
                    modifier = Modifier
                        .size(PaletteDotSize)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

@Composable
private fun SearchPillPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(trackSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(RowIconBadgeSize)
                .clip(CapsuleShape)
                .background(cardSurfaceColor())
                .padding(horizontal = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Icon(
                imageVector = LunoIcons.Search.vector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(BadgeIconSize),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(TileInnerPadding)
                    .clip(CapsuleShape)
                    .background(trackSurfaceColor()),
            )
        }
    }
}

@Composable
private fun DispatchFlowPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(trackSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            FlowChip(icon = LunoIcons.Link)
            Icon(
                imageVector = LunoIcons.ArrowForward.vector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(CompactControlIconSize),
            )
            FlowChip(icon = LunoIcons.OpenInNew)
        }
    }
}

@Composable
private fun FlowChip(icon: LunoIcon) {
    Box(
        modifier = Modifier
            .size(RowIconBadgeSize)
            .clip(CircleShape)
            .background(cardSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(BadgeIconSize),
        )
    }
}

@Composable
private fun ClipboardLinesPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(trackSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.68f),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            listOf(1f, 0.72f, 0.86f).forEachIndexed { index, fraction ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(TileInnerPadding)
                        .clip(CapsuleShape)
                        .background(
                            if (index == 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                cardSurfaceColor()
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun FreezeBadgePreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(trackSurfaceColor()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = LunoIcons.AcUnit.vector,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(StatusBadgeMediumSize),
        )
    }
}
