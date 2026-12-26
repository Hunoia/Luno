package hunoia.luno.config.model.notification

import hunoia.luno.config.model.recognition.RecognitionMatch
import hunoia.luno.config.model.recognition.RecognitionNotifySpec
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.recognition.RecognitionRule
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.config.model.recognition.RecognitionSource
import hunoia.luno.config.model.recognition.referencedNotifyPresetIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 通用通知设置：预设库 + 全局 / 类型引用（`NotificationKind` 加类型时回归这里）。 */
class NotificationDisplaySettingsTest {
    private fun settings(
        presets: List<NotificationPreset> = listOf(NotificationPreset("default", "默认")),
        global: String = "default",
        kinds: Map<NotificationKind, String> = emptyMap(),
    ) = NotificationDisplaySettings(
        presets = presets,
        globalPresetId = global,
        kindPresetIds = kinds,
    )

    private fun islandPreset(id: String) = NotificationPreset(
        id = id,
        name = id,
        style = NotificationStyle(mode = NotificationMode.ISLAND),
    )

    @Test
    fun `缺省只有默认预设与提示预设且全部标准`() {
        val settings = NotificationDisplaySettings()
        assertEquals(2, settings.presets.size)
        assertEquals(NotificationDisplaySettings.DEFAULT_PRESET_ID, settings.presets.first().id)
        assertEquals(NotificationMode.STANDARD, settings.globalPresetId.let { settings.effectivePreset(it).style.mode })
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.REMINDER).mode)
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.SYSTEM).mode)
        // 动作执行提示缺引用时回退「提示」预设（Toast 模式），不是全局预设。
        assertEquals(NotificationMode.TOAST, settings.styleFor(NotificationKind.PROMPT).mode)
    }

    @Test
    fun `全局预设决定未指定类型的通知`() {
        val settings = settings(presets = listOf(islandPreset("a")), global = "a")
        assertEquals(NotificationMode.ISLAND, settings.styleFor(NotificationKind.REMINDER).mode)
        assertEquals(NotificationMode.ISLAND, settings.styleFor(NotificationKind.SYSTEM).mode)
    }

    @Test
    fun `类型引用优先于全局且可撤销`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("quiet", "安静", NotificationStyle(mode = NotificationMode.LIVE)),
            ),
            kinds = mapOf(NotificationKind.SYSTEM to "quiet"),
        )
        assertEquals(NotificationMode.LIVE, settings.styleFor(NotificationKind.SYSTEM).mode)
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.REMINDER).mode)
        // null = 跟随全局（删除该类型的引用）。
        assertEquals(null, settings.assignPreset(NotificationKind.SYSTEM, null).kindPresetIds[NotificationKind.SYSTEM])
    }

    @Test
    fun `调用方预设覆盖优先，缺失回退类型而不是默认`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("kind", "类型", NotificationStyle(mode = NotificationMode.LIVE)),
                NotificationPreset("rule", "规则", NotificationStyle(mode = NotificationMode.ISLAND)),
            ),
            kinds = mapOf(NotificationKind.RECOGNITION to "kind"),
        )
        assertEquals(NotificationMode.ISLAND, settings.styleFor(NotificationKind.RECOGNITION, "rule").mode)
        // 规则引用的预设被删：回退识别类型的预设，不跳 default。
        assertEquals(NotificationMode.LIVE, settings.styleFor(NotificationKind.RECOGNITION, "gone").mode)
        assertEquals(NotificationMode.LIVE, settings.styleFor(NotificationKind.RECOGNITION, null).mode)
        // 识别类型没单独设引用时，回退全局。
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.REMINDER, "gone").mode)
        assertEquals("kind", settings.presetFor(NotificationKind.RECOGNITION).id)
    }

    @Test
    fun `引用关系按预设反查类型`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("a", "A"),
                NotificationPreset("b", "B"),
            ),
            global = "a",
            kinds = mapOf(NotificationKind.SYSTEM to "b", NotificationKind.PROMPT to "a"),
        )
        // 「全局或显式引用 == a」的所有类型：SYSTEM 单独指向 b，其余（含显式指回 a 的 PROMPT）都算 a。
        assertEquals(NotificationKind.entries.toSet() - NotificationKind.SYSTEM, settings.kindsReferencing("a"))
        assertEquals(setOf(NotificationKind.SYSTEM), settings.kindsReferencing("b"))
        assertEquals(emptySet<NotificationKind>(), settings.kindsReferencing("unused"))
    }

    @Test
    fun `有文案模板时规则页需要提示覆盖`() {
        assertFalse(NotificationStyle().hasContentTemplates)
        assertTrue(NotificationStyle(shade = NotificationShadeStyle(titleTemplate = "提醒")).hasContentTemplates)
        assertTrue(
            NotificationStyle(
                island = NotificationIslandStyle(card = IslandCard(titleTemplate = "{value}")),
            ).hasContentTemplates,
        )
    }

    @Test
    fun `引用已删除的预设回退默认而不是崩`() {
        val settings = settings(kinds = mapOf(NotificationKind.SYSTEM to "gone"))
        assertEquals(NotificationDisplaySettings.DEFAULT_PRESET_ID, settings.effectivePreset("gone").id)
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.SYSTEM).mode)
    }

    @Test
    fun `删除预设时引用回退默认`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("gone", "将被删", NotificationStyle(mode = NotificationMode.ISLAND)),
            ),
            global = "gone",
            kinds = mapOf(NotificationKind.REMINDER to "gone", NotificationKind.PROMPT to "gone"),
        ).deletePreset("gone")
        assertEquals(NotificationDisplaySettings.DEFAULT_PRESET_ID, settings.globalPresetId)
        assertEquals(NotificationDisplaySettings.DEFAULT_PRESET_ID, settings.kindPresetIds[NotificationKind.REMINDER])
        // PROMPT 被删引用时清键，读时回退「提示」预设（Toast），不落回默认预设。
        assertNull(settings.kindPresetIds[NotificationKind.PROMPT])
        assertEquals(NotificationMode.TOAST, settings.styleFor(NotificationKind.PROMPT).mode)
        // 删掉的预设不会在读时被补回来（1.7 起不做旧配置兼容）。
        assertEquals(1, settings.presets.size)
    }

    @Test
    fun `默认类型引用为空且 PROMPT 缺键回退提示预设`() {
        val settings = NotificationDisplaySettings()
        assertTrue(settings.kindPresetIds.isEmpty())
        assertEquals(NotificationDisplaySettings.PROMPT_PRESET_ID, settings.presetFor(NotificationKind.PROMPT).id)
        assertEquals(
            setOf(NotificationKind.REMINDER, NotificationKind.SYSTEM, NotificationKind.RECOGNITION),
            settings.kindsReferencing(NotificationDisplaySettings.DEFAULT_PRESET_ID),
        )
        assertEquals(
            setOf(NotificationKind.PROMPT),
            settings.kindsReferencing(NotificationDisplaySettings.PROMPT_PRESET_ID),
        )
        assertTrue(settings.overriddenKinds().isEmpty())
    }

    @Test
    fun `PROMPT 隐式回退提示预设也参与预热和引用反查`() {
        val settings = NotificationDisplaySettings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset(
                    NotificationDisplaySettings.PROMPT_PRESET_ID,
                    "提示",
                    NotificationStyle(mode = NotificationMode.ISLAND),
                ),
            ),
        )
        assertTrue(settings.usesIsland())
        assertEquals(
            setOf(NotificationKind.PROMPT),
            settings.kindsReferencing(NotificationDisplaySettings.PROMPT_PRESET_ID),
        )
    }

    @Test
    fun `显式覆盖计数排除 PROMPT 默认提示预设`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("quiet", "安静", NotificationStyle(mode = NotificationMode.LIVE)),
            ),
            kinds = mapOf(
                NotificationKind.PROMPT to NotificationDisplaySettings.PROMPT_PRESET_ID,
                NotificationKind.SYSTEM to "quiet",
            ),
        )
        assertEquals(setOf(NotificationKind.SYSTEM), settings.overriddenKinds())
    }

    @Test
    fun `默认预设不可删除`() {
        val settings = NotificationDisplaySettings()
        assertEquals(settings, settings.deletePreset(NotificationDisplaySettings.DEFAULT_PRESET_ID))
    }

    @Test
    fun `新增改名与改样式都只落在目标预设`() {
        val base = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("a", "A"),
            ),
        )
        val withNew = base.addPreset(NotificationPreset("b", "B"))
        assertEquals(3, withNew.presets.size)
        val renamed = withNew.renamePreset("b", "B2")
        assertEquals("B2", renamed.preset("b")?.name)
        assertEquals("A", renamed.preset("a")?.name)
        // 空名保留原名（输入中间态不落库）。
        assertEquals("B2", renamed.renamePreset("b", "  ").preset("b")?.name)
        val edited = renamed.updatePresetStyle("a") { it.copy(mode = NotificationMode.ISLAND) }
        assertEquals(NotificationMode.ISLAND, edited.preset("a")?.style?.mode)
        assertEquals(NotificationMode.STANDARD, edited.preset("b")?.style?.mode)
    }

    @Test
    fun `默认重要级在类型上：提醒类高、系统事件普通`() {
        assertEquals(NotificationChannelImportance.HIGH, NotificationKind.REMINDER.defaultImportance)
        assertEquals(NotificationChannelImportance.HIGH, NotificationKind.RECOGNITION.defaultImportance)
        assertEquals(NotificationChannelImportance.HIGH, NotificationKind.PROMPT.defaultImportance)
        assertEquals(NotificationChannelImportance.DEFAULT, NotificationKind.SYSTEM.defaultImportance)
    }

    @Test
    fun `旧配置没有提示预设时按提示预设兜底但不写回`() {
        val legacy = NotificationDisplaySettings(presets = listOf(NotificationPreset("default", "默认")))
        // 读时回退到 PROMPT_PRESET；1.7 起不再把缺的预设补回配置。
        assertEquals(NotificationMode.TOAST, legacy.styleFor(NotificationKind.PROMPT).mode)
        assertEquals(1, legacy.presets.size)
    }

    @Test
    fun `岛默认值：不展开、停留 5 秒、保留通知栏、不带外发光与拖拽`() {
        val style = NotificationStyle()
        val island = style.island
        assertEquals(false, island.autoExpand)
        assertEquals(NotificationIslandStyle.DEFAULT_EXPAND_SECONDS, island.expandSeconds)
        assertEquals(true, island.keepShadeNotification)
        assertEquals(false, island.outerGlow)
        assertEquals(false, island.dragShare)
        assertEquals(0, style.timeoutSeconds)
        assertEquals(false, island.filterWhenNoPermission)
        assertEquals(NotificationIslandStyle.DEFAULT_ISLAND_PRIORITY, island.islandPriority)
        assertEquals(IslandReopenMode.CLOSE, island.reopen)
        assertEquals(true, island.tickerIcon)
        assertEquals(true, island.aodIcon)
        assertEquals(IslandProgressPlacement.TOP_LEVEL, island.progress.placement)
        assertEquals(null, style.backgroundColor)
        assertEquals(false, style.shade.colorized)
        assertEquals(null, style.shade.number)
        assertEquals(false, style.shade.localOnly)
        assertEquals(null, style.shade.badgeIcon)
    }

    @Test
    fun `岛卡片与进度默认等于现状`() {
        val island = NotificationStyle().island
        assertEquals(IslandLayout.DEFAULT, island.layout)
        assertEquals(IslandLayoutSlot.ICON, island.layout.left.slot)
        assertEquals(IslandLayoutSlot.TEXT, island.layout.right.slot)
        assertEquals("{title}", island.layout.left.titleTemplate)
        assertEquals("{capsule}", island.layout.right.titleTemplate)
        assertEquals("", island.layout.right.subtitleTemplate)
        assertEquals("", island.layout.left.frontTitleTemplate)
        assertEquals("", island.layout.right.frontTitleTemplate)
        assertEquals(IslandCard.DEFAULT, island.card)
        assertEquals(IslandCardIcon.LEFT, island.card.icon)
        assertEquals("{title}", island.card.titleTemplate)
        assertEquals("{body}", island.card.subtitleTemplate)
        assertEquals(false, island.card.divider)
        assertEquals("", island.card.hintTemplate)
        assertEquals(IslandProgressMode.FOLLOW, island.progress.mode)
        assertEquals("{percent}%", island.progress.textTitleTemplate)
        assertEquals("{title}", NotificationStyle().shade.titleTemplate)
        assertEquals("{body}", NotificationStyle().shade.textTemplate)
        assertEquals("{body}", NotificationStyle().toastTextTemplate)
    }

    @Test
    fun `收起态与展开态版式互不覆盖`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset(
                    "default",
                    "默认",
                    NotificationStyle(
                        island = NotificationIslandStyle(
                            layout = IslandLayout(
                                left = IslandLayoutSide(
                                    slot = IslandLayoutSlot.ICON_TEXT,
                                    titleTemplate = "{name}",
                                ),
                                right = IslandLayoutSide(
                                    slot = IslandLayoutSlot.NONE,
                                    subtitleTemplate = "{body}",
                                ),
                            ),
                            card = IslandCard(icon = IslandCardIcon.RIGHT),
                        ),
                    ),
                ),
            ),
        )
        val island = settings.styleFor(NotificationKind.REMINDER).island
        assertEquals(IslandLayoutSlot.ICON_TEXT, island.layout.left.slot)
        assertEquals("{name}", island.layout.left.titleTemplate)
        assertEquals(IslandLayoutSlot.NONE, island.layout.right.slot)
        assertEquals("{body}", island.layout.right.subtitleTemplate)
        assertEquals(IslandCardIcon.RIGHT, island.card.icon)
    }

    @Test
    fun `预设里的岛排版整块生效`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset(
                    "default",
                    "默认",
                    NotificationStyle(
                        island = NotificationIslandStyle(
                            card = IslandCard(icon = IslandCardIcon.RIGHT, hintTemplate = "点击结束"),
                            progress = IslandProgressStyle(mode = IslandProgressMode.FIXED, fixedPercent = 75),
                        ),
                    ),
                ),
            ),
        )
        val island = settings.styleFor(NotificationKind.REMINDER).island
        assertEquals(IslandCardIcon.RIGHT, island.card.icon)
        assertEquals("点击结束", island.card.hintTemplate)
        assertEquals(IslandProgressMode.FIXED, island.progress.mode)
        assertEquals(75, island.progress.fixedPercent)
    }

    @Test
    fun `档位都包含默认值`() {
        assertTrue(NotificationIslandStyle.EXPAND_SECONDS_OPTIONS.contains(NotificationIslandStyle.DEFAULT_EXPAND_SECONDS))
        assertTrue(NotificationIslandStyle.DISCONNECT_MS_OPTIONS.contains(NotificationIslandStyle.DEFAULT_DISCONNECT_MS))
        assertTrue(NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.contains(NotificationStyle.DEFAULT_CAPSULE_MAX_CHARS))
        assertTrue(NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.contains(null))
        assertTrue(NotificationStyle.TIMEOUT_SECONDS_OPTIONS.contains(NotificationStyle().timeoutSeconds))
        assertTrue(IslandProgressStyle.FIXED_PERCENT_OPTIONS.contains(IslandProgressStyle().fixedPercent))
        assertTrue(
            NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS
                .contains(NotificationStyle.DEFAULT_PROGRESS_DISMISS_SECONDS),
        )
        assertTrue(IslandLayout.LEFT_SLOT_OPTIONS.contains(IslandLayout.DEFAULT.left.slot))
        assertTrue(IslandLayout.RIGHT_SLOT_OPTIONS.contains(IslandLayout.DEFAULT.right.slot))
        assertEquals("{title}", IslandLayout.DEFAULT.left.titleTemplate)
        assertEquals("{capsule}", IslandLayout.DEFAULT.right.titleTemplate)
        assertTrue(IslandLogoAnim.FRAMES_OPTIONS.contains(IslandLogoAnim().frames))
        assertTrue(NotificationIslandStyle.ISLAND_PRIORITY_OPTIONS.contains(NotificationIslandStyle.DEFAULT_ISLAND_PRIORITY))
        assertTrue(NotificationShadeStyle.NUMBER_OPTIONS.contains(NotificationShadeStyle().number))
        assertTrue(NotificationBadgeIconStyle.entries.isNotEmpty())
        assertTrue(IslandProgressPlacement.entries.isNotEmpty())
    }

    @Test
    fun `进度移除延时按预设独立生效`() {
        val settings = settings(
            presets = listOf(
                NotificationPreset("default", "默认"),
                NotificationPreset("quick", "快收", NotificationStyle(progressDismissSeconds = 10)),
            ),
            kinds = mapOf(NotificationKind.REMINDER to "quick"),
        )
        assertEquals(10, settings.styleFor(NotificationKind.REMINDER).progressDismissSeconds)
        // 未单独引用的类型走全局默认预设，保持默认 30。
        assertEquals(30, settings.styleFor(NotificationKind.SYSTEM).progressDismissSeconds)
        assertEquals(30, NotificationStyle().progressDismissSeconds)
    }

    @Test
    fun `胶囊长度默认按类型：动作执行提示 20、其他 8、显式值覆盖`() {
        assertEquals(20, NotificationKind.PROMPT.defaultCapsuleMaxChars)
        assertEquals(8, NotificationKind.REMINDER.defaultCapsuleMaxChars)
        assertNull(NotificationStyle().capsuleMaxChars)
        assertEquals(12, NotificationStyle(capsuleMaxChars = 12).capsuleMaxChars)
    }

    @Test
    fun `动作执行提示类型默认通道静音且高重要级`() {
        assertEquals(NotificationChannelImportance.HIGH, NotificationKind.PROMPT.defaultImportance)
        assertFalse(NotificationKind.PROMPT.defaultSound)
        assertFalse(NotificationKind.PROMPT.defaultVibration)
        assertTrue(NotificationKind.REMINDER.defaultSound)
        assertTrue(NotificationKind.REMINDER.defaultVibration)
    }

    @Test
    fun `模式决定胶囊与岛设置是否生效`() {
        assertFalse(NotificationStyle(mode = NotificationMode.STANDARD).usesCapsule)
        assertFalse(NotificationStyle(mode = NotificationMode.STANDARD).usesIsland)
        assertTrue(NotificationStyle(mode = NotificationMode.LIVE).usesCapsule)
        assertFalse(NotificationStyle(mode = NotificationMode.LIVE).usesIsland)
        assertTrue(NotificationStyle(mode = NotificationMode.ISLAND).usesCapsule)
        assertTrue(NotificationStyle(mode = NotificationMode.ISLAND).usesIsland)
        // Toast 模式不吃胶囊 / 岛设置；超时走 toastSeconds。
        assertFalse(NotificationStyle(mode = NotificationMode.TOAST).usesCapsule)
        assertFalse(NotificationStyle(mode = NotificationMode.TOAST).usesIsland)
        assertTrue(NotificationStyle(mode = NotificationMode.TOAST).usesToast)
    }

    @Test
    fun `聚合默认 3 条起且档位含默认`() {
        assertEquals(3, NotificationAggregationStyle().from)
        assertTrue(NotificationAggregationStyle.FROM_OPTIONS.contains(NotificationAggregationStyle().from))
        assertTrue(NotificationStyle.TOAST_SECONDS_OPTIONS.contains(NotificationStyle.DEFAULT_TOAST_SECONDS))
    }

    @Test
    fun `强调色默认跟随调用方`() {
        assertNull(NotificationStyle().accentColor)
    }

    @Test
    fun `另存为副本复制完整样式且不改已有引用`() {
        val source = NotificationStyle(
            mode = NotificationMode.ISLAND,
            accentColor = 0xFFFF8A00.toInt(),
            capsuleMaxChars = 6,
        )
        val settings = settings(
            presets = listOf(NotificationPreset("default", "默认", source)),
            global = "default",
        )
        val copied = settings.duplicatePreset("default", "copy", "默认 副本")
        val preset = copied.preset("copy")!!
        assertEquals("默认 副本", preset.name)
        assertEquals(source, preset.style)
        assertEquals("default", copied.globalPresetId)
    }

    @Test
    fun `用到岛时才需要鉴权预热`() {
        assertFalse(NotificationDisplaySettings().usesIsland())
        assertTrue(settings(presets = listOf(islandPreset("island")), global = "island").usesIsland())
        assertTrue(
            settings(
                presets = listOf(NotificationPreset("default", "默认"), islandPreset("island")),
                kinds = mapOf(NotificationKind.SYSTEM to "island"),
            ).usesIsland(),
        )
        assertTrue(
            settings(
                presets = listOf(NotificationPreset("default", "默认"), islandPreset("island")),
                kinds = mapOf(NotificationKind.PROMPT to "island"),
            ).usesIsland(),
        )
        // 识别规则单独引用的岛预设不在全局 / 类型引用里，也要算进预热。
        assertTrue(
            settings(
                presets = listOf(NotificationPreset("default", "默认"), islandPreset("rule-island")),
            ).usesIsland(listOf("rule-island")),
        )
    }

    @Test
    fun `识别规则引用的预设进入预热检查`() {
        val rule = RecognitionRule(
            id = "r",
            name = "规则",
            sources = setOf(RecognitionSource.Clipboard),
            match = RecognitionMatch.Text("x"),
            output = RecognitionOutput.Notify(RecognitionNotifySpec(presetId = "island")),
        )
        val settings = settings(
            presets = listOf(NotificationPreset("default", "默认"), islandPreset("island")),
        )
        val rulePresetIds = RecognitionSettings(rules = listOf(rule)).referencedNotifyPresetIds()
        assertEquals(setOf("island"), rulePresetIds)
        assertTrue(settings.usesIsland(rulePresetIds))
    }

    @Test
    fun `预设引用为空时按默认`() {
        val settings = NotificationDisplaySettings(presets = emptyList())
        assertNull(settings.preset("nope"))
        assertEquals(NotificationDisplaySettings.DEFAULT_PRESET_ID, settings.effectivePreset("nope").id)
    }
}
