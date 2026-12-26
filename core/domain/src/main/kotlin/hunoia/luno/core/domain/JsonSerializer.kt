package hunoia.luno.core.domain

import androidx.annotation.Keep
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.serializer

/**
 * 全局 JSON 编解码：契约层与数据层共用同一套 Json 配置。
 * 放在 domain 而不是 core.common，避免 domain 的扩展函数反向依赖 Android 基础库。
 */
@Keep
object JsonSerializer {
    val globalJson =
        Json {
            // 多出的字段直接丢弃（旧版本写入、新版本不认识的键）。
            //
            // 刻意**不**设 `coerceInputValues`：那会把「非法 / 未知枚举值」也静默换成默认值，
            // 连真正写坏的数据都一起放过。解析失败时的兜底由 [decodeWithSalvage] 显式处理：
            // 只把真正解析失败的字段回默认，其它字段保留；最终仍无法还原才整域回默认。
            ignoreUnknownKeys = true
        }

    /**
     * 字段级容错解码结果。
     *
     * [droppedPaths] 为空 = 原始 JSON 一次严格解码成功；非空 = 走 salvage，列出了被丢弃并回落
     * 默认值的字段 / 列表元素路径。[sanitizedJson] 是清理后的 JSON（仅 salvage 时有值）。
     */
    data class SalvagedDecode<T>(
        val value: T,
        val droppedPaths: List<String>,
        val sanitizedJson: String?,
    )

    inline fun <reified T> encodeToString(value: T): String = globalJson.encodeToString(value)

    /**
     * 严格解码。失败时抛出，由调用方决定是否回默认值。
     */
    inline fun <reified T> decodeFromString(string: String): T = globalJson.decodeFromString(string)

    /**
     * 带字段级 salvage 的解码：
     *
     * 1. 快路径：按当前 schema 严格解码，成功直接返回；
     * 2. 失败才按 descriptor 递归清理坏字段（对象字段 / 列表元素 / Map 条目），
     *    用清理后的 JSON 再严格解码一次；缺失字段走默认值；
     * 3. 清理后仍无法解码则抛原始异常，由调用方整域回默认。
     *
     * 不做旧键别名 / 旧格式转换：旧形状的字段因为类型不匹配会被丢弃回默认，不会转成新形状。
     */
    inline fun <reified T> decodeWithSalvage(string: String): SalvagedDecode<T> = decodeWithSalvage(string, serializer<T>())

    @OptIn(ExperimentalSerializationApi::class)
    fun <T> decodeWithSalvage(string: String, serializer: KSerializer<T>): SalvagedDecode<T> {
        try {
            return SalvagedDecode(globalJson.decodeFromString(serializer, string), emptyList(), null)
        } catch (original: Exception) {
            val root = runCatching { globalJson.parseToJsonElement(string) }.getOrElse { throw original }
            val pruned = runCatching { prune(serializer.descriptor, root, "$") }.getOrNull() ?: throw original
            val sanitized = pruned.element.toString()
            val value =
                runCatching { globalJson.decodeFromString(serializer, sanitized) }
                    .getOrElse { throw original }
            return SalvagedDecode(value, pruned.droppedPaths, sanitized)
        }
    }

    private data class Pruned(
        val element: JsonElement,
        val droppedPaths: List<String>,
    )

    private fun prune(
        descriptor: SerialDescriptor,
        element: JsonElement,
        path: String,
    ): Pruned? {
        if (element is JsonNull) {
            return if (descriptor.isNullable) Pruned(element, emptyList()) else null
        }
        return when (descriptor.kind) {
            StructureKind.CLASS, StructureKind.OBJECT -> pruneObject(descriptor, element, path)

            StructureKind.LIST -> pruneList(descriptor, element, path)

            StructureKind.MAP -> pruneMap(descriptor, element, path)

            SerialKind.ENUM -> if (matchesEnum(descriptor, element)) Pruned(element, emptyList()) else null

            PrimitiveKind.STRING,
            PrimitiveKind.BOOLEAN,
            PrimitiveKind.BYTE,
            PrimitiveKind.SHORT,
            PrimitiveKind.INT,
            PrimitiveKind.LONG,
            PrimitiveKind.FLOAT,
            PrimitiveKind.DOUBLE,
            PrimitiveKind.CHAR,
            -> if (matchesPrimitive(descriptor.kind, element)) Pruned(element, emptyList()) else null

            // 上下文 / 多态等自定义描述符不做猜测，原样保留，最终严格解码失败时整域回默认。
            else -> Pruned(element, emptyList())
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun pruneObject(
        descriptor: SerialDescriptor,
        element: JsonElement,
        path: String,
    ): Pruned? {
        val obj = element as? JsonObject ?: return null
        val kept = LinkedHashMap<String, JsonElement>()
        val dropped = mutableListOf<String>()
        for ((key, value) in obj) {
            val index = descriptor.getElementIndex(key)
            if (index !in 0 until descriptor.elementsCount) continue // 未知旧键：按 ignoreUnknownKeys 丢弃
            val child = prune(descriptor.getElementDescriptor(index), value, "$path.$key")
            if (child == null) {
                if (!descriptor.isElementOptional(index)) return null
                dropped += "$path.$key"
            } else {
                kept[key] = child.element
                dropped += child.droppedPaths
            }
        }
        return Pruned(JsonObject(kept), dropped)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun pruneList(
        descriptor: SerialDescriptor,
        element: JsonElement,
        path: String,
    ): Pruned? {
        val array = element as? JsonArray ?: return null
        val elementDescriptor = descriptor.getElementDescriptor(0)
        val kept = ArrayList<JsonElement>(array.size)
        val dropped = mutableListOf<String>()
        array.forEachIndexed { index, value ->
            val child = prune(elementDescriptor, value, "$path[$index]")
            if (child == null) {
                dropped += "$path[$index]"
            } else {
                kept += child.element
                dropped += child.droppedPaths
            }
        }
        return Pruned(JsonArray(kept), dropped)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun pruneMap(
        descriptor: SerialDescriptor,
        element: JsonElement,
        path: String,
    ): Pruned? {
        val obj = element as? JsonObject ?: return null
        val keyDescriptor = descriptor.getElementDescriptor(0)
        val valueDescriptor = descriptor.getElementDescriptor(1)
        val kept = LinkedHashMap<String, JsonElement>()
        val dropped = mutableListOf<String>()
        for ((key, value) in obj) {
            if (!matchesMapKey(keyDescriptor, key)) {
                dropped += "$path.$key"
                continue
            }
            val child = prune(valueDescriptor, value, "$path.$key")
            if (child == null) {
                dropped += "$path.$key"
            } else {
                kept[key] = child.element
                dropped += child.droppedPaths
            }
        }
        return Pruned(JsonObject(kept), dropped)
    }

    private fun matchesMapKey(descriptor: SerialDescriptor, key: String): Boolean = if (descriptor.kind == SerialKind.ENUM) {
        (0 until descriptor.elementsCount).any { descriptor.getElementName(it) == key }
    } else {
        true
    }

    private fun matchesEnum(descriptor: SerialDescriptor, element: JsonElement): Boolean {
        val primitive = element as? JsonPrimitive ?: return false
        if (!primitive.isString) return false
        return (0 until descriptor.elementsCount).any { descriptor.getElementName(it) == primitive.content }
    }

    private fun matchesPrimitive(kind: SerialKind, element: JsonElement): Boolean {
        val primitive = element as? JsonPrimitive ?: return false
        return when (kind) {
            PrimitiveKind.STRING -> primitive.isString

            PrimitiveKind.CHAR -> primitive.isString && primitive.content.length == 1

            PrimitiveKind.BOOLEAN -> !primitive.isString && primitive.booleanOrNull != null

            PrimitiveKind.BYTE -> {
                val value = primitive.longOrNull ?: return false
                !primitive.isString && value in Byte.MIN_VALUE..Byte.MAX_VALUE
            }

            PrimitiveKind.SHORT -> {
                val value = primitive.longOrNull ?: return false
                !primitive.isString && value in Short.MIN_VALUE..Short.MAX_VALUE
            }

            PrimitiveKind.INT -> {
                val value = primitive.longOrNull ?: return false
                !primitive.isString && value in Int.MIN_VALUE..Int.MAX_VALUE
            }

            PrimitiveKind.LONG -> !primitive.isString && primitive.longOrNull != null

            PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> !primitive.isString && primitive.doubleOrNull != null

            else -> true
        }
    }
}
