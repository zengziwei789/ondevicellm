package com.ondevicellm.demo

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.ondevicellm.polish.LlmBackend
import com.ondevicellm.polish.PolishPrompt

/**
 * LiteRT-LM implementation of [LlmBackend]. One Engine per loaded model; a fresh Conversation
 * per polish so earlier messages never leak into the next prompt.
 */
class LiteRtLmBackend(
    private val modelPath: String,
    private val useGpu: Boolean,
    private val cacheDir: String,
) : LlmBackend {

    private var engine: Engine? = null

    override val isLoaded: Boolean get() = engine != null

    override fun load() {
        if (engine != null) return
        val config = EngineConfig(
            modelPath = modelPath,
            backend = if (useGpu) Backend.GPU() else Backend.CPU(),
            // KV cache size. Few-shot prompt (~200 tokens) + a 500-char message in and out fits
            // in 512. Smaller cache = less RAM. GUESS: the model file may override this.
            maxNumTokens = 512,
            cacheDir = cacheDir,
        )
        val e = Engine(config)
        e.initialize()
        engine = e
    }

    override fun generate(prompt: PolishPrompt): String {
        val e = checkNotNull(engine) { "Model not loaded" }
        val config = ConversationConfig(
            // topK = 1 is greedy decoding: same input, same output, and no creative drift.
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0),
            maxOutputToken = prompt.maxOutputTokens,
            // Bypass Gemma's chat template: the prompt is a plain pattern the model continues.
            chatTemplate = RAW_TEMPLATE,
        )
        return e.createConversation(config).use { conversation ->
            conversation.sendMessage(prompt.text).toString()
        }
    }

    override fun unload() {
        engine?.close()
        engine = null
    }

    private companion object {
        /** Jinja template that outputs the message text as is (string or list-of-parts content). */
        const val RAW_TEMPLATE =
            "{%- for m in messages -%}{%- if m['content'] is string -%}{{ m['content'] }}" +
                "{%- else -%}{%- for c in m['content'] -%}{{ c['text'] }}{%- endfor -%}{%- endif -%}{%- endfor -%}"
    }
}
