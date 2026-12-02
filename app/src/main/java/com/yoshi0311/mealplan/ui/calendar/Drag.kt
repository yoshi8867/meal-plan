package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.yoshi0311.mealplan.data.PlanCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 놓을 자리: 날짜·끼니·그 칸 안 index */
data class DropTarget(val date: String, val slot: String, val index: Int)

/**
 * 롱탭 드래그 한 벌. 격자와 시트가 각자 하나씩 가짐.
 * 칸·카드가 onGloballyPositioned로 root 좌표를 등록하고, 손가락 root 좌표로 칸 → 카드 중점 비교로 index를 구한다.
 */
class DragController(private val scope: CoroutineScope, private val onDrop: suspend (PlanCard, DropTarget) -> Unit) {
    val cellBounds = mutableStateMapOf<Pair<String, String>, Rect>()
    val cardBounds = mutableStateMapOf<Int, Rect>()
    /** (date, slot) -> 카드들. 화면이 매 컴포지션마다 넣어줌 */
    var cards: Map<String, Map<String, List<PlanCard>>> = emptyMap()

    var card by mutableStateOf<PlanCard?>(null); private set
    var pos by mutableStateOf(Offset.Zero); private set
    var target by mutableStateOf<DropTarget?>(null); private set
    val active get() = card != null

    fun start(c: PlanCard, p: Offset) { card = c; pos = p; target = compute() }
    fun move(p: Offset) { pos = p; target = compute() }
    fun cancel() { card = null; target = null }
    fun end() {
        val c = card; val t = target
        cancel()
        if (c != null && t != null) scope.launch { onDrop(c, t) }
    }

    private fun compute(): DropTarget? {
        val c = card ?: return null
        val (key, _) = cellBounds.entries.firstOrNull { it.value.contains(pos) } ?: return null
        val others = cards[key.first]?.get(key.second).orEmpty().filter { it.id != c.id }
        val index = others.count { o -> (cardBounds[o.id]?.center?.y ?: Float.MAX_VALUE) < pos.y }
        return DropTarget(key.first, key.second, index)
    }
}

/** 카드에 붙이는 modifier: 위치 등록 + 롱탭 드래그 */
fun Modifier.dragCard(ctrl: DragController, card: PlanCard, haptic: HapticFeedback): Modifier = this
    .onGloballyPositioned { ctrl.cardBounds[card.id] = it.boundsInRoot() }
    .pointerInput(card.id, ctrl) {
        detectDragGesturesAfterLongPress(
            onDragStart = { o ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ctrl.start(card, (ctrl.cardBounds[card.id]?.topLeft ?: Offset.Zero) + o)
            },
            onDrag = { ch, d -> ch.consume(); ctrl.move(ctrl.pos + d) },
            onDragEnd = { ctrl.end() },
            onDragCancel = { ctrl.cancel() },
        )
    }

/** 칸에 붙이는 modifier: 위치 등록 */
fun Modifier.dropCell(ctrl: DragController, date: String, slot: String): Modifier =
    onGloballyPositioned { ctrl.cellBounds[date to slot] = it.boundsInRoot() }
