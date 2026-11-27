package hunoia.luno.quickaccess.panel
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import hunoia.luno.config.model.MAX_QUERY_CHARS
import hunoia.luno.config.model.SearchEngine
import hunoia.luno.config.model.SearchLaunch
import hunoia.luno.config.model.effectiveLaunch
import hunoia.luno.quickaccess.R
import hunoia.luno.quickaccess.query.SearchAction
import hunoia.luno.quickaccess.query.enginePrimaryAction
import hunoia.luno.quickaccess.query.engineRowIcon
import hunoia.luno.quickaccess.query.imageTarget
import hunoia.luno.ui.component.LunoSearchField
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.theme.BadgeIconSize
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.ListRowMinHeight
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.overlayGlassColor

/**
 * 引擎条：有查询词时给快捷换引擎入口；存在可图片分享的引擎时空态也显示
 * （图片引擎不依赖查询词）。
 * 默认引擎 selected 高亮，点即用该引擎执行当前查询。
 */
@Composable
internal fun QuickSearchEngineBar(
    engines: List<SearchEngine>,
    queryText: String,
    onEngineAction: (SearchAction, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 空查询时也能点的引擎：纯图片引擎 + 图文双模式（contentMode 非 Text）。
    fun imageCapable(engine: SearchEngine): Boolean = engine.imageTarget().isNotBlank() &&
        (
            engine.effectiveLaunch() is SearchLaunch.ShareImage ||
                engine.contentMode != hunoia.luno.config.model.EngineContentMode.Text
            )
    val hasImageEngine = engines.any(::imageCapable)
    if ((queryText.isNotBlank() || hasImageEngine) && engines.size > 1) {
        val searchQuery = queryText.trim()
        LazyRow(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter, vertical = FilterRowVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            // id 可能为空（未归一化的引擎 / 旧数据）：空串直接当 key 会让多条引擎撞成同一个 ""。
            itemsIndexed(engines, key = { idx, engine -> engine.id.ifBlank { "e$idx" } }) { index, engine ->
                val imageEngine = imageCapable(engine)
                PressFilterChip(
                    // 主引擎 = 列表第一位，不再单独选默认。
                    selected = index == 0,
                    enabled = searchQuery.isNotBlank() || imageEngine,
                    onClick = { onEngineAction(enginePrimaryAction(engine, searchQuery), searchQuery) },
                    // 引擎徽标与半透明底色：与下方搜索框/结果行的玻璃质感同一套。
                    leadingIcon = {
                        SearchIconView(icon = engineRowIcon(engine), size = BadgeIconSize)
                    },
                    label = { Text(engine.name) },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        containerColor = overlayGlassColor(),
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    ),
                    border = null,
                )
            }
        }
    }
}

/**
 * 搜索框：Capsule 输入 + 右侧动作（有词 = 清空 + 确认 Check，空词 = 语音）。
 * 确认目标与键盘动作由根组合给（confirmFirst 读实时 query，不能在 remember 里捕获组合期快照）。
 * [asciiEnter] 开（默认）= 英文键盘且回车直达；关 = 中文输入法可用，确认走 Check。
 *
 * 归口 [LunoSearchField]（ui-guidelines §1 第 1 条「单一实现」）：玻璃圆形外壳由本组件包，
 * 字数上限走 [LunoSearchField] 的 `maxLength`，确认 / 语音走 trailing 槽。清空 × 由 [LunoSearchField] 内置。
 */
@Composable
internal fun QuickSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    asciiEnter: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // 语音输入：系统识别器回填 query；没识别器就不显示按钮（不报错）。
    val context = LocalContext.current
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(
                android.speech.RecognizerIntent.EXTRA_RESULTS,
            )?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { heard ->
                onValueChange(backfillText(heard))
            }
        }
    }
    val voiceAvailable = remember(context) {
        Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(
            context.packageManager,
        ) != null
    }
    // 键盘动作保持稳定实例：每次重组新建会让 BasicTextField 的该参数恒变，破坏它的跳过。
    val currentOnSearch by rememberUpdatedState(onSearch)
    val keyboardAction = remember { KeyboardActionHandler { currentOnSearch() } }
    // 玻璃圆形外壳：QuickSearch 无 HazeState（独立 Activity），用纯色玻璃 + CircleShape。
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter)
            .padding(bottom = CardInnerSpacing)
            .clip(CircleShape)
            .background(overlayGlassColor())
            .height(ListRowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunoSearchField(
            query = value,
            // 字数上限在输入层截断（LunoSearchField 的 InputTransformation）：这里再判一次
            // 只会让字段显示与 query 分叉（粘贴超长文本）。
            onQueryChange = onValueChange,
            placeholder = "",
            focusRequester = focusRequester,
            // 开（默认）= Ascii：锁英文键盘换「回车即确认」；
            // 关 = Text：中文输入法可用，回车交给输入法、确认走右侧 Check。见设置「英文键盘」开关。
            keyboardOptions = KeyboardOptions(
                keyboardType = if (asciiEnter) KeyboardType.Ascii else KeyboardType.Text,
                imeAction = ImeAction.Search,
            ),
            onKeyboardAction = keyboardAction,
            maxLength = MAX_QUERY_CHARS,
            modifier = Modifier.fillMaxSize(),
            trailing = {
                if (value.isNotEmpty()) {
                    // 注意列表是反转的：firstOrNull 是视觉底部（离胶囊最近），与显示顺序相反。
                    LunoIconButton(
                        icon = Icons.Default.Check,
                        contentDescription = stringResource(hunoia.luno.design.R.string.confirm),
                        onClick = onConfirm,
                    )
                } else if (voiceAvailable) {
                    LunoIconButton(
                        icon = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.quick_search_voice),
                        onClick = {
                            voiceLauncher.launch(
                                Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                    )
                                    putExtra(
                                        android.speech.RecognizerIntent.EXTRA_PROMPT,
                                        value,
                                    )
                                },
                            )
                        },
                    )
                }
            },
        )
    }
}
