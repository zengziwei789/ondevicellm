package com.ondevicellm.polish

/**
 * The only thing a platform has to implement. Android uses LiteRT-LM's Kotlin API; a future iOS
 * app would wrap LiteRT-LM's Swift API behind the same shape.
 *
 * Calls are blocking and must be made off the UI thread.
 */
interface LlmBackend {
    /** True when weights are loaded and [generate] can run without a load first. */
    val isLoaded: Boolean

    /** Loads the model. Can take seconds on first run. */
    fun load()

    /** Runs one turn: system instruction, few-shot turns, then the user's text. Returns the raw reply. */
    fun generate(prompt: PolishPrompt): String

    /** Frees the model and all native memory. Safe to call when not loaded. */
    fun unload()
}

/**
 * Prompt for one polish call: one plain-text block the model continues, with no chat template.
 *
 * Tested on stock Gemma 3 270M (2026-12-03): with the chat template and few-shot chat turns it
 * echoed an example, refused, or answered the message. A plain pattern it can continue
 * ("Typo: ...\nFixed: ...\n\n" repeated, ending in "Fixed:") gave stable, faithful output.
 */
data class PolishPrompt(
    val text: String,
    /** Upper bound for generated tokens. The model keeps writing new pattern lines after the answer, so this caps wasted work. */
    val maxOutputTokens: Int,
)

object PromptBuilder {
    fun build(rule: PolishRule, text: String): PolishPrompt {
        val sb = StringBuilder()
        if (rule.header.isNotEmpty()) sb.append(rule.header).append("\n\n")
        for (ex in rule.examples) {
            sb.append(rule.inputLabel).append(": ").append(ex.input).append('\n')
            sb.append(rule.outputLabel).append(": ").append(ex.output).append("\n\n")
        }
        sb.append(rule.inputLabel).append(": ").append(oneLine(text)).append('\n')
        sb.append(rule.outputLabel).append(':')
        return PolishPrompt(
            text = sb.toString(),
            // ~3-4 chars per English token, times the allowed growth, plus slack.
            maxOutputTokens = (text.length * rule.maxLengthRatio / 3.0).toInt() + 16,
        )
    }

    /** The answer ends at the first newline, so the message itself must be one line. */
    fun oneLine(text: String) = text.trim().replace(Regex("\\s*\\n\\s*"), " ")
}
