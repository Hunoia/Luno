package hunoia.luno.ui.component.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import hunoia.luno.ui.theme.EmptyStatePaddingVertical
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.LoadingIndicatorSize

@Composable
fun LoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = EmptyStatePaddingVertical),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicatorContent(message)
    }
}

/**
 * 整页加载：占满可用内容区并居中。
 *
 * 页面层不要直接拿它手算顶栏 / 底栏让位，走 `LunoPageScope.pageLoading(...)`；
 * 只有自持 `LunoPageRaw` 的页面才直接组合本组件。
 */
@Composable
fun PageLoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicatorContent(message)
    }
}

@Composable
private fun LoadingIndicatorContent(message: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LunoLoadingIndicator(modifier = Modifier.size(LoadingIndicatorSize))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = ListSpacing),
        )
    }
}
