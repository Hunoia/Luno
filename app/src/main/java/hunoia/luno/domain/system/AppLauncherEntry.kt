package hunoia.luno.domain.system

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import hunoia.luno.facade.LauncherEntryPort
import hunoia.luno.quickaccess.QuickSearchActivity
import hunoia.luno.ui.ActionDeepLinkActivity
import hunoia.luno.ui.MainActivity

/** `LauncherEntryPort` 的组装根实现：启动 Activity 归 `:app`。 */
object AppLauncherEntry : LauncherEntryPort {
    override fun homeIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override fun searchIntent(context: Context): Intent = Intent(context, QuickSearchActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override fun actionDeepLinkIntent(
        context: Context,
        deepLinkUri: String,
    ): Intent = Intent(context, ActionDeepLinkActivity::class.java).setData(deepLinkUri.toUri())
}
