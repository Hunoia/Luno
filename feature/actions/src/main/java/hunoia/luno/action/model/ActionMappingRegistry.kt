package hunoia.luno.action.model.actions

import hunoia.luno.action.model.Action
import hunoia.luno.core.extension.ActionDecoder
import kotlinx.serialization.json.JsonObject

/**
 * 动作映射注册表：`typeId` 唯一，只做聚合与查找。
 *
 * 这是 Action 扩展点「注册化」的落点：新增动作在功能模块里登记一条 [ActionDecoder]，
 * 不再修改 [ActionMapper] 的中心 `when`。重复注册在启动期直接失败。
 */
object ActionMappingRegistry {

    private val decoders = LinkedHashMap<String, ActionDecoder>()

    fun register(typeId: String, decoder: ActionDecoder) {
        require(typeId.isNotBlank()) { "action typeId must not be blank" }
        require(!decoders.containsKey(typeId)) { "duplicate action decoder: $typeId" }
        decoders[typeId] = decoder
    }

    fun decode(typeId: String, params: JsonObject): Action = decoders[typeId]?.decode(params) ?: throw UnknownActionTypeException(typeId)

    fun contains(typeId: String): Boolean = decoders.containsKey(typeId)
}
