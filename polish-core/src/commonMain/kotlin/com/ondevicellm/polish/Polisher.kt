package com.ondevicellm.polish

/** What one swipe produced, with timings for the overlay. */
data class PolishResult(
    val input: String,
    /** The text to put in the field. Equals [input] when nothing changed or the output was rejected. */
    val output: String,
    val ruleId: String,
    /** Null when accepted; otherwise why the model output was not used. */
    val rejectedReason: String?,
    val rawModelOutput: String?,
    val loadMs: Long,
    val generateMs: Long,
) {
    val changed: Boolean get() = output != input
}

/**
 * Portable polish flow: validate input, load if needed, prompt, guard the output.
 * Blocking; call from a background thread. Model unloading after idle is the platform's job,
 * because timers and memory pressure signals are platform-specific.
 */
class Polisher(
    private val backend: LlmBackend,
    private val clockMs: () -> Long,
) {
    companion object {
        /** Chat messages only. Longer text is refused rather than slowly processed. */
        const val MAX_INPUT_CHARS = 500
    }

    fun polish(text: String, rule: PolishRule): PolishResult {
        val input = text.trim()
        fun noop(reason: String) = PolishResult(text, text, rule.id, reason, null, 0, 0)
        if (input.isEmpty()) return noop("empty")
        if (input.length > MAX_INPUT_CHARS) return noop("longer than $MAX_INPUT_CHARS chars")

        var loadMs = 0L
        if (!backend.isLoaded) {
            val t0 = clockMs()
            backend.load()
            loadMs = clockMs() - t0
        }

        val t1 = clockMs()
        val raw = backend.generate(PromptBuilder.build(rule, input))
        val generateMs = clockMs() - t1

        return when (val v = OutputGuard.check(rule, input, raw)) {
            is OutputGuard.Verdict.Accept -> PolishResult(text, v.text, rule.id, null, raw, loadMs, generateMs)
            is OutputGuard.Verdict.Reject -> PolishResult(text, text, rule.id, v.reason, raw, loadMs, generateMs)
        }
    }
}
