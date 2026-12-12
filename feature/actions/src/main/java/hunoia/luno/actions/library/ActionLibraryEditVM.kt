package hunoia.luno.actions.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import hunoia.luno.action.definitions.ActionDefinition
import hunoia.luno.action.definitions.ActionDefinitions
import hunoia.luno.action.definitions.ParameterDefinition
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.domain.action.ActionLibrary
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.UUID

internal const val DEFAULT_ACTION_TYPE_ID = hunoia.luno.core.domain.AppLaunchAction.TYPE_ID

internal fun JsonElement?.scalarText(): String? = (this as? JsonPrimitive)?.contentOrNull

class ActionLibraryEditVM : ViewModel() {
    private val _uiState = MutableStateFlow(NewEditState())
    val uiState: StateFlow<NewEditState> = _uiState

    /**
     * 已加载的目标（`entryId|typeId`）。编辑器 push 子页（如应用选择器导航路由）时本页组合被销毁，
     * 返回后 [hunoia.luno.actions.library.ActionLibraryEditScreen] 的 `LaunchedEffect(entryId, typeId)`
     * 会重跑 [load]；load 是无条件重置草稿的，若不拦会把刚选中的参数一起冲掉（静默丢失）。
     * VM 随导航条目存活，同 key 直接跳过；进程被杀后是新 VM（[loadedKey] 为 null）才会重新加载。
     */
    private var loadedKey: String? = null

    suspend fun load(entryId: String, typeId: String?) {
        val key = "$entryId|$typeId"
        if (loadedKey == key) return
        loadedKey = key
        val isNewEntry = entryId == ACTION_LIBRARY_NEW_ENTRY_ID
        val draft = if (isNewEntry) {
            buildNewDraft(typeId)
        } else {
            ActionLibrary.getSettings().entries
                .find { it.id == entryId }
                ?.let { entry ->
                    NewEditDraft(
                        id = entry.id,
                        typeId = entry.typeId,
                        name = entry.name,
                        params = entry.params,
                        createdAt = entry.createdAt,
                        iconKey = entry.iconKey,
                    )
                }
        }
        _uiState.value = NewEditState(
            draft = draft,
            baseline = draft,
            notFound = !isNewEntry && draft == null,
        )
    }

    private fun buildNewDraft(typeId: String?): NewEditDraft {
        val type = typeId ?: DEFAULT_ACTION_TYPE_ID
        val definition = ActionDefinitions.byTypeId(type)
        return NewEditDraft(
            typeId = type,
            name = definition?.name ?: type,
            params = defaultParams(definition),
        )
    }

    private fun defaultParams(definition: ActionDefinition?): Map<String, JsonElement> = definition?.parameters.orEmpty()
        .mapNotNull { p -> p.defaultValue?.let { p.key to JsonPrimitive(it) } }
        .toMap()

    fun updateParam(key: String, value: String) {
        _uiState.update { state ->
            state.copy(draft = state.draft?.copy(params = state.draft.params + (key to JsonPrimitive(value))))
        }
    }

    /** 结构化参数（键值对等）：直接替换整个 JsonElement。 */
    fun updateParamElement(key: String, value: JsonElement) {
        _uiState.update { state ->
            state.copy(draft = state.draft?.copy(params = state.draft.params + (key to value)))
        }
    }

    fun updateName(name: String) {
        _uiState.update { state -> state.copy(draft = state.draft?.copy(name = name)) }
    }

    fun save(onSaved: () -> Unit = {}) {
        val draft = _uiState.value.draft ?: return
        if (!draft.isValid) return
        _uiState.update { it.copy(isSaving = true) }
        val newEntry = ActionLibraryEntry(
            id = draft.id ?: UUID.randomUUID().toString(),
            name = draft.name,
            typeId = draft.typeId,
            params = draft.params.toJsonObject(),
            createdAt = draft.createdAt,
            iconKey = draft.iconKey,
        )
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    ActionLibrary.updateSettings { settings ->
                        val updatedEntries = if (draft.id == null) {
                            settings.entries + newEntry
                        } else {
                            settings.entries.map { if (it.id == newEntry.id) newEntry else it }
                        }
                        settings.copy(entries = updatedEntries)
                    }
                    onSaved()
                } finally {
                    _uiState.update { it.copy(isSaving = false) }
                }
            }
        }
    }

    fun delete() {
        val id = _uiState.value.draft?.id ?: return
        viewModelScope.launch {
            withContext(NonCancellable) { ActionLibrary.removeEntry(id) }
        }
    }
}

data class NewEditState(
    val draft: NewEditDraft? = null,
    val baseline: NewEditDraft? = null,
    val isSaving: Boolean = false,
    val notFound: Boolean = false,
) {
    val isDirty: Boolean
        get() {
            val current = draft ?: return false
            val base = baseline ?: return false
            return current.typeId != base.typeId ||
                current.name != base.name ||
                current.params != base.params ||
                current.iconKey != base.iconKey
        }
}

data class NewEditDraft(
    val id: String? = null,
    val typeId: String = "",
    val name: String = "",
    val params: Map<String, JsonElement> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val iconKey: String? = null,
) {
    val definition: ActionDefinition? get() = ActionDefinitions.byTypeId(typeId)

    val isValid: Boolean
        get() = typeId.isNotBlank() &&
            name.isNotBlank() &&
            definition?.parameters?.all { p ->
                // 条件参数只在对应来源下必填：剪贴板来源不要求「文本内容」。
                !p.required || p.visibleWhen?.invoke(params) == false || paramText(p).isNotBlank()
            } == true

    private fun paramText(p: ParameterDefinition): String = params[p.key]?.scalarText() ?: p.defaultValue ?: ""
}

private fun Map<String, JsonElement>.toJsonObject(): JsonObject = buildJsonObject { for ((key, value) in this@toJsonObject) put(key, value) }

/** 测试按钮用：把当前草稿拼成可分发动作（不改草稿状态）。 */
internal fun NewEditDraft.toStoredAction(): StoredAction = StoredAction(typeId, params.toJsonObject())
