package com.ondevicellm.polish

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakeBackend(private val reply: (PolishPrompt) -> String) : LlmBackend {
    override var isLoaded = false
    var loads = 0
    override fun load() { isLoaded = true; loads++ }
    override fun generate(prompt: PolishPrompt) = reply(prompt)
    override fun unload() { isLoaded = false }
}

class PolishCoreTest {
    private var now = 0L
    private fun polisher(reply: (PolishPrompt) -> String) = Polisher(FakeBackend(reply)) { now++ }

    @Test fun acceptsTypoFix() {
        val r = polisher { " i can't believe it's friday 😄\n\nTypo: some invented next example" }
            .polish("i cant beleive its friday 😄", BuiltInRules.fixOnly)
        assertEquals("i can't believe it's friday 😄", r.output)
        assertNull(r.rejectedReason)
    }

    @Test fun stripsPreambleAndQuotes() {
        val r = polisher { "Sure! Here's the corrected text: \"see you tomorrow\"" }
            .polish("see you tomorow", BuiltInRules.fixOnly)
        assertEquals("see you tomorrow", r.output)
    }

    @Test fun keepsUserOwnLeadIn() {
        val r = polisher { "here's the thing: it's late" }
            .polish("here's the thing: its late", BuiltInRules.fixOnly)
        assertEquals("here's the thing: it's late", r.output)
    }

    @Test fun rejectsAnsweringTheMessage() {
        val r = polisher { "I'm doing great, thanks for asking! How about you?" }
            .polish("how r u", BuiltInRules.fixOnly)
        assertEquals("how r u", r.output)
        assertNotNull(r.rejectedReason)
    }

    @Test fun rejectsDroppedEmojiAndLink() {
        val r = polisher { "look at this it's great" }
            .polish("look at this https://example.com/x its great 🔥", BuiltInRules.formal)
        assertFalse(r.changed)
        assertTrue(r.rejectedReason!!.startsWith("dropped"))
    }

    @Test fun rejectsAddedGreetingInFixOnly() {
        val r = polisher { "Hi, see you at 5." }.polish("see u at 5", BuiltInRules.fixOnly)
        assertFalse(r.changed)
    }

    @Test fun formalMayAddGreeting() {
        val r = polisher { "Hi, could you please send the report? Thank you." }
            .polish("can u send the report thx", BuiltInRules.formal)
        assertTrue(r.changed)
    }

    @Test fun loadsOnlyOnce() {
        val backend = FakeBackend { "ok then" }
        val p = Polisher(backend) { now++ }
        p.polish("ok thn", BuiltInRules.fixOnly)
        p.polish("ok thn", BuiltInRules.fixOnly)
        assertEquals(1, backend.loads)
    }

    @Test fun refusesLongInputWithoutLoading() {
        val backend = FakeBackend { error("should not run") }
        val r = Polisher(backend) { 0 }.polish("a".repeat(501), BuiltInRules.fixOnly)
        assertFalse(r.changed)
        assertEquals(0, backend.loads)
    }

    @Test fun protectedTokens() {
        val t = OutputGuard.protectedTokens("hi @sam see https://a.b/c. #tbt 😄👍 ok")
        assertEquals(listOf("https://a.b/c", "@sam", "#tbt", "😄", "👍"), t)
    }

    @Test fun swipeClassifier() {
        assertEquals(SwipeAction.POLISH, SwipeClassifier.classify(200f, 20f, 1000f, 100f, 500f))
        assertEquals(SwipeAction.UNDO, SwipeClassifier.classify(-200f, 20f, -1000f, 100f, 500f))
        assertEquals(SwipeAction.NONE, SwipeClassifier.classify(200f, 150f, 1000f, 100f, 500f))
        assertEquals(SwipeAction.NONE, SwipeClassifier.classify(50f, 0f, 1000f, 100f, 500f))
    }

    @Test fun undoOnlyWhenTextUnchanged() {
        val h = EditHistory()
        h.recordPolish("teh cat", "the cat")
        assertNull(h.undo("the cat!"))
        h.recordPolish("teh cat", "the cat")
        assertEquals("teh cat", h.undo("the cat"))
        assertFalse(h.canUndo)
    }

    @Test fun promptIsPlainPattern() {
        val p = PromptBuilder.build(BuiltInRules.fixOnly, "see u\ntomorow")
        assertTrue(p.text.startsWith("Typo: i cant beleive"))
        assertTrue(p.text.endsWith("\n\nTypo: see u tomorow\nFixed:"))
        assertEquals(BuiltInRules.fixOnly.examples.size + 1, p.text.split("Typo: ").size - 1)
    }

    @Test fun takesFirstLineOnly() {
        val r = polisher { " see you tomorrow\nTypo: blah\nFixed: blah" }.polish("see you tomorow", BuiltInRules.fixOnly)
        assertEquals("see you tomorrow", r.output)
    }
}
