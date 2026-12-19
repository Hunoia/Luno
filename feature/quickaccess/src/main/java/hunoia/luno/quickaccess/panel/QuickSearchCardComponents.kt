package hunoia.luno.quickaccess.panel

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import hunoia.luno.quickaccess.R
import hunoia.luno.search.QuickLaunchFacade
import hunoia.luno.search.query.SearchAction
import hunoia.luno.search.query.SearchIcon
import hunoia.luno.search.query.SearchResult
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.SearchIconCache
import hunoia.luno.ui.theme.CompactInteractiveSize
import hunoia.luno.ui.theme.ContainerRadius
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.containerShape
import hunoia.luno.ui.theme.panelTileContainer
import hunoia.luno.ui.theme.subtleSurfaceColor

/** 卡片之间的纵向间距：比卡内条目间距大，才读得出“一张卡”。 */
internal val CardGroupGap = 10.dp

/**
 * 小卡标题预览：保留换行让正文吃满两行，但硬截上限。
 * 剪贴正文上限 100KB，整段塞进 `Text` 会在主线程量到卡顿（平铺路径同样先 `rowPreview`）。
 */
internal fun cardPreview(text: String, limit: Int = 240): String {
    val trimmed = text.trim()
    return if (trimmed.length > limit) trimmed.take(limit) else trimmed
}

private val CardRowGap = 6.dp
private val CardRowInset = 8.dp

/** 竖版磁贴宽度：图标 40dp + 名字两行居中。 */
private val TileWidth = 72.dp
private val TileIconSize = 40.dp

/** 底片小卡：宽 / 最小高 / 底片内缩（同心圆角）。 */
private val MiniCardWidth = 112.dp
private val MiniCardMinHeight = 72.dp
private val MiniCardInset = 8.dp

/** 胶囊：最小高度与圆角（HEAD 的 chip 口径）。 */
private val ChipMinHeight = 36.dp
private val ChipCorner = 18.dp

/**
 * 大卡骨架：整块半透明底（透出系统模糊）+ 类目标题行 + 横向内容槽。
 * 搜索结果与空态共用同一份，避免两套卡片慢慢漂移。
 */
@Composable
internal fun GroupCard(
    title: String,
    icon: LunoIcon,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(LargeShape)
            .background(searchRowContainer()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon.vector,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        content()
    }
}

/**
 * 卡片内容槽：单个横向滚动行，一卡一行条目，超出横滚。
 *
 * 磁贴 / 底片小卡 / 胶囊共用这一份（同一语义只有一份实现）；行内条目高度由各自形态决定，
 * 同一张卡里因为形态一致所以齐平。
 */
@Composable
internal fun <T> CardRow(
    items: List<T>,
    key: (Int, T) -> Any,
    itemContent: @Composable (T) -> Unit,
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(CardRowInset)
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(CardRowGap),
        verticalAlignment = Alignment.Top,
    ) {
        items.forEachIndexed { index, item ->
            key(key(index, item)) {
                itemContent(item)
            }
        }
    }
}

/**
 * 竖版磁贴：图标上、名字下（图标类结果的形态）。
 *
 * 名字 `minLines = maxLines = 2`：同行磁贴高度一致，不随内容长短变；字体放大时整体长高。
 */
@Composable
internal fun ResultTile(
    result: SearchResult,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(TileWidth)
            .pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SearchIconView(icon = result.icon, size = TileIconSize)
        Spacer(Modifier.height(4.dp))
        Text(
            text = result.title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** 结果胶囊：图标 + 单行文字（非磁贴来源用）。 */
@Composable
internal fun ResultChip(
    result: SearchResult,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .heightIn(min = ChipMinHeight)
            .clip(containerShape(ChipCorner))
            .pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SearchIconView(
            icon = result.icon,
            size = 20.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = result.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
    }
}

/**
 * 底片小卡：半透明面板方块 + 可选前导图标 + 两行文字（文本类条目用）。
 *
 * 文字固定两行（[minLines] / [maxLines] 都为 2）：同一张卡里的小卡高度一致，不随内容长短变，
 * 同时随 fontScale 整体长高（不写死 dp 高度，ui-guidelines §1 第 5 条）。
 *
 * 整卡挂按压 / 长按；固定徽标左上、三点按钮右上，按钮自己消费点击，不会触发整卡点击。
 */
@Composable
internal fun MiniCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    pinned: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onMenuClick: (() -> Unit)? = null,
    menu: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .width(MiniCardWidth)
            .heightIn(min = MiniCardMinHeight)
            .clip(containerShape((ContainerRadius - MiniCardInset).coerceAtLeast(0.dp)))
            .background(panelTileContainer())
            .pressCombinedClickable(
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (pinned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(3.dp)
                    .size(16.dp)
                    .background(subtleSurfaceColor(), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LunoIcons.PushPin.vector,
                    contentDescription = stringResource(R.string.search_result_pinned),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(10.dp),
                )
            }
        }
        if (onMenuClick != null) {
            Box(
                // 叠放是设计意图（角标 / ⋮ 压在正文上，ui-guidelines §4.8）：24dp 紧凑命中区
                // 留在本卡内且不与相邻卡目标重叠，整卡点击仍是替代入口（§1 第 6 条硬下限档）。
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
            ) {
                LunoIconButton(
                    icon = LunoIcons.MoreVert,
                    contentDescription = stringResource(R.string.more),
                    onClick = onMenuClick,
                    hitSize = CompactInteractiveSize,
                )
                menu?.invoke()
            }
        }
    }
}

/** 剪贴小卡：点击回填、长按 / ⋮ 出结果菜单，固定态用角标标记。搜索卡与空态卡共用。 */
@Composable
internal fun ClipMiniCard(
    result: SearchResult,
    pinned: Boolean,
    queryText: String,
    resultPinned: Boolean,
    menu: QuickSearchMenuState,
    onQueryChange: (String) -> Unit,
    onResultAction: (SearchAction, String) -> Unit,
    onToggleResultPin: (String, String) -> Unit,
    onToggleClipPin: () -> Unit,
) {
    val text = (result.primary as? SearchAction.SetQuery)?.text ?: result.title
    MiniCard(
        title = cardPreview(text),
        pinned = pinned,
        onClick = { onQueryChange(backfillText(text)) },
        onLongClick = { menu.openResult(result) },
        onLongClickLabel = stringResource(R.string.more),
        onMenuClick = { menu.openResult(result) },
        menu = {
            ResultActionMenu(
                result = result,
                query = queryText.trim(),
                pinned = resultPinned,
                expanded = menu.result?.key == result.key,
                onDismiss = menu::dismiss,
                onAction = onResultAction,
                onTogglePin = onToggleResultPin,
                clipPinned = pinned,
                onToggleClipPin = onToggleClipPin,
            )
        },
    )
}

/** 历史小卡：点击回填、长按删除，⋮ 出删除菜单。搜索卡与空态卡共用。 */
@Composable
internal fun HistoryMiniCard(
    text: String,
    menu: QuickSearchMenuState,
    onQueryChange: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
) {
    MiniCard(
        title = cardPreview(text),
        leading = {
            Icon(
                imageVector = LunoIcons.Search.vector,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = { onQueryChange(backfillText(text)) },
        onLongClick = { onDeleteHistory(text) },
        onLongClickLabel = stringResource(hunoia.luno.design.R.string.delete),
        onMenuClick = { menu.openHistory(text) },
        menu = {
            HistoryActionMenu(
                expanded = menu.history == text,
                onDismiss = menu::dismiss,
                onDelete = {
                    onDeleteHistory(text)
                    menu.clear()
                },
            )
        },
    )
}

/** [SearchIcon] 的渲染本体：行、卡片、引擎条共用，避免三处各写一套。 */
@Composable
internal fun SearchIconView(
    icon: SearchIcon,
    size: Dp,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val context = LocalContext.current
    when (icon) {
        is SearchIcon.Vector -> Icon(
            imageVector = icon.icon.vector,
            contentDescription = null,
            modifier = modifier.size(size),
            tint = tint,
        )

        is SearchIcon.Bitmap -> Image(
            bitmap = icon.image,
            contentDescription = null,
            modifier = modifier.size(size).clip(SmallShape),
            contentScale = ContentScale.Crop,
        )

        is SearchIcon.AppIcon -> {
            val sizePx = with(LocalDensity.current) { size.toPx().toInt() }
            val cached = icon.bitmap ?: SearchIconCache.get(icon.packageName, sizePx, icon.userId)
            if (cached != null) {
                Image(
                    bitmap = cached,
                    contentDescription = null,
                    modifier = modifier.size(size).clip(SmallShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                AsyncImage(
                    model = QuickLaunchFacade.appIconRequest(context, icon.packageName, sizePx, icon.userId),
                    contentDescription = null,
                    modifier = modifier.size(size).clip(SmallShape),
                    imageLoader = context.imageLoader,
                    contentScale = ContentScale.Crop,
                )
            }
        }

        is SearchIcon.Request -> AsyncImage(
            model = icon.model,
            contentDescription = null,
            modifier = modifier.size(size).clip(SmallShape),
            imageLoader = context.imageLoader,
            contentScale = ContentScale.Crop,
        )

        is SearchIcon.Text -> TextIconGlyph(text = icon.text, size = size, color = tint)

        SearchIcon.None -> Icon(
            imageVector = LunoIcons.Search.vector,
            contentDescription = null,
            modifier = modifier.size(size),
            tint = tint,
        )
    }
}
