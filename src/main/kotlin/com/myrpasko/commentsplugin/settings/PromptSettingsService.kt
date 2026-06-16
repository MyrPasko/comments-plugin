package com.myrpasko.commentsplugin.settings

import com.intellij.openapi.components.RoamingType
import com.intellij.openapi.components.SerializablePersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service
@State(
    name = "CommentsPluginPromptSettings",
    storages = [Storage(value = "comments-plugin.xml", roamingType = RoamingType.DISABLED)],
)
class PromptSettingsService : SerializablePersistentStateComponent<PromptSettingsService.State>(State()) {
    data class State(
        @JvmField val promptTemplate: String = DEFAULT_PROMPT_TEMPLATE,
        @JvmField val showSuccessPopup: Boolean = true,
    )

    var promptTemplate: String
        get() = normalizePromptTemplate(state.promptTemplate)
        set(value) {
            updateState { current ->
                current.copy(promptTemplate = normalizePromptTemplate(value))
            }
        }

    var showSuccessPopup: Boolean
        get() = state.showSuccessPopup
        set(value) {
            updateState { current ->
                current.copy(showSuccessPopup = value)
            }
        }

    @Deprecated("Use promptTemplate instead.")
    var promptPrefix: String
        get() = promptTemplate
        set(value) {
            promptTemplate = value
        }

    companion object {
        const val COMMENTS_PLACEHOLDER = "{{listOfComments}}"
        const val LEGACY_DEFAULT_PROMPT_PREFIX = "Fix these comments:"
        const val DEFAULT_PROMPT_TEMPLATE = "Fix these comments:\n\n{{listOfComments}}\n\nReturn with the report when it is done."

        fun normalizePromptTemplate(value: String): String {
            val normalized = value.trim().ifBlank { DEFAULT_PROMPT_TEMPLATE }
            return if (normalized == LEGACY_DEFAULT_PROMPT_PREFIX) {
                DEFAULT_PROMPT_TEMPLATE
            } else if (COMMENTS_PLACEHOLDER in normalized) {
                normalized
            } else {
                "$normalized\n\n$COMMENTS_PLACEHOLDER"
            }
        }
    }
}
