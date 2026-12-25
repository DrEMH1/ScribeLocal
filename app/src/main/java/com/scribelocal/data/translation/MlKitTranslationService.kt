package com.scribelocal.data.translation

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.engine.PromptTemplates
import com.scribelocal.util.awaitResult
import javax.inject.Inject
import javax.inject.Singleton

data class LanguagePack(val code: String, val installed: Boolean)

@Singleton
class MlKitTranslationService @Inject constructor(
    private val noteRepository: NoteRepository
) {
    private val models get() = RemoteModelManager.getInstance()

    suspend fun packStatus(): List<LanguagePack> {
        val downloaded = models.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult()
            .map { it.language }
            .toSet()
        return SUPPORTED.map { code ->
            LanguagePack(code, installed = mlKit(code) in downloaded)
        }
    }

    suspend fun downloadPack(code: String, wifiOnly: Boolean = true) {
        val model = TranslateRemoteModel.Builder(mlKit(code)).build()
        val conditions = DownloadConditions.Builder()
            .apply { if (wifiOnly) requireWifi() }
            .build()
        models.download(model, conditions).awaitResult()
    }

    suspend fun deletePack(code: String) {
        val model = TranslateRemoteModel.Builder(mlKit(code)).build()
        models.deleteDownloadedModel(model).awaitResult()
    }

    suspend fun translateAndSave(recordingId: Long): Result<Unit> = runCatching {
        val transcript = noteRepository.getTranscript(recordingId)
            ?: error("No transcript to translate")
        val source = transcript.language.lowercase().take(2)
        val target = when (source) {
            "ar" -> "en"
            "en" -> "ar"
            else -> error("Translation supports Arabic and English only")
        }
        val translated = translate(transcript.text, source, target)
        noteRepository.saveTranslation(recordingId, translated, target)
    }

    private suspend fun translate(text: String, source: String, target: String): String {
        val translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(mlKit(source))
                .setTargetLanguage(mlKit(target))
                .build()
        )
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build())
                .awaitResult()
            return PromptTemplates.splitForContext(text, MAX_CHARS_PER_CALL)
                .map { part -> translator.translate(part).awaitResult() }
                .joinToString(" ")
        } finally {
            translator.close()
        }
    }

    private fun mlKit(code: String): String = when (code) {
        "ar" -> TranslateLanguage.ARABIC
        "en" -> TranslateLanguage.ENGLISH
        else -> throw IllegalArgumentException("Unsupported language: $code")
    }

    private companion object {
        val SUPPORTED = listOf("ar", "en")
        const val MAX_CHARS_PER_CALL = 1_500
    }
}
