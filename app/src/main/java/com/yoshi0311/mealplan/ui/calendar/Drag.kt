package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.data.WISH_DATE
import com.yoshi0311.mealplan.data.wishCol
import com.yoshi0311.mealplan.data.wishNewColumnOrd
import com.yoshi0311.mealplan.data.wishOrd

val WISH_CELL = WISH_DATE to Slot.LUNCH

/** 휴지통: 날짜가 아닌 약속된 이름의 칸. 여기에 놓으면 카드를 지운다 */
const val TRASH_DATE = "trash"
val TRASH_CELL = TRASH_DATE to ""

/** 놓을 자리: 날짜·끼니·그 칸 안 index */
data class DropTarget(val date: String, val slot: String, val index: Int)

/**
 * 롱탭 드래그 한 벌. 화면 좌표를 다루므로 화면이 갖는다([rememberDragController]). 격자와 시트가 각자 하나씩.
 * 칸·카드가 onGloballyPositioned로 root 좌표를 등록하고, 손가락 root 좌표로 칸 → 카드 중점 비교로 index를 구한다.
 * 놓으면 어디에 놓였는지만 [onDrop] 으로 뷰모델에 알린다.
 */
class DragController(private val wishPanel: Boolean = false) {
    val cellBounds = mutableStateMapOf<Pair<String, String>, Rect>()
    val cardBounds = mutableStateMapOf<Int, Rect>()
    /** 위시리스트 패널의 열(열 번호 -> 화면에 보이는 자리). 열 사이 틈([colGap])은 왼쪽 열로 친다 */
    val colBounds = mutableStateMapOf<Int, Rect>()
    var colGap = 0f
    /** (date, slot) -> 카드들 */
    var cards: Map<String, Map<String, List<PlanCard>>> = emptyMap()
    var onDrop: (PlanCard, DropTarget) -> Unit = { _, _ -> }

    var card by mutableStateOf<PlanCard?>(null); private set
    var pos by mutableStateOf(Offset.Zero); private set
    var target by mutableStateOf<DropTarget?>(null); private set
    val active get() = card != null

    fun start(c: PlanCard, p: Offset) { card = c; pos = p; target = compute() }
    fun move(p: Offset) { pos = p; target = compute() }
    /** 손가락은 그대로인데 밑의 목록이 스크롤됐을 때 놓을 자리를 다시 구한다 */
    fun refresh() { if (active) target = compute() }
    fun cancel() { card = null; target = null }
    fun end() {
        val c = card; val t = target
        cancel()
        if (c != null && t != null) onDrop(c, t)
    }

    private fun compute(): DropTarget? {
        val c = card ?: return null
        if (cellBounds[TRASH_CELL]?.contains(pos) == true) return DropTarget(TRASH_DATE, "", 0) // 휴지통은 패널 위에 떠 있어 가장 먼저 본다
        // 달력의 위시리스트 패널(wishPanel)은 아래쪽을 덮으므로 먼저 본다. 손가락이 있는 열 → 그 열 안에서 위에 있는 카드 수.
        // 어느 열에도 닿지 않으면(맨 오른쪽 빈 자리) 새 열을 만든다. index 는 열과 순서를 담은 ord 다
        if (wishPanel && cellBounds[WISH_CELL]?.contains(pos) == true) {
            val others = cards[WISH_DATE]?.get(Slot.LUNCH).orEmpty().filter { it.id != c.id }
            val all = if (c.date == WISH_DATE) others + c else others
            val col = all.map { wishCol(it.ord) }.distinct().sorted().firstOrNull { k -> colBounds[k]?.let { b -> b.width > 0f && pos.x < b.right + colGap } == true }
                ?: return DropTarget(WISH_DATE, Slot.LUNCH, wishNewColumnOrd(all.map { it.ord }))
            val row = others.count { o -> wishCol(o.ord) == col && (cardBounds[o.id]?.center?.y ?: Float.MAX_VALUE) < pos.y }
            return DropTarget(WISH_DATE, Slot.LUNCH, wishOrd(col, row))
        }
        val (key, _) = cellBounds.entries.firstOrNull { it.value.contains(pos) } ?: return null
        val others = cards[key.first]?.get(key.second).orEmpty().filter { it.id != c.id }
        val index = others.count { o -> (cardBounds[o.id]?.center?.y ?: Float.MAX_VALUE) < pos.y }
        return DropTarget(key.first, key.second, index)
    }
}

/** 화면에 보이는 카드와 놓았을 때 할 일을 컴포지션이 끝날 때마다 맞춰 둔다 */
@Composable
fun rememberDragController(cards: Map<String, Map<String, List<PlanCard>>>, onDrop: (PlanCard, DropTarget) -> Unit, wishPanel: Boolean = false): DragController {
    val ctrl = remember { DragController(wishPanel) }
    SideEffect { ctrl.cards = cards; ctrl.onDrop = onDrop }
    return ctrl
}

/** 카드에 붙이는 modifier: 위치 등록 + 롱탭 드래그 */
fun Modifier.dragCard(ctrl: DragController, card: PlanCard, haptic: HapticFeedback): Modifier = this
    // 스크롤로 가려진 카드도 제 자리를 알 수 있게 잘리지 않은 자리를 적는다
    .onGloballyPositioned { ctrl.cardBounds[card.id] = Rect(it.positionInRoot(), it.size.toSize()) }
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
