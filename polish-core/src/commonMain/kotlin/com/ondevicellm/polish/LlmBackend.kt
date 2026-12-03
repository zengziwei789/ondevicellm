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

/** Prompt for one polish call, already split into chat turns. */
data class PolishPrompt(
    val systemInstruction: String,
    /** Prior turns as (user, model) pairs, i.e. the few-shot examples. */
    val fewShot: List<Pair<String, String>>,
    val userText: String,
    /** Rough upper bound for output tokens, derived from input length. */
    val maxOutputTokens: Int,
)

object PromptBuilder {
    /**
     * GUESS: wrapping the message as "Text: ..." makes a small model less likely to answer the
     * message (e.g. reply "I'm good!" to "how r u") instead of fixing it. Worth A/B testing.
     */
    fun wrap(text: String) = "Text: $text"

    fun build(rule: PolishRule, text: String): PolishPrompt = PolishPrompt(
        systemInstruction = rule.instruction,
        fewShot = rule.examples.map { wrap(it.input) to it.output },
        userText = wrap(text),
        // ~4 chars per English token, times the allowed growth, plus slack for punctuation.
        maxOutputTokens = (text.length * rule.maxLengthRatio / 3.0).toInt() + 16,
    )
}
