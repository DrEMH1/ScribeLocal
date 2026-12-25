package com.scribelocal.engine

object PromptTemplates {

    private const val SCHEMA =
        """{"title": "...", "summary": "...", "key_points": ["..."], "action_items": ["..."]}"""

    fun isArabic(languageCode: String): Boolean = languageCode.lowercase().startsWith("ar")

    fun notesSystem(languageCode: String): String = if (isArabic(languageCode)) {
        "أنت مساعد ذكي متخصص في تلخيص الاجتماعات والملاحظات الصوتية واستخراج المهام.\n" +
            "أجب بكائن JSON صالح فقط، دون أي نص قبله أو بعده، ودون علامات markdown.\n" +
            "استخدم المفاتيح الإنجليزية كما هي: title, summary, key_points, action_items.\n" +
            "اكتب قيم النصوص بنفس لغة التسجيل الأصلية.\n" +
            "لا تضف معلومات غير موجودة في النص. استخدم مصفوفة فارغة عندما لا توجد عناصر."
    } else {
        "You are an assistant that summarizes meeting and voice notes and extracts action items.\n" +
            "Respond with a single valid JSON object only: no preface, no trailing text, no markdown fences.\n" +
            "Use exactly these keys: title, summary, key_points, action_items.\n" +
            "Write all string values in the same language as the transcript.\n" +
            "Do not invent facts that are not in the transcript. Use an empty array when there are no items."
    }

    fun notesUser(transcript: String, languageCode: String): String = if (isArabic(languageCode)) {
        "النص:\n<<<\n$transcript\n>>>\n\n" +
            "أخرج كائن JSON بهذا الشكل:\n$SCHEMA\n" +
            "- title: عنوان قصير، أقل من 8 كلمات\n" +
            "- summary: ملخص من 3 إلى 5 جمل\n" +
            "- key_points: أهم النقاط كمصفوفة نصوص\n" +
            "- action_items: المهام المطلوب تنفيذها، مع المسؤول والموعد إن ذُكرا"
    } else {
        "Transcript:\n<<<\n$transcript\n>>>\n\n" +
            "Output a JSON object shaped like this:\n$SCHEMA\n" +
            "- title: a short title, under 8 words\n" +
            "- summary: 3 to 5 sentences\n" +
            "- key_points: the most important takeaways as an array of strings\n" +
            "- action_items: tasks to do, including the owner and due date when stated"
    }

    fun partialSystem(languageCode: String): String = if (isArabic(languageCode)) {
        "لخّص الجزء التالي من تسجيل أطول في 3 إلى 6 نقاط موجزة بنفس لغة النص. " +
            "اكتب نصاً عادياً بدون JSON. احتفظ بالمهام والقرارات والأسماء والأرقام والتواريخ."
    } else {
        "Summarize the following part of a longer recording in 3 to 6 short bullet points, " +
            "in the same language as the text. Plain text only, no JSON. " +
            "Keep tasks, decisions, names, numbers and dates."
    }

    fun partialUser(part: String): String = "<<<\n$part\n>>>"

    fun splitForContext(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)

        val parts = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + maxChars, text.length)
            if (end < text.length) {
                val space = text.lastIndexOf(' ', end)
                if (space > start) end = space
            }
            parts += text.substring(start, end).trim()
            start = end
        }
        return parts.filter { it.isNotEmpty() }
    }
}
