package com.ondevicellm.polish

/**
 * The three starter styles, written for short WhatsApp-style messages.
 *
 * Fix only was tuned against stock Gemma 3 270M on 14 typo'd messages (2026-12-03): no echoes,
 * refusals or answers, average similarity to the ideal fix 0.98, but it only fixes about half
 * the typos it sees. Formal and Casual are experimental: stock 270M mostly replies to the
 * message instead of rewriting it, and the guard rejects many of those replies.
 */
object BuiltInRules {

    val fixOnly = PolishRule(
        id = "fix_only",
        label = "Fix only",
        inputLabel = "Typo",
        outputLabel = "Fixed",
        examples = listOf(
            PolishRule.Example("i cant beleive its allready friday lol", "i can't believe it's already friday lol"),
            PolishRule.Example("hey r u comming to the party tonite? 🎉", "hey r u coming to the party tonight? 🎉"),
            PolishRule.Example("whats up, wanna grab lunch?", "what's up, wanna grab lunch?"),
            PolishRule.Example("@amy did u see the mesage i sent", "@amy did u see the message i sent"),
            PolishRule.Example("thats so cool, cant wait to see it", "that's so cool, can't wait to see it"),
            PolishRule.Example("what time is the meeting tomorow?", "what time is the meeting tomorrow?"),
        ),
        maxLengthRatio = 1.3,
        minSimilarity = 0.6,
        allowAddedGreeting = false,
    )

    val formal = PolishRule(
        id = "formal",
        label = "Formal (experimental)",
        inputLabel = "Casual",
        outputLabel = "Formal",
        examples = listOf(
            PolishRule.Example("hey can u send me the report asap thx", "Hi, could you please send me the report as soon as possible? Thank you."),
            PolishRule.Example("cant make it tmrw, sry. can we do fri?", "I'm sorry, I can't make it tomorrow. Could we meet on Friday instead?"),
            PolishRule.Example("got ur email, will check it later", "I received your email and will review it later."),
            PolishRule.Example("whats the status on the project", "Could you please share the status of the project?"),
        ),
        maxLengthRatio = 2.5,
        minSimilarity = 0.3,
        allowAddedGreeting = true,
    )

    val casual = PolishRule(
        id = "casual",
        label = "Casual (experimental)",
        inputLabel = "Formal",
        outputLabel = "Casual",
        examples = listOf(
            PolishRule.Example("I will be arriving late to the meeting today.", "running a bit late to the meeting today!"),
            PolishRule.Example("Please let me know whether you are available on Saturday.", "you free on saturday?"),
            PolishRule.Example("Thank you very much for your assistance.", "thanks so much for the help!"),
            PolishRule.Example("I am unable to attend the event this evening.", "can't make it tonight, sorry!"),
        ),
        maxLengthRatio = 1.6,
        minSimilarity = 0.3,
        allowAddedGreeting = true,
    )

    val all: List<PolishRule> = listOf(fixOnly, formal, casual)
}
