package io.github.yuxiximyxx.honortoolbox.libraryplus.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 拖柄图标（六点握把）：只作可拖动的视觉提示，手势挂在整行上。 */
val DragHandleIcon: ImageVector by lazy {
    ImageVector.Builder("DragHandle", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(9f, 5f)
            arcTo(2f, 2f, 0f, true, true, 9.01f, 5f)
            close()
            moveTo(15f, 5f)
            arcTo(2f, 2f, 0f, true, true, 15.01f, 5f)
            close()
            moveTo(9f, 12f)
            arcTo(2f, 2f, 0f, true, true, 9.01f, 12f)
            close()
            moveTo(15f, 12f)
            arcTo(2f, 2f, 0f, true, true, 15.01f, 12f)
            close()
            moveTo(9f, 19f)
            arcTo(2f, 2f, 0f, true, true, 9.01f, 19f)
            close()
            moveTo(15f, 19f)
            arcTo(2f, 2f, 0f, true, true, 15.01f, 19f)
            close()
        }
    }.build()
}

@Composable
fun DragHandle() {
    Icon(
        imageVector = DragHandleIcon,
        contentDescription = "拖动排序",
        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

/**
 * LazyColumn 长按拖拽重排状态（v1.11.8，文件夹排序改拖动时
 * 自实现，只用 foundation 手势、不引第三方库）：
 *
 * - 手势按行的稳定 key 挂（[Modifier.dragReorder]），重排
 *   过程中 key 不变、组合不重启手势；
 * - 拖动中被拖行的中心越过相邻行中心即回调 [onMove] 交换
 *   一次，调用方更新本地列表；被拖行用 graphicsLayer 按
 *   [offsetFor] 平移跟手，其余行靠 animateItem 平滑让位；
 * - 松手/取消回调一次 [onFinished]，调用方此时把本地列表
 *   落盘（松手落位即保存）。
 *
 * [currentIndexOf] 必须能从调用方的当前列表里按 key 查到
 * 下标，查不到返回 -1（该次拖动增量被忽略）。可拖行在
 * LazyColumn 里前面若有标题等固定项，用 [indexBase] 给出
 * 偏移、[itemCount] 给出可拖行总数，换算只在可拖区间内做。
 */
class DragReorderState<K> internal constructor(
    val listState: LazyListState,
    private val indexBase: Int,
    private val itemCount: () -> Int,
    private val currentIndexOf: (K) -> Int,
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    private val onFinished: () -> Unit,
) {
    var draggingKey by mutableStateOf<K?>(null)
        private set

    private var draggingDelta by mutableFloatStateOf(0f)

    fun isDragging(key: K): Boolean = draggingKey == key

    /** 被拖行当前的手指跟随偏移；非拖动行恒为 0。 */
    fun offsetFor(key: K): Float = if (draggingKey == key) draggingDelta else 0f

    internal fun start(key: K) {
        draggingKey = key
        draggingDelta = 0f
    }

    internal fun drag(deltaY: Float) {
        val key = draggingKey ?: return
        val from = currentIndexOf(key)
        if (from < 0) return
        draggingDelta += deltaY
        val fromLayout = from + indexBase
        val items = listState.layoutInfo.visibleItemsInfo
        val draggingItem = items.firstOrNull { it.index == fromLayout } ?: return
        val center = draggingItem.offset + draggingDelta + draggingItem.size / 2f
        val target = items.firstOrNull {
            it.index != fromLayout &&
                (it.index - indexBase) in 0 until itemCount() &&
                center >= it.offset && center < it.offset + it.size
        } ?: return
        onMove(from, target.index - indexBase)
        // 被拖行换到 target 槽位后，扣掉槽位差保持视觉位置连续
        draggingDelta -= (target.offset - draggingItem.offset).toFloat()
    }

    internal fun end() {
        if (draggingKey == null) return
        draggingKey = null
        draggingDelta = 0f
        onFinished()
    }
}

@Composable
fun <K> rememberDragReorderState(
    listState: LazyListState,
    indexBase: Int = 0,
    itemCount: () -> Int,
    currentIndexOf: (K) -> Int,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onFinished: () -> Unit,
): DragReorderState<K> = remember(listState) {
    DragReorderState(listState, indexBase, itemCount, currentIndexOf, onMove, onFinished)
}

/** 给一行挂长按拖拽手势；轻点等其余手势不消费、照常透传。 */
fun <K> Modifier.dragReorder(state: DragReorderState<K>, key: K): Modifier =
    pointerInput(state, key) {
        detectDragGesturesAfterLongPress(
            onDragStart = { state.start(key) },
            onDragEnd = { state.end() },
            onDragCancel = { state.end() },
            onDrag = { change, amount ->
                change.consume()
                state.drag(amount.y)
            },
        )
    }
