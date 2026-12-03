package com.ondevicellm.polish

/**
 * A polish style, expressed as data so new styles can be added without code changes.
 *
 * Everything the model sees for a style comes from here: the labels and the few-shot
 * examples, rendered as "<inputLabel>: ...\n<outputLabel>: ..." pairs. Everything the guard enforces afterwards (length, similarity, protected tokens)
 * also comes from here, so one rule fully describes one style.
 */
data class PolishRule(
    /** Stable id, e.g. "fix_only". Used in settings and logs. */
    val id: String,
    /** Label shown in the style picker. */
    val label: String,
    /** Label in front of the user's text, e.g. "Typo". */
    val inputLabel: String,
    /** Label in front of the answer, e.g. "Fixed". The model continues after it. */
    val outputLabel: String,
    /** Few-shot pairs. A 270M model follows examples, not instructions, so these define the style. */
    val examples: List<Example>,
    /** Output may be at most this many times the input length (in chars). Stops rambling and answering. */
    val maxLengthRatio: Double,
    /**
     * Minimum character similarity (0..1) between input and output. High for fix-only (the words
     * should mostly stay), lower for styles that are allowed to rewrite.
     */
    val minSimilarity: Double,
    /** If true, output must keep every emoji, @mention, #tag and link from the input. */
    val keepProtectedTokens: Boolean = true,
    /** If false, a greeting or sign-off that the input did not have counts as a failure. */
    val allowAddedGreeting: Boolean = false,
    /** Optional line above the examples. Stock 270M did slightly worse with one, so built-ins leave it empty. */
    val header: String = "",
) {
    data class Example(val input: String, val output: String)
}

/** Holds the styles the picker offers. Register custom rules at startup. */
class RuleRegistry(initial: List<PolishRule> = BuiltInRules.all) {
    private val rules = LinkedHashMap<String, PolishRule>().apply { initial.forEach { put(it.id, it) } }

    val all: List<PolishRule> get() = rules.values.toList()

    fun get(id: String): PolishRule = rules[id] ?: error("Unknown polish rule: $id")

    fun register(rule: PolishRule) {
        rules[rule.id] = rule
    }
}
