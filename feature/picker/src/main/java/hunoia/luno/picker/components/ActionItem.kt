package hunoia.luno.picker
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.TextIcon
import hunoia.luno.ui.component.actions.actionIcon
import hunoia.luno.ui.component.row.LunoSelectableRow
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.LargeShape
@Composable
fun ActionItem(
    onSelect: (Boolean) -> Unit,
    selected: Boolean,
    action: StoredAction,
    actionLabel: String,
    modifier: Modifier = Modifier,
    shape: Shape = LargeShape,
    subtitle: String = "",
    trailing: (@Composable () -> Unit)? = null,
) {
    val icon = actionIcon(action)
    LunoSelectableRow(
        title = actionLabel,
        subtitle = subtitle,
        selected = selected,
        onSelectedChange = onSelect,
        modifier = modifier,
        icon = icon as? LunoIcon,
        textIcon = icon as? TextIcon,
        iconModel = icon?.takeIf { it !is LunoIcon && it !is ImageVector && it !is TextIcon },
        singleSelect = true,
        marquee = true,
        shape = shape,
        trailing = trailing,
    )
}
