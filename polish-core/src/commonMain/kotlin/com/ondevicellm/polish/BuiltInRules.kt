package com.ondevicellm.polish

/**
 * The three starter styles. The wording and examples are first guesses, written for short
 * WhatsApp-style messages, and are the main thing to tune once we see real model output.
 */
object BuiltInRules {

    val fixOnly = PolishRule(
        id = "fix_only",
        label = "Fix only",
        instruction = "Fix spelling, typos and grammar in the text. Keep the same words, tone, " +
            "capitalization style, slang, emoji, @mentions and links. Do not reply to the text. " +
            "Do not add greetings or new sentences. Output only the fixed text.",
        examples = listOf(
            PolishRule.Example(
                "i cant beleive its allready friday lol",
                "i can't believe it's already friday lol",
            ),
            PolishRule.Example(
                "hey r u comming to the party tonite? 🎉",
                "hey r u coming to the party tonight? 🎉",
            ),
            PolishRule.Example(
                "@sam check this out https://example.com/a its realy good",
                "@sam check this out https://example.com/a it's really good",
            ),
        ),
        maxLengthRatio = 1.3,
        minSimilarity = 0.6,
        allowAddedGreeting = false,
    )

    val formal = PolishRule(
        id = "formal",
        label = "Formal",
        instruction = "Rewrite the text in a polite, professional tone with correct spelling and " +
            "grammar. Keep the meaning, @mentions and links. Do not reply to the text. " +
            "Output only the rewritten text.",
        examples = listOf(
            PolishRule.Example(
                "hey can u send me the report asap thx",
                "Hi, could you please send me the report as soon as possible? Thank you.",
            ),
            PolishRule.Example(
                "cant make it tmrw, sry. can we do fri?",
                "I'm sorry, I can't make it tomorrow. Could we meet on Friday instead?",
            ),
        ),
        maxLengthRatio = 2.5,
        minSimilarity = 0.2,
        allowAddedGreeting = true,
    )

    val casual = PolishRule(
        id = "casual",
        label = "Casual",
        instruction = "Rewrite the text so it sounds relaxed and friendly, like a chat message " +
            "to a friend. Fix spelling. Keep the meaning, emoji, @mentions and links. Do not reply " +
            "to the text. Output only the rewritten text.",
        examples = listOf(
            PolishRule.Example(
                "I will be arriving late to the meeting today.",
                "running a bit late to the meeting today!",
            ),
            PolishRule.Example(
                "Please let me know whether you are available on Saturday.",
                "you free on saturday?",
            ),
        ),
        maxLengthRatio = 1.6,
        minSimilarity = 0.2,
        allowAddedGreeting = true,
    )

    val all: List<PolishRule> = listOf(fixOnly, formal, casual)
}
