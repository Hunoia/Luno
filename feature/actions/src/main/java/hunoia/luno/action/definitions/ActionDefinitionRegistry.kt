package hunoia.luno.action.definitions

import hunoia.luno.core.extension.ActionDefinition

/**
 * 动作定义注册表：`typeId` 唯一，只做聚合与查找。
 *
 * 动作定义按功能分组自注册（见 `ActionGroups.kt`）；新增动作时改对应分组文件，
 * 不再修改中心定义表。
 */
object ActionDefinitionRegistry {

    private val definitions = LinkedHashMap<String, ActionDefinition>()

    private var snapshot: List<ActionDefinition>? = null

    fun register(definition: ActionDefinition) {
        require(definition.typeId.isNotBlank()) { "action typeId must not be blank" }
        require(!definitions.containsKey(definition.typeId)) {
            "duplicate action definition: ${definition.typeId}"
        }
        definitions[definition.typeId] = definition
        snapshot = null
    }

    fun registerAll(items: List<ActionDefinition>) = items.forEach(::register)

    /**
     * 替换一条已注册定义（同 typeId）。
     *
     * 只给「定义内容依赖运行期注册表」的动作用（当前只有 `internal.openPage`：
     * 变体来自 `PageCatalog`，页面可能在定义安装之后才灌入）。
     */
    fun replace(definition: ActionDefinition) {
        require(definitions.containsKey(definition.typeId)) {
            "replace requires an existing definition: ${definition.typeId}"
        }
        definitions[definition.typeId] = definition
        snapshot = null
    }

    fun all(): List<ActionDefinition> = snapshot ?: definitions.values.toList().also { snapshot = it }

    fun byTypeId(typeId: String): ActionDefinition? = definitions[typeId]
}
