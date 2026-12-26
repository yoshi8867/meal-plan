package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.data.WISH_DATE
import com.yoshi0311.mealplan.data.wishCol
import com.yoshi0311.mealplan.data.wishRow
import com.yoshi0311.mealplan.ui.day.DaySheet
import com.yoshi0311.mealplan.ui.day.DayViewModel
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import com.yoshi0311.mealplan.ui.update.UpdateViewModel
import java.time.LocalDate

@Composable
fun CalendarScreen(vm: CalendarViewModel = hiltViewModel(), day: DayViewModel = hiltViewModel(), update: UpdateViewModel = hiltViewModel()) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val drag = rememberDragController(cards, vm::move, wishPanel = true)
    day.openDate?.let { d -> DaySheet(d, cards[d.toString()].orEmpty(), day) }
    val pager = rememberPagerState(initialPage = WEEKS_BACK) { WEEKS_BACK + WEEKS_FWD + 1 }
    LaunchedEffect(Unit) { vm.refresh() } // 달력에 들어올 때마다 조용히 한 번 맞춘다
    // 위시리스트 패널: 단추를 눌러야 열린다. 열리면 아래 주를 덮어 달력은 한 주만 보인다(넘겨서 주를 맞춘다)
    var wishOpen by rememberSaveable { mutableStateOf(false) }
    var food by remember { mutableIntStateOf(foodDeck.next()) } // 단추의 먹거리 그림은 볼 때마다 바뀐다
    LifecycleResumeEffect(Unit) { vm.onResume(); update.onResume(); food = foodDeck.next(); onPauseOrDispose {} } // 자정을 넘겼으면 "오늘"을 옮긴다
    // 설치를 시도한 결과는 달력의 안내 띠로 보여 준다
    LaunchedEffect(update.result) { update.result?.let { vm.showNotice(it, 4000); update.resultShown() } }
    val monthOf = vm.weekStart(pager.currentPage).plusDays(3)
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    CompositionLocalProvider(LocalShowMemo provides vm.showMemo) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("뭐먹", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("  ${monthOf.monthValue}월", style = MaterialTheme.typography.bodySmall, color = LocalMealColors.current.mute)
                UpdateButton(update)
                SyncButton(vm)
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                // 한 주 = 화면 절반. 패널이 열려 한 주만 보일 때는 아래를 반만큼 비워 마지막 주도 위 칸까지 올라오게 한다
                val half = maxHeight / 2
                VerticalPager(state = pager, pageSize = PageSize.Fixed(half), contentPadding = PaddingValues(bottom = if (wishOpen) half else 0.dp),
                    beyondViewportPageCount = 1, userScrollEnabled = !drag.active, modifier = Modifier.fillMaxSize()) { page ->
                    WeekPage(vm.weekStart(page), vm.thisMonday, vm.today, cards, drag, day::open)
                }
                // 패널은 아래 주 위로 밀려 올라와 덮는다. 바탕을 깔아 밑의 주가 비치거나 눌리지 않게 한다
                androidx.compose.animation.AnimatedVisibility(wishOpen, Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f),
                    enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)), exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200))) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}) {
                        WishPanel(cards[WISH_DATE]?.get(Slot.LUNCH).orEmpty(), drag, onAdd = day::openWish, onEdit = day::openWishCard, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        FoodButton(food, if (wishOpen) "닫기" else "뭐먹", Modifier.align(Alignment.BottomEnd).padding(12.dp)) { wishOpen = !wishOpen; food = foodDeck.next() }
        // 휴지통: 패널이 열려 있고 카드를 끄는 동안에만 왼쪽 아래에 뜬다(평소에는 첫 열을 가리지 않게). 끌어다 놓으면 지운다
        if (wishOpen && drag.active) TrashButton(drag, Modifier.align(Alignment.BottomStart).padding(12.dp)) { vm.hint("카드를 길게 눌러 여기로 끌어오면 삭제됩니다") }
        // 드래그 안내 띠 / 옮긴 뒤 되돌리기
        val noticeText = when {
            drag.active -> drag.target?.let { t -> if (t.date == TRASH_DATE) "놓으면 삭제" else if (t.date == WISH_DATE) wishTargetText(cards[WISH_DATE]?.get(Slot.LUNCH).orEmpty(), t.index) else LocalDate.parse(t.date).let { d -> "${DAY_NAMES[d.dayOfWeek.value - 1]} ${d.dayOfMonth}일 · ${slotName(t.slot)} ${t.index + 1}번째" } } ?: "놓을 칸으로 끌어가세요"
            else -> vm.notice
        }
        if (noticeText != null) Notice(noticeText, if (!drag.active && vm.undo != null) vm::undoMove else null, Modifier.align(Alignment.TopCenter).padding(top = 48.dp))
        // 고스트 카드
        drag.card?.let { c ->
            val p = drag.pos - rootOrigin
            MenuCard(c, Modifier.offset { IntOffset(p.x.toInt() - 40.dp.roundToPx(), p.y.toInt() - 48.dp.roundToPx()) }.width(84.dp).rotate(-3f)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp)))
        }
    }
    }
}

/** 끄는 동안 띠에 보일 말: 왼쪽에서 몇째 열의 몇째 자리인지, 또는 새 열 */
private fun wishTargetText(wishes: List<PlanCard>, ord: Int): String {
    val cols = wishes.map { wishCol(it.ord) }.distinct().sorted()
    val i = cols.indexOf(wishCol(ord))
    return if (i < 0) "위시리스트 새 열" else "위시리스트 ${i + 1}열 ${wishRow(ord) + 1}번째"
}

/**
 * 위시리스트 패널을 여닫는 단추. 바탕 없이 먹거리 그림만 띄우고(그림 모양대로 그림자) 아래에 작은 글자 딱지를 단다.
 * 그림이 컬러라 단추 바탕색은 뺐다.
 */
@Composable
private fun FoodButton(icon: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val mc = LocalMealColors.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "위시리스트", role = Role.Button, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            // 그림자: 같은 그림을 검게 칠해 살짝 아래에 깐다(안드로이드 12부터는 흐리게)
            Image(painterResource(icon), contentDescription = null, colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.3f)),
                modifier = Modifier.size(56.dp).offset(y = 2.dp).blur(3.dp))
            Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(56.dp))
        }
        Text(label, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.offset(y = (-4).dp).clip(RoundedCornerShape(9.dp)).background(mc.card).border(1.dp, mc.line, RoundedCornerShape(9.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
    }
}

/** 휴지통. 카드를 끄는 동안 또렷해지고, 카드가 위에 오면 빨갛게 커진다 */
@Composable
private fun TrashButton(drag: DragController, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val mc = LocalMealColors.current
    val over = drag.target?.date == TRASH_DATE
    DisposableEffect(drag) { onDispose { drag.cellBounds.remove(TRASH_CELL) } } // 패널을 닫으면 놓을 곳에서도 뺀다
    val scale by animateFloatAsState(if (over) 1.25f else 1f, label = "trash")
    Box(
        modifier.size(56.dp).dropCell(drag, TRASH_DATE, "").scale(scale).clip(CircleShape)
            .background(if (over) mc.out else mc.card).border(1.dp, if (over || drag.active) mc.out else mc.line, CircleShape)
            .clickable(onClickLabel = "삭제 방법", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_delete), contentDescription = "휴지통", tint = if (over) Color.White else if (drag.active) mc.out else mc.mute, modifier = Modifier.size(26.dp))
    }
}

/**
 * 새 버전이 있을 때만 말풍선과 단추가 보인다(없으면 빈 자리만). 누르면 고친 것·용량을 보여 주고 받아서 설치한다.
 * 말풍선은 Material 3 의 꼬리 달린 툴팁을 단추 왼쪽에 계속 띄워 둔 것이다(다른 곳을 눌러도 안 사라지게 닫기 요청을 받지 않는다).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowScope.UpdateButton(vm: UpdateViewModel) {
    val r = vm.newRelease
    var ask by remember { mutableStateOf(false) }
    Spacer(Modifier.weight(1f))
    if (r == null) return
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start, 0.dp),
        tooltip = {
            PlainTooltip(
                caretShape = TooltipDefaults.caretShape(),
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.clickable(enabled = !vm.busy) { ask = true },
            ) { Text(r.message.ifBlank { UPDATE_MESSAGE }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        state = rememberTooltipState(initialIsVisible = true, isPersistent = true),
        onDismissRequest = {}, focusable = false, enableUserInput = false,
    ) {
        IconButton(onClick = { ask = true }, enabled = !vm.busy) {
            Icon(painterResource(R.drawable.ic_download), contentDescription = "새 버전 ${r.name} 업데이트", tint = MaterialTheme.colorScheme.primary)
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("새 버전 ${r.name}") },
        text = { Text(r.dialogText + "\n\n받아서 서명을 확인한 뒤 설치 화면을 띄웁니다. 식단·설정은 그대로 남습니다.") },
        confirmButton = { TextButton(onClick = { ask = false; vm.install() }) { Text("받아서 설치") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("나중에") } },
    )
}

/** update.json 에 message 가 없을 때 쓰는 말 */
private const val UPDATE_MESSAGE = "새 버전으로 업데이트 하세요ㅇ3ㅇ"

/** 지금 동기화. 도는 동안 아이콘이 돌고, 실패한 상태면 빨갛게 */
@Composable
private fun SyncButton(vm: CalendarViewModel) {
    val state by vm.syncState.collectAsStateWithLifecycle()
    val spin = rememberInfiniteTransition(label = "sync")
    val angle by spin.animateFloat(0f, -360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "angle")
    IconButton(onClick = vm::syncNow, enabled = !state.running) {
        Icon(painterResource(R.drawable.ic_sync), contentDescription = "동기화",
            tint = if (state.error != null) LocalMealColors.current.out else LocalContentColor.current,
            modifier = if (state.running) Modifier.rotate(angle) else Modifier)
    }
}

@Composable
fun Notice(text: String, onUndo: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.onSurface).padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.surface)
        if (onUndo != null) Text("되돌리기", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onUndo))
    }
}

@Composable
private fun WeekPage(start: LocalDate, thisMonday: LocalDate, today: LocalDate, cards: Map<String, Map<String, List<PlanCard>>>, drag: DragController, onDayClick: (LocalDate, String) -> Unit) {
    val mc = LocalMealColors.current
    val label = when (start) {
        thisMonday -> "이번 주"; thisMonday.plusWeeks(1) -> "다음 주"; thisMonday.minusWeeks(1) -> "지난 주"
        else -> { val th = start.plusDays(3); "${th.monthValue}월 ${(th.dayOfMonth - 1) / 7 + 1}주" }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = if (start == thisMonday) MaterialTheme.colorScheme.primary else mc.mute, fontWeight = FontWeight.Medium)
            // 12.1.-7. / 월이 바뀌면 12.29.-1.4.
            val end = start.plusDays(6)
            Text("${start.monthValue}.${start.dayOfMonth}.-${if (end.monthValue != start.monthValue) "${end.monthValue}." else ""}${end.dayOfMonth}.", fontSize = 11.sp, color = mc.mute)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            for (i in 0..6) {
                val d = start.plusDays(i.toLong())
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(DAY_NAMES[i], fontSize = 10.sp, color = mc.mute, lineHeight = 12.sp)
                    if (d == today) Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Text("${d.dayOfMonth}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimary, lineHeight = 13.sp)
                    } else Text("${d.dayOfMonth}", fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
                }
            }
        }
        for (slot in listOf(Slot.LUNCH, Slot.DINNER)) {
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                for (i in 0..6) {
                    val d = start.plusDays(i.toLong())
                    DayCell(d, slot, today, cards[d.toString()]?.get(slot).orEmpty(), drag, Modifier.weight(1f).fillMaxSize(), onDayClick)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun DayCell(date: LocalDate, slot: String, today: LocalDate, cards: List<PlanCard>, drag: DragController, modifier: Modifier, onDayClick: (LocalDate, String) -> Unit) {
    val mc = LocalMealColors.current
    val haptic = LocalHapticFeedback.current
    val key = date.toString()
    val target = drag.target?.takeIf { it.date == key && it.slot == slot }
    val dim = drag.active && target == null
    Column(
        modifier
            .dropCell(drag, key, slot)
            .alpha(if (date < today && !drag.active) 0.55f else if (dim) 0.6f else 1f)
            .clip(RoundedCornerShape(7.dp))
            .background(if (target != null) mc.card else if (date == today) mc.today else mc.cell)
            .then(if (target != null) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(7.dp)) else Modifier)
            .clickable(enabled = !drag.active) { onDayClick(date, slot) }
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val others = cards.filter { it.id != drag.card?.id }
        cards.forEachIndexed { _, c ->
            val lifted = c.id == drag.card?.id
            if (target != null && others.indexOf(c) == target.index && !lifted) InsertLine()
            MenuCard(c, Modifier.dragCard(drag, c, haptic).alpha(if (lifted) 0.25f else 1f))
        }
        if (target != null && target.index >= others.size) InsertLine()
    }
}

@Composable
fun InsertLine() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
}

/** 설정 "카드에 메모 보이기". true = 이름 아래 메모 글, false = 우상단 말풍선 */
val LocalShowMemo = compositionLocalOf { true }

/** 카드엔 이름만. 외식/집밥은 글자색 */
@Composable
fun MenuCard(card: PlanCard, modifier: Modifier = Modifier) {
    val mc = LocalMealColors.current
    val showMemo = LocalShowMemo.current
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(mc.card).padding(horizontal = 2.dp, vertical = 2.dp)) {
        val color = if (card.isOut) mc.out else mc.home
        val style = LocalTextStyle.current.merge(TextStyle(fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = (-0.3).sp))
        if (card.menuId == null) Text(card.memo ?: "", style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, color = mc.memo) // 메모만 있는 카드
        else if (card.memo == null) Text(card.name, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, color = color)
        else if (showMemo) Column { // 이름 2줄… 아래 메모 2줄…
            Text(card.name, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, color = color)
            Text(card.memo, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, color = mc.memo)
        } else {
            // 메모가 있으면 우상단에 말풍선. 첫 줄만 말풍선 폭만큼 짧게 끊고 둘째 줄은 카드 폭을 다 쓴다
            BoxWithConstraints {
                val measurer = rememberTextMeasurer()
                val firstWidth = (constraints.maxWidth - with(LocalDensity.current) { 13.dp.roundToPx() }).coerceAtLeast(0)
                val cut = remember(card.name, firstWidth, style) {
                    measurer.measure(card.name, style, constraints = Constraints(maxWidth = firstWidth)).getLineEnd(0, visibleEnd = true).coerceAtLeast(1)
                }
                val rest = card.name.substring(cut).trimStart()
                Column {
                    Text(card.name.substring(0, cut), style = style, maxLines = 1, softWrap = false, color = color)
                    if (rest.isNotEmpty()) Text(rest, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
                }
            }
            Icon(painterResource(R.drawable.ic_memo_bubble), contentDescription = "메모 있음", tint = mc.mute,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp).size(11.dp))
        }
    }
}
