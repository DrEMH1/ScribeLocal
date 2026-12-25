package com.scribelocal.data.db

object FtsQuery {
    fun build(raw: String): String? {
        val terms = raw.trim()
            .split(Regex("\\s+"))
            .map { token -> token.filter { it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }

        if (terms.isEmpty()) return null
        return terms.joinToString(" ") { "$it*" }
    }
}
