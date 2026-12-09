package com.ondevicellm.demo

import android.content.Context
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.EditText
import com.ondevicellm.polish.SwipeAction
import com.ondevicellm.polish.SwipeClassifier
import kotlin.math.abs

/**
 * A plain EditText that reports horizontal swipes. Right = polish, left = undo.
 *
 * Why not GestureDetector.onFling: the EditText also handles every move (cursor drag, text
 * selection, long press, scrolling), and a fling needs a fast flick at release. In practice most
 * swipes were eaten by the EditText or were too slow to count as a fling.
 *
 * Instead we track the finger ourselves in dispatchTouchEvent. As soon as the move is clearly
 * horizontal, we claim the gesture: the parent ScrollView is told not to steal it, and the
 * EditText gets a CANCEL so it stops moving the cursor or selecting. On release we decide by
 * distance and direction; speed only has to be a deliberate swipe, not a flick.
 */
class PolishEditText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : EditText(context, attrs) {

    var onSwipe: ((SwipeAction) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    // GUESS: tuned for a phone-width field. 48 dp is about a third of a thumb sweep.
    private val minDistancePx = 48 * density
    private val minVelocityPx = 150 * density

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var tracking = false
    private var claimed = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y; downTime = event.eventTime
                tracking = true; claimed = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> tracking = false // two fingers: pinch/zoom, not a swipe
            MotionEvent.ACTION_MOVE -> if (tracking && !claimed) {
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.5f) {
                    claimed = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    // Tell the EditText the touch is over, so it stops moving the cursor or selecting.
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                } else if (abs(dy) > touchSlop * 2 && abs(dy) > abs(dx)) {
                    tracking = false // vertical: let the field or page scroll
                }
            }
            MotionEvent.ACTION_UP -> if (tracking) {
                tracking = false
                if (claimed) {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    val seconds = ((event.eventTime - downTime).coerceAtLeast(1)) / 1000f
                    val action = SwipeClassifier.classify(dx, dy, dx / seconds, minDistancePx, minVelocityPx)
                    if (action != SwipeAction.NONE) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onSwipe?.invoke(action)
                    }
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> { tracking = false; claimed = false }
        }
        // Once claimed, the EditText already got its CANCEL; keep the rest of the gesture for us.
        if (claimed) return true
        return super.dispatchTouchEvent(event)
    }
}
