package com.ondevicellm.demo

import java.io.File

/**
 * Reads this process's memory from /proc/self/status.
 *
 * RssAnon is the number that matters: heap, KV cache and activations that the OS cannot simply
 * drop. RssFile is mostly the memory-mapped model file; those pages are clean and the OS can
 * evict them under pressure, but they still show up as "used" in many tools.
 */
data class MemorySnapshot(val rssKb: Long, val anonKb: Long, val fileKb: Long, val peakKb: Long) {
    companion object {
        fun read(): MemorySnapshot {
            val fields = HashMap<String, Long>()
            runCatching {
                File("/proc/self/status").forEachLine { line ->
                    val key = line.substringBefore(':')
                    if (key in setOf("VmRSS", "RssAnon", "RssFile", "VmHWM")) {
                        fields[key] = line.substringAfter(':').trim().substringBefore(' ').toLongOrNull() ?: 0
                    }
                }
            }
            return MemorySnapshot(
                rssKb = fields["VmRSS"] ?: 0,
                anonKb = fields["RssAnon"] ?: 0,
                fileKb = fields["RssFile"] ?: 0,
                peakKb = fields["VmHWM"] ?: 0,
            )
        }

        /** Resets VmHWM so the next peak covers one polish only. May be refused by SELinux. */
        fun resetPeak(): Boolean = runCatching { File("/proc/self/clear_refs").writeText("5") }.isSuccess
    }
}

fun Long.mb(): String = "%.0f MB".format(this / 1024.0)
