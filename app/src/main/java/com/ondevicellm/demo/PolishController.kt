package com.ondevicellm.demo

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.ondevicellm.polish.LlmBackend
import com.ondevicellm.polish.PolishResult
import com.ondevicellm.polish.PolishRule
import com.ondevicellm.polish.Polisher
import java.util.concurrent.Executors

/** One polish with the memory picture around it, for the overlay. */
data class PolishReport(
    val result: PolishResult?,
    val error: Throwable?,
    val before: MemorySnapshot,
    val after: MemorySnapshot,
    val peakTracked: Boolean,
    val modelName: String,
    val backendName: String,
)

/**
 * Runs polishes on one background thread, loads the model on demand and unloads it after
 * [idleUnloadMs] without a swipe, so the model costs nothing while the user is just typing.
 */
class PolishController(private val idleUnloadMs: Long = 10_000) {

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "polish") }
    private val main = Handler(Looper.getMainLooper())
    private var backend: LlmBackend? = null
    private var modelName = ""
    private var backendName = ""
    @Volatile var busy = false
        private set

    var onUnloaded: (() -> Unit)? = null

    private val unloadTask = Runnable {
        worker.execute {
            backend?.unload()
            main.post { onUnloaded?.invoke() }
        }
    }

    /** Swap the model or CPU/GPU. The old one is unloaded first. */
    fun configure(newBackend: LlmBackend, modelName: String, backendName: String) {
        main.removeCallbacks(unloadTask)
        val old = backend
        backend = newBackend
        this.modelName = modelName
        this.backendName = backendName
        worker.execute { old?.unload() }
    }

    val isConfigured: Boolean get() = backend != null

    val isLoaded: Boolean get() = backend?.isLoaded == true

    fun polish(text: String, rule: PolishRule, onDone: (PolishReport) -> Unit) {
        val b = backend ?: return
        if (busy) return
        busy = true
        main.removeCallbacks(unloadTask)
        val model = modelName
        val be = backendName
        worker.execute {
            val peakTracked = MemorySnapshot.resetPeak()
            val before = MemorySnapshot.read()
            var result: PolishResult? = null
            var error: Throwable? = null
            try {
                result = Polisher(b) { SystemClock.elapsedRealtime() }.polish(text, rule)
            } catch (t: Throwable) {
                error = t
                runCatching { b.unload() }
            }
            val after = MemorySnapshot.read()
            main.post {
                busy = false
                main.postDelayed(unloadTask, idleUnloadMs)
                onDone(PolishReport(result, error, before, after, peakTracked, model, be))
            }
        }
    }

    fun shutdown() {
        main.removeCallbacks(unloadTask)
        worker.execute { backend?.unload() }
        worker.shutdown()
    }
}
