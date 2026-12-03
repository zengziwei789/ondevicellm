package com.ondevicellm.polish

/**
 * Small models sometimes answer the message, add "Sure! Here's the corrected text:", drop an
 * emoji or a link, or ramble. The guard cleans what it safely can and rejects the rest, so a
 * bad generation leaves the user's text untouched instead of replacing it.
 */
object OutputGuard {

    sealed class Verdict {
        data class Accept(val text: String) : Verdict()
        data class Reject(val reason: String) : Verdict()
    }

    private val preamble = Regex(
        "^(sure|okay|ok|here('s| is| are)|corrected|fixed|rewritten|output|text)[^\\n:]{0,40}:\\s*",
        RegexOption.IGNORE_CASE,
    )
    private val greeting = Regex(
        "^(hi|hello|hey|dear|good (morning|afternoon|evening))\\b|\\b(regards|best wishes|cheers|sincerely)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val url = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)
    private val mention = Regex("""(?<![\w@])[@#][\w.]+""")

    fun clean(raw: String, input: String = ""): String {
        var s = raw.trim()
        s = s.removePrefix(PromptBuilder.wrap("")).trim()
        // Only strip "Sure, here's the text:" style lead-ins the user didn't write themselves.
        if (!preamble.containsMatchIn(input.trim())) s = preamble.replace(s, "").trim()
        // Strip one pair of wrapping quotes or backticks the model may add.
        for ((open, close) in listOf("\"" to "\"", "“" to "”", "`" to "`", "'" to "'")) {
            if (s.length >= 2 && s.startsWith(open) && s.endsWith(close)) {
                s = s.substring(open.length, s.length - close.length).trim()
                break
            }
        }
        // Drop a trailing explanation paragraph ("I fixed the spelling of ...").
        val paragraphs = s.split(Regex("\\n\\s*\\n"))
        if (paragraphs.size > 1) s = paragraphs.first().trim()
        return s
    }

    fun check(rule: PolishRule, input: String, raw: String): Verdict {
        val out = clean(raw, input)
        if (out.isEmpty()) return Verdict.Reject("empty output")
        if (out.length > input.length * rule.maxLengthRatio + 8) {
            return Verdict.Reject("output too long (${out.length} vs ${input.length} chars)")
        }
        val sim = similarity(input, out)
        if (sim < rule.minSimilarity) {
            return Verdict.Reject("output too different (similarity ${fmt(sim)} < ${rule.minSimilarity})")
        }
        if (rule.keepProtectedTokens) {
            val missing = protectedTokens(input).filterNot { out.contains(it) }
            if (missing.isNotEmpty()) return Verdict.Reject("dropped ${missing.joinToString(" ")}")
        }
        if (!rule.allowAddedGreeting && greeting.containsMatchIn(out) && !greeting.containsMatchIn(input)) {
            return Verdict.Reject("added a greeting or sign-off")
        }
        return Verdict.Accept(out)
    }

    /** Emoji, links, @mentions and #tags: things a polish must never change. */
    fun protectedTokens(text: String): List<String> {
        val tokens = mutableListOf<String>()
        tokens += url.findAll(text).map { it.value.trimEnd('.', ',', '!', '?', ')') }
        tokens += mention.findAll(text).map { it.value.trimEnd('.') }
        tokens += emoji(text)
        return tokens.distinct()
    }

    /** Pictographic code points. Pure Kotlin so it works in commonMain. */
    fun emoji(text: String): List<String> {
        val result = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                val cp = 0x10000 + ((c.code - 0xD800) shl 10) + (text[i + 1].code - 0xDC00)
                if (cp in 0x1F000..0x1FAFF) result += text.substring(i, i + 2)
                i += 2
            } else {
                if (c.code in 0x2600..0x27BF) result += c.toString()
                i += 1
            }
        }
        return result
    }

    /** 1 - normalized Levenshtein distance, case-insensitive. Inputs are capped at ~500 chars. */
    fun similarity(a: String, b: String): Double {
        val x = a.lowercase()
        val y = b.lowercase()
        if (x.isEmpty() && y.isEmpty()) return 1.0
        var prev = IntArray(y.length + 1) { it }
        var cur = IntArray(y.length + 1)
        for (i in 1..x.length) {
            cur[0] = i
            for (j in 1..y.length) {
                val cost = if (x[i - 1] == y[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return 1.0 - prev[y.length].toDouble() / maxOf(x.length, y.length)
    }

    private fun fmt(d: Double) = ((d * 100).toInt() / 100.0).toString()
}
