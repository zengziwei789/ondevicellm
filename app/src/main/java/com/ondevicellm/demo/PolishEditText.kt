package com.ondevicellm.demo

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.EditText
import com.ondevicellm.polish.SwipeAction
import com.ondevicellm.polish.SwipeClassifier

/**
 * A plain EditText that reports horizontal swipes. Right = polish, left = undo.
 * Normal typing, tapping and selection keep working because every touch still goes to the
 * EditText; we only watch for a fast horizontal fling on top.
 */
class PolishEditText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : EditText(context, attrs) {

    var onSwipe: ((SwipeAction) -> Unit)? = null

    private val density = resources.displayMetrics.density
    // GUESS: 80dp and 600dp/s feel deliberate without being hard to hit. Tune on a real phone.
    private val minDistancePx = 80 * density
    private val minVelocityPx = 600 * density

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val start = e1 ?: return false
            val action = SwipeClassifier.classify(
                dx = e2.x - start.x,
                dy = e2.y - start.y,
                velocityX = velocityX,
                minDistancePx = minDistancePx,
                minVelocityPx = minVelocityPx,
            )
            if (action == SwipeAction.NONE) return false
            onSwipe?.invoke(action)
            return true
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        detector.onTouchEvent(event)
        return super.onTouchEvent(event)
    }
}
