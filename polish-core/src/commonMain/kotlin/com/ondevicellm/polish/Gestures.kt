package com.ondevicellm.polish

enum class SwipeAction { POLISH, UNDO, NONE }

/**
 * Decides whether a fling on the field is a polish/undo swipe. Kept out of the View so the
 * thresholds are shared with iOS and unit tested. Units are pixels and pixels per second;
 * the caller converts its density-independent thresholds.
 */
object SwipeClassifier {
    fun classify(
        dx: Float,
        dy: Float,
        velocityX: Float,
        minDistancePx: Float,
        minVelocityPx: Float,
    ): SwipeAction {
        val ax = if (dx < 0) -dx else dx
        val ay = if (dy < 0) -dy else dy
        val av = if (velocityX < 0) -velocityX else velocityX
        // Mostly horizontal, long enough and fast enough; otherwise it's a scroll or a selection drag.
        if (ax < minDistancePx || av < minVelocityPx || ax < ay * 1.5f) return SwipeAction.NONE
        return if (dx > 0) SwipeAction.POLISH else SwipeAction.UNDO
    }
}

/** Undo stack for polish results. Typing after a polish clears it, so undo never clobbers new edits. */
class EditHistory(private val maxDepth: Int = 10) {
    private val stack = ArrayDeque<Pair<String, String>>() // (before, after)

    fun recordPolish(before: String, after: String) {
        stack.addLast(before to after)
        while (stack.size > maxDepth) stack.removeFirst()
    }

    /** Returns the text to restore, or null if the field no longer matches the last polish. */
    fun undo(current: String): String? {
        val last = stack.lastOrNull() ?: return null
        if (last.second != current) {
            stack.clear()
            return null
        }
        stack.removeLast()
        return last.first
    }

    val canUndo: Boolean get() = stack.isNotEmpty()
}
