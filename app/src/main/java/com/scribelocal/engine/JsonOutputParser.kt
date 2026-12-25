package com.scribelocal.engine

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class LlmNotes(
    val title: String?,
    val summary: String,
    val keyPoints: List<String>,
    val actionItems: List<String>
)

data class ParsedNotes(val notes: LlmNotes, val usedFallback: Boolean)

object JsonOutputParser {

    private const val MAX_TITLE_CHARS = 120
    private const val MAX_LIST_ITEMS = 30
    private const val FALLBACK_SUMMARY_CHARS = 1_500

    fun parse(raw: String): ParsedNotes {
        val cleaned = stripArtifacts(raw)
        val candidate = extractObject(cleaned)
        if (candidate != null) {
            val obj = tryParse(repair(candidate))
            if (obj != null) return ParsedNotes(fromJson(obj), usedFallback = false)
        }
        return ParsedNotes(fallbackNotes(cleaned), usedFallback = true)
    }

    private fun stripArtifacts(raw: String): String =
        raw.replace("<|im_end|>", "")
            .replace("<|endoftext|>", "")
            .replace(Regex("```[a-zA-Z]*"), "")
            .trim()

    private fun extractObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null

        var depth = 0
        var inString = false
        var escaped = false

        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return text.substring(start)
    }

    private fun repair(input: String): String {
        val out = StringBuilder(input.length + 16)
        val closers = ArrayDeque<Char>()
        var inString = false
        var escaped = false

        for (i in input.indices) {
            val c = input[i]

            if (inString) {
                when {
                    escaped -> {
                        escaped = false
                        out.append(c)
                    }
                    c == '\\' -> {
                        escaped = true
                        out.append(c)
                    }
                    c == '"' -> {
                        inString = false
                        out.append(c)
                    }
                    c == '\n' || c == '\r' -> out.append("\\n")
                    else -> out.append(c)
                }
                continue
            }

            when (c) {
                '"' -> {
                    inString = true
                    out.append(c)
                }
                '{' -> {
                    closers.addLast('}')
                    out.append(c)
                }
                '[' -> {
                    closers.addLast(']')
                    out.append(c)
                }
                '}', ']' -> {
                    if (closers.isNotEmpty() && closers.last() == c) closers.removeLast()
                    out.append(c)
                }
                ',' -> {
                    val next = nextSignificant(input, i + 1)
                    if (next != '}' && next != ']') out.append(c)
                }
                else -> out.append(c)
            }
        }

        if (inString) out.append('"')
        dropTrailingComma(out)
        if (out.trimEnd().lastOrNull() == ':') out.append("null")
        while (closers.isNotEmpty()) {
            dropTrailingComma(out)
            out.append(closers.removeLast())
        }
        return out.toString()
    }

    private fun nextSignificant(text: String, from: Int): Char? {
        for (j in from until text.length) {
            if (!text[j].isWhitespace()) return text[j]
        }
        return null
    }

    private fun dropTrailingComma(sb: StringBuilder) {
        var end = sb.length
        while (end > 0 && sb[end - 1].isWhitespace()) end--
        if (end > 0 && sb[end - 1] == ',') sb.deleteRange(end - 1, end)
    }

    private fun tryParse(text: String): JSONObject? =
        try {
            JSONObject(text)
        } catch (e: JSONException) {
            null
        }

    private fun fromJson(obj: JSONObject): LlmNotes {
        val title = obj.textOf("title")
            ?.replace('\n', ' ')
            ?.take(MAX_TITLE_CHARS)
            ?.trim()
            ?.ifEmpty { null }

        return LlmNotes(
            title = title,
            summary = obj.textOf("summary", "overview").orEmpty(),
            keyPoints = obj.stringList("key_points", "keyPoints", "points"),
            actionItems = obj.stringList("action_items", "actionItems", "tasks")
        )
    }

    private fun JSONObject.textOf(vararg keys: String): String? {
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            val text = when (val value = get(key)) {
                is String -> value
                is JSONArray -> (0 until value.length())
                    .mapNotNull { value.optString(it).takeIf(String::isNotBlank) }
                    .joinToString("\n")
                else -> value.toString()
            }.trim()
            if (text.isNotEmpty()) return text
        }
        return null
    }

    private fun JSONObject.stringList(vararg keys: String): List<String> {
        for (key in keys) {
            val array = optJSONArray(key) ?: continue
            return (0 until array.length())
                .mapNotNull { index ->
                    when (val item = array.opt(index)) {
                        is String -> item
                        is JSONObject -> item.textOf("task", "text", "item", "description", "action")
                        else -> null
                    }?.trim()?.takeIf { it.isNotEmpty() }
                }
                .distinct()
                .take(MAX_LIST_ITEMS)
        }
        return emptyList()
    }

    private fun fallbackNotes(text: String): LlmNotes {
        val summary = regexField(text, "summary") ?: text.trim().take(FALLBACK_SUMMARY_CHARS)
        val title = regexField(text, "title")?.take(MAX_TITLE_CHARS)
        return LlmNotes(title = title, summary = summary, keyPoints = emptyList(), actionItems = emptyList())
    }

    private fun regexField(text: String, key: String): String? =
        Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .find(text)
            ?.groupValues?.get(1)
            ?.replace("\\n", "\n")
            ?.replace("\\\"", "\"")
            ?.trim()
            ?.ifEmpty { null }
}
