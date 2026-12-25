package com.scribelocal.domain.repository

import java.io.File

interface ModelRegistry {
    fun activeWhisperModel(): File?
    fun activeLlmModel(): File?
    fun defaultLanguage(): String
    fun setActiveWhisperModel(file: File?)
    fun setActiveLlmModel(file: File?)
    fun setDefaultLanguage(code: String)
}
