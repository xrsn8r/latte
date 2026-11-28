package app.latte.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import app.latte.ui.home.DragController

private class CoordsHolder {
    var coords: LayoutCoordinates? = null
}

/**
 * iOS icon gestures:
 *  - tap
 *  - long press (context menu), and if the finger then moves, a drag that enters jiggle mode
 *  - in jiggle mode, an immediate drag once past touch slop
 *
 * Once a drag starts it is handed to [DragController] via [onDragStart] with the pointer id and
 * root position; the root-level [dragTracker] follows the pointer from there, so the drag survives
 * this icon leaving composition.
 */
@Composable
fun Modifier.iconGestures(
    key: Any?,
    editMode: Boolean,
    onPressedChange: (Boolean) -> Unit = {},
    onTap: () -> Unit,
    onLongPress: (() -> Unit)?,
    onDragStart: ((PointerId, Offset) -> Unit)?,
): Modifier {
    val holder = remember { CoordsHolder() }
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val dragStart by rememberUpdatedState(onDragStart)
    val pressed by rememberUpdatedState(onPressedChange)
    val haptics = LocalHapticFeedback.current

    return this
        .onGloballyPositioned { holder.coords = it }
        .pointerInput(key, editMode) {
            val slop = viewConfiguration.touchSlop
            val longPressTimeout = viewConfiguration.longPressTimeoutMillis
            fun toRoot(local: Offset): Offset =
                holder.coords?.takeIf { it.isAttached }?.localToRoot(local) ?: local

            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                pressed(true)

                if (editMode) {
                    val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    pressed(false)
                    if (moved != null) {
                        dragStart?.invoke(moved.id, toRoot(moved.position))
                    } else {
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed) {
                            up.consume()
                            tap()
                        }
                    }
                    return@awaitEachGesture
                }

                var cancelled = false
                val up = withTimeoutOrNull(longPressTimeout) {
                    waitForUpOrCancellation().also { if (it == null) cancelled = true }
                }
                if (cancelled) {
                    pressed(false)
                    return@awaitEachGesture
                }
                if (up != null) {
                    pressed(false)
                    up.consume()
                    tap()
                    return@awaitEachGesture
                }

                // Long press.
                pressed(false)
                val lp = longPress
                if (lp == null && dragStart == null) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                lp?.invoke()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    val ds = dragStart
                    if (ds != null && (change.position - down.position).getDistance() > slop * 1.5f) {
                        change.consume()
                        ds(change.id, toRoot(change.position))
                        break
                    }
                    change.consume()
                }
            }
        }
}

/**
 * Installed once at the root: follows the pointer of an active drag in the Initial pass, so it
 * keeps working whichever composable started it, and blocks pagers/scrollers underneath.
 */
fun Modifier.dragTracker(drag: DragController): Modifier = pointerInput(drag) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val id = drag.pointerId ?: continue
            val change = event.changes.firstOrNull { it.id == id }
            if (change == null) {
                if (event.changes.none { it.pressed }) drag.end()
                continue
            }
            change.consume()
            if (change.pressed) drag.move(change.position) else drag.end()
        }
    }
}
