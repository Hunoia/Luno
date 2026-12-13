package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.action.model.actions.enumValueOr
import hunoia.luno.action.model.actions.icon
import hunoia.luno.action.model.actions.label
import hunoia.luno.core.domain.AudioStream
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.domain.QuickToggleKind
import hunoia.luno.core.domain.SettingsPage
import hunoia.luno.core.domain.VolumeDirection
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.core.extension.ActionGroupSpec
import hunoia.luno.core.extension.ActionVariant
import hunoia.luno.ui.icon.LunoIcons

/** 系统能力类动作。 */
internal object SystemActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        // 参数改在动作选择页行尾设置弹窗里配（openSettings 页面已改成变体，搜索按变体展开）。
        ActionDefinition(
            "system.openSettings",
            "打开设置页",
            ActionCategory.SYSTEM,
            Capability.None,
            iconId = LunoIcons.Settings.id,
            variants = buildList {
                // 缺省页（主设置）放第一位：未配置的动作显示与执行的必须是同一个页面。
                val ordered = listOf(SettingsPage.DEFAULT) +
                    SettingsPage.entries.filter { it != SettingsPage.DEFAULT }
                ordered.forEach { page ->
                    add(
                        ActionVariant(
                            key = page.name,
                            label = page.label,
                            params = mapOf("page" to page.name),
                            group = ActionGroupSpec.OpenSettings,
                        ),
                    )
                }
            },
        ),
        ActionDefinition(
            "system.volume",
            "音量控制",
            ActionCategory.MEDIA,
            Capability.None,
            iconId = LunoIcons.VolumeUp.id,
            variants = volumeVariants(),
        ),
        // 剪贴板/媒体控制拆成无参数动作；密码长度用动作设置里的密码生成配置。
        ActionDefinition(
            "system.clipboardRandomName",
            "随机名称",
            ActionCategory.TEXT,
            Capability.None,
            iconId = LunoIcons.ContentCopy.id,
        ),
        ActionDefinition(
            "system.speechRecognize",
            "语音识别",
            ActionCategory.RECOGNITION,
            Capability.None,
            iconId = LunoIcons.Mic.id,
        ),
        ActionDefinition(
            "system.mediaPlayPause",
            "播放/暂停",
            ActionCategory.MEDIA,
            Capability.None,
            iconId = LunoIcons.PlayArrow.id,
            group = ActionGroupSpec.MediaControl,
        ),
        ActionDefinition(
            "system.mediaNext",
            "下一首",
            ActionCategory.MEDIA,
            Capability.None,
            iconId = LunoIcons.SkipNext.id,
            group = ActionGroupSpec.MediaControl,
        ),
        ActionDefinition(
            "system.mediaPrevious",
            "上一首",
            ActionCategory.MEDIA,
            Capability.None,
            iconId = LunoIcons.SkipPrevious.id,
            group = ActionGroupSpec.MediaControl,
        ),
        ActionDefinition(
            "system.mediaMute",
            "静音",
            ActionCategory.MEDIA,
            Capability.None,
            iconId = LunoIcons.VolumeOff.id,
            group = ActionGroupSpec.MediaControl,
        ),
        ActionDefinition(
            "system.flashlight",
            "手电筒",
            ActionCategory.SYSTEM,
            Capability.None,
            iconId = LunoIcons.FlashlightOn.id,
        ),
        // 一个动作 + 一组变体：勿扰/蓝牙/Wi-Fi 等合并成「快捷开关」，具体切哪个在
        // 动作选择页行尾设置里选，搜索结果按变体展开成独立条目。
        ActionDefinition(
            "system.toggle",
            "快捷开关",
            ActionCategory.SYSTEM,
            Capability.None,
            iconId = LunoIcons.Tune.id,
            variants = buildList {
                // 缺省变体（勿扰）放第一位：未配置的动作显示与执行的必须是同一个开关。
                val ordered = listOf(QuickToggleKind.DEFAULT) +
                    QuickToggleKind.entries.filter { it != QuickToggleKind.DEFAULT }
                ordered.forEach { kind ->
                    add(
                        ActionVariant(
                            key = kind.name,
                            label = kind.label,
                            params = mapOf("kind" to kind.name),
                            iconId = kind.icon.id,
                            group = ActionGroupSpec.QuickToggle,
                        ),
                    )
                }
            },
        ),
    )

    /** 音量控制：6 种音频流 × 增大/减小，拆成两个可展开组。 */
    private fun volumeVariants(): List<ActionVariant> {
        val streams = listOf(
            AudioStream.MUSIC to "媒体",
            AudioStream.RING to "铃声",
            AudioStream.NOTIFICATION to "通知",
            AudioStream.ALARM to "闹钟",
            AudioStream.VOICE to "通话",
            AudioStream.SYSTEM to "系统",
        )
        return buildList {
            streams.forEach { (stream, label) ->
                add(
                    ActionVariant(
                        key = "UP_${stream.name}",
                        label = label,
                        params = mapOf("direction" to "UP", "stream" to stream.name),
                        group = ActionGroupSpec.VolumeUp,
                        searchLabel = "${label}音量增加",
                    ),
                )
            }
            streams.forEach { (stream, label) ->
                add(
                    ActionVariant(
                        key = "DOWN_${stream.name}",
                        label = label,
                        params = mapOf("direction" to "DOWN", "stream" to stream.name),
                        group = ActionGroupSpec.VolumeDown,
                        searchLabel = "${label}音量减小",
                    ),
                )
            }
        }
    }

    override fun installDecoders() {
        ActionMappingRegistry.register("system.openSettings") { p ->
            Action.OpenSettings(p.enumValueOr("page", SettingsPage.DEFAULT))
        }
        ActionMappingRegistry.register("system.volume") { p ->
            Action.Volume(
                p.enumValueOr("stream", AudioStream.MUSIC),
                p.enumValueOr("direction", VolumeDirection.UP),
            )
        }
        ActionMappingRegistry.register("system.clipboardRandomName") { Action.ClipboardRandomName }
        ActionMappingRegistry.register("system.speechRecognize") { Action.SpeechRecognize }
        ActionMappingRegistry.register("system.mediaPlayPause") { Action.MediaPlayPause }
        ActionMappingRegistry.register("system.mediaNext") { Action.MediaNext }
        ActionMappingRegistry.register("system.mediaPrevious") { Action.MediaPrevious }
        ActionMappingRegistry.register("system.mediaMute") { Action.MediaMute }
        ActionMappingRegistry.register("system.flashlight") { Action.Flashlight }
        ActionMappingRegistry.register("system.toggle") { p ->
            Action.QuickToggle(p.enumValueOr("kind", QuickToggleKind.DEFAULT))
        }
    }
}
