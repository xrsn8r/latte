package app.latte.ui.overlay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.data.AppItem
import app.latte.data.FolderItem
import app.latte.ui.LocalMetrics
import app.latte.ui.LocalVm
import app.latte.ui.components.AppIconImage
import app.latte.ui.components.FolderIconView
import kotlin.math.roundToInt

/** The icon under the user's finger while dragging. */
@Composable
fun DragLayer() {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val session = vm.drag.session ?: return
    val byKey by vm.appsByKey.collectAsStateWithLifecycle()
    val drop = vm.drag.dropAnimation
    val merging = drop != null && vm.drag.mergeTargetId != null
    val scale by animateFloatAsState(
        targetValue = when {
            merging -> 0.45f
            drop != null -> 1f
            else -> 1.12f
        },
        label = "dragScale",
    )
    val pos = drop?.value ?: (vm.drag.pointer - session.grabOffset)
    Box(
        Modifier
            .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
            .size(m.iconSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (merging) 0.8f else 1f
            },
    ) {
        when (val item = session.item) {
            is AppItem -> AppIconImage(byKey[item.appKey], m.iconSize)
            is FolderItem -> FolderIconView(item.apps, m.iconSize, wallpaperOnly = false)
        }
    }
}
