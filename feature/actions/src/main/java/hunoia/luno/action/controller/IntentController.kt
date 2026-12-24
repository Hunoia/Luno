package hunoia.luno.action.controller

import android.content.Context
import androidx.core.net.toUri
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.ActionFailure
import hunoia.luno.core.domain.ActionResult
import hunoia.luno.bridge.system.shareText as bridgeShareText
import hunoia.luno.core.LunoLog as Log

class IntentController(private val context: Context) {

    fun openAppDetails(packageName: String): ActionResult = try {
        val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:$packageName".toUri()
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        ActionResult.Success()
    } catch (e: Exception) {
        Log.e(LOG_TAG, "openAppDetails failed", e)
        ActionResult.Failed(ActionFailure.ExecutionFailed, e.message ?: e.javaClass.name)
    }

    fun shareText(text: String, mimeType: String = "text/plain"): ActionResult = if (bridgeShareText(context, text, mimeType = mimeType)) {
        ActionResult.Success()
    } else {
        ActionResult.Failed(ActionFailure.ExecutionFailed)
    }

    fun launchAssist(): ActionResult = try {
        val intent = android.content.Intent().apply {
            setAction(android.content.Intent.ACTION_ASSIST)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        ActionResult.Success()
    } catch (e: Exception) {
        Log.e(LOG_TAG, "launchAssist failed", e)
        ActionResult.Failed(ActionFailure.ExecutionFailed, e.message ?: e.javaClass.name)
    }
}
