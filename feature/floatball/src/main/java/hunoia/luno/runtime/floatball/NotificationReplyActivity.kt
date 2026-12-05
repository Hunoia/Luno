package hunoia.luno.runtime.floatball

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import hunoia.luno.core.LOG_TAG
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.core.LunoLog as Log

/**
 * 通知「直接回复」的透明输入界面。
 *
 * 与 [NotificationOpenActivity] 同一套思路：动作的 `PendingIntent` 由后台 overlay 发起
 * 会被 Android 14+ 静默拦截，这里把「收集文本 + 发送」带到前台一次。输入完成才真正
 * 发送 `RemoteInput` 结果；取消则什么都不发，胶囊条目原样保留。
 */
class NotificationReplyActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pendingIntent = intent?.getParcelableExtra(EXTRA_PENDING_INTENT, PendingIntent::class.java)
        val remoteInputs = intent?.getParcelableArrayExtra(EXTRA_REMOTE_INPUTS)
            ?.filterIsInstance<RemoteInput>()
            .orEmpty()
        val receiver = intent?.getParcelableExtra(EXTRA_RESULT_RECEIVER, ResultReceiver::class.java)
        if (pendingIntent == null || remoteInputs.isEmpty()) {
            receiver?.send(RESULT_CANCELED, null)
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        setContent {
            SideGestureTheme {
                ReplyScrim(
                    onCancel = {
                        receiver?.send(RESULT_CANCELED, null)
                        finishWithNoAnimation()
                    },
                    onSend = { text ->
                        val ok = runCatching {
                            val results = Bundle().apply {
                                remoteInputs.forEach { putCharSequence(it.resultKey, text) }
                            }
                            val sendIntent = Intent().also {
                                RemoteInput.addResultsToIntent(remoteInputs.toTypedArray(), it, results)
                            }
                            pendingIntent.send(this@NotificationReplyActivity, 0, sendIntent)
                        }.isSuccess
                        Log.i(LOG_TAG, "NotificationReplyActivity send ok=$ok")
                        receiver?.send(if (ok) RESULT_OK else RESULT_CANCELED, null)
                        finishWithNoAnimation()
                    },
                )
            }
        }
    }

    private fun finishWithNoAnimation() {
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private const val EXTRA_PENDING_INTENT = "hunoia.luno.notification.extra.ACTION_PENDING_INTENT"
        private const val EXTRA_REMOTE_INPUTS = "hunoia.luno.notification.extra.REMOTE_INPUTS"
        private const val EXTRA_RESULT_RECEIVER = "hunoia.luno.notification.extra.REPLY_RESULT_RECEIVER"
        internal const val RESULT_OK = 1
        internal const val RESULT_CANCELED = 0

        /**
         * 起界面收集回复。返回 false = 界面起不来；true = 结果经 [onResult] 异步回来。
         */
        fun start(
            context: Context,
            pendingIntent: PendingIntent,
            remoteInputs: List<RemoteInput>,
            onResult: (Boolean) -> Unit,
        ): Boolean {
            if (remoteInputs.isEmpty()) return false
            val intent = Intent(context, NotificationReplyActivity::class.java).apply {
                putExtra(EXTRA_PENDING_INTENT, pendingIntent)
                putExtra(EXTRA_REMOTE_INPUTS, remoteInputs.toTypedArray())
                putExtra(
                    EXTRA_RESULT_RECEIVER,
                    ReplyResultReceiver(Handler(Looper.getMainLooper()), onResult),
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            return runCatching { context.startActivity(intent) }.isSuccess
        }
    }
}

@Composable
private fun ReplyScrim(onCancel: () -> Unit, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .imePadding(),
            shape = LargeShape,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.notification_reply_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                LunoDialogField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(min = 240.dp),
                    placeholder = stringResource(R.string.notification_reply_hint),
                    singleLine = false,
                    minLines = 1,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { if (text.isNotBlank()) onSend(text) },
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.notification_reply_cancel))
                    }
                    Button(
                        onClick = { if (text.isNotBlank()) onSend(text) },
                        enabled = text.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.notification_reply_send))
                    }
                }
            }
        }
    }
}

private class ReplyResultReceiver(
    handler: Handler,
    private val onResult: (Boolean) -> Unit,
) : ResultReceiver(handler) {
    override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
        onResult(resultCode == NotificationReplyActivity.RESULT_OK)
    }
}
