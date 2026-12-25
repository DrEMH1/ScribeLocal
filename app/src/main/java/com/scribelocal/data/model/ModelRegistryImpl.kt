package com.scribelocal.data.model

import android.content.Context
import com.scribelocal.domain.repository.ModelRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelRegistryImpl @Inject constructor(
    @ApplicationContext context: Context
) : ModelRegistry {

    private val prefs = context.getSharedPreferences("model_registry", Context.MODE_PRIVATE)

    override fun activeWhisperModel(): File? = resolve(KEY_WHISPER)
    override fun activeLlmModel(): File? = resolve(KEY_LLM)
    override fun defaultLanguage(): String = prefs.getString(KEY_LANGUAGE, "auto") ?: "auto"

    override fun setActiveWhisperModel(file: File?) = put(KEY_WHISPER, file?.absolutePath)
    override fun setActiveLlmModel(file: File?) = put(KEY_LLM, file?.absolutePath)
    override fun setDefaultLanguage(code: String) = put(KEY_LANGUAGE, code)

    private fun resolve(key: String): File? =
        prefs.getString(key, null)
            ?.let(::File)
            ?.takeIf { it.isFile && it.canRead() }

    private fun put(key: String, value: String?) {
        prefs.edit().putString(key, value).apply()
    }

    private companion object {
        const val KEY_WHISPER = "active_whisper"
        const val KEY_LLM = "active_llm"
        const val KEY_LANGUAGE = "default_language"
    }
}
