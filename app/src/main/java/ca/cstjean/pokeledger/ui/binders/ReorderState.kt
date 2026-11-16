package ca.cstjean.pokeledger.ui.binders

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Drag-to-reorder for a [LazyGridState] whose items have stable keys. The dragged row follows the finger
 * ([offsetY]); when its centre passes over a neighbour, [onMove] swaps them in the caller's list and the
 * offset is corrected so the row stays under the finger. Nothing is saved here: the caller owns the order.
 */
@Stable
class ReorderState(
    private val listState: LazyGridState,
    private val onMove: (from: Int, to: Int) -> Unit
) {
    var draggedKey: Any? by mutableStateOf(null)
        private set

    var offsetY: Float by mutableFloatStateOf(0f)
        private set

    var offsetX: Float by mutableFloatStateOf(0f)
        private set

    // After a move the list needs a frame to show the new order: no second move before that.
    private var expectedIndex: Int? = null

    fun start(key: Any) {
        draggedKey = key
        offsetX = 0f
        offsetY = 0f
        expectedIndex = null
    }

    fun drag(deltaX: Float, deltaY: Float) {
        if (draggedKey == null) return
        offsetX += deltaX
        offsetY += deltaY
        swapIfNeeded()
    }

    /** The list scrolled by [delta] pixels under the finger: the row has to follow it. */
    fun scrolled(delta: Float) {
        if (draggedKey == null) return
        offsetY += delta
        swapIfNeeded()
    }

    fun stop() {
        draggedKey = null
        offsetX = 0f
        offsetY = 0f
        expectedIndex = null
    }

    /** Pixels to scroll to keep the dragged row in view: negative near the top, positive near the bottom. */
    @Suppress("ReturnCount") // Guard clauses.
    fun edgeScroll(): Float {
        val key = draggedKey ?: return 0f
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return 0f
        val top = item.offset.y + offsetY
        val bottom = top + item.size.height
        val margin = item.size.height / EDGE_FRACTION
        return when {
            top < info.viewportStartOffset + margin -> -SCROLL_STEP
            bottom > info.viewportEndOffset - margin -> SCROLL_STEP
            else -> 0f
        }
    }

    @Suppress("ReturnCount") // Guard clauses.
    private fun swapIfNeeded() {
        val key = draggedKey ?: return
        val items = listState.layoutInfo.visibleItemsInfo
        val current = items.firstOrNull { it.key == key } ?: return
        expectedIndex?.let { expected ->
            if (current.index != expected) return
            expectedIndex = null
        }
        val centre = current.offset.y + current.size.height / 2f + offsetY
        val centreX = current.offset.x + current.size.width / 2f + offsetX
        val target = items.firstOrNull {
            it.key != key && centre >= it.offset.y && centre <= it.offset.y + it.size.height &&
                centreX >= it.offset.x && centreX <= it.offset.x + it.size.width
        } ?: return
        onMove(current.index, target.index)
        expectedIndex = target.index
        offsetX += current.offset.x - target.offset.x
        offsetY += current.offset.y - target.offset.y
    }

    private companion object {
        const val EDGE_FRACTION = 2f
        const val SCROLL_STEP = 24f
    }
}
