package com.yoshi0311.mealplan.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.Menu
import com.yoshi0311.mealplan.data.MenuStat
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.ui.calendar.CalendarViewModel
import com.yoshi0311.mealplan.ui.calendar.DAY_NAMES
import com.yoshi0311.mealplan.ui.calendar.DragController
import com.yoshi0311.mealplan.ui.calendar.InsertLine
import com.yoshi0311.mealplan.ui.calendar.dragCard
import com.yoshi0311.mealplan.ui.calendar.dropCell
import com.yoshi0311.mealplan.ui.calendar.slotName
import com.yoshi0311.mealplan.ui.common.OutSeg
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import java.time.LocalDate

/** 그날 점심/저녁 칸 + 자동완성 띠 + 입력 행. 키보드가 올라와도 짧게 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(date: LocalDate, cards: Map<String, List<PlanCard>>, vm: CalendarViewModel) {
    val mc = LocalMealColors.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val drag = vm.sheetDrag
    drag.cards = mapOf(date.toString() to cards)
    var origin by remember { mutableStateOf(Offset.Zero) }

    ModalBottomSheet(onDismissRequest = vm::close, sheetState = sheet) {
        Box(Modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 12.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("${DAY_NAMES[date.dayOfWeek.value - 1]} ${date.monthValue}.${date.dayOfMonth}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                for (slot in listOf(Slot.LUNCH, Slot.DINNER)) SlotBox(date.toString(), slot, cards[slot].orEmpty(), drag, vm)

                Strip(vm)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutSeg(vm.isOut, vm::chooseOut)
                    // 수정 진입·칩 선택처럼 밖에서 글이 바뀌면 커서를 맨 끝으로
                    var tfv by remember { mutableStateOf(TextFieldValue(vm.query)) }
                    LaunchedEffect(vm.query) { if (tfv.text != vm.query) tfv = TextFieldValue(vm.query, TextRange(vm.query.length)) }
                    OutlinedTextField(
                        value = tfv, onValueChange = { tfv = it; vm.onQuery(it.text) }, singleLine = true,
                        placeholder = { Text("메뉴 또는 식당") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.submit() }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    IconButton(onClick = vm::toggleMemo, modifier = Modifier.width(36.dp)) {
                        Icon(painterResource(R.drawable.ic_sticky_note_2), contentDescription = "메모",
                            tint = if (vm.memoOpen || vm.memo.isNotBlank()) MaterialTheme.colorScheme.primary else mc.mute)
                    }
                    Button(onClick = vm::submit, enabled = vm.query.isNotBlank()) { Text(if (vm.editing != null) "저장" else "추가") }
                }
                if (vm.memoOpen) OutlinedTextField(
                    value = vm.memo, onValueChange = vm::onMemo, singleLine = true, placeholder = { Text("메모 (이 카드에만)") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { vm.submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 고스트 카드 (시트 안)
            drag.card?.let { c ->
                val p = drag.pos - origin
                CardRow(c, false, Modifier.offset { IntOffset(p.x.toInt() - 60.dp.roundToPx(), p.y.toInt() - 50.dp.roundToPx()) }.width(200.dp).rotate(-2f)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)), null)
            }
        }
    }
}

/** 점심 또는 저녁 칸: 카드 세로 목록 + 드롭 대상 */
@Composable
private fun SlotBox(date: String, slot: String, cards: List<PlanCard>, drag: DragController, vm: CalendarViewModel) {
    val mc = LocalMealColors.current
    val haptic = LocalHapticFeedback.current
    val target = drag.target?.takeIf { it.date == date && it.slot == slot }
    val others = cards.filter { it.id != drag.card?.id }
    val chosen = vm.targetSlot == slot && vm.editing == null
    Column(
        Modifier.fillMaxWidth().dropCell(drag, date, slot).clip(RoundedCornerShape(12.dp)).background(if (target != null) mc.today else mc.cell)
            .then(if (target != null || chosen) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
            .clickable { vm.chooseSlot(slot) }
            .padding(6.dp).defaultMinSize(minHeight = 40.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(slotName(slot), fontSize = 10.5.sp, color = mc.mute, modifier = Modifier.padding(horizontal = 4.dp))
        cards.forEach { c ->
            val lifted = c.id == drag.card?.id
            if (target != null && !lifted && others.indexOf(c) == target.index) InsertLine()
            CardRow(c, vm.editing?.id == c.id, Modifier.dragCard(drag, c, haptic).alpha(if (lifted) 0.25f else 1f)) { if (vm.editing?.id == c.id) vm.cancelEdit() else vm.startEdit(c) }
        }
        if (target != null && target.index >= others.size) InsertLine()
    }
}

@Composable
private fun CardRow(c: PlanCard, editing: Boolean, modifier: Modifier, onClick: (() -> Unit)?) {
    val mc = LocalMealColors.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(mc.card)
            .then(if (editing) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(c.name, fontSize = 14.sp, color = if (c.isOut) mc.out else mc.home)
        c.memo?.let { Text(it, fontSize = 11.sp, color = mc.mute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).weight(1f)) }
    }
}

/** 한 줄 띠: 수정 중이면 삭제·취소, 입력 중이면 자동완성, 비었으면 제안(ROADMAP 8) */
@Composable
private fun Strip(vm: CalendarViewModel) {
    val mc = LocalMealColors.current
    LazyRow(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (vm.editing != null) {
            item { Chip("삭제", color = mc.out) { vm.deleteEditing() } }
            item { Chip("수정 취소") { vm.cancelEdit() } }
        } else if (vm.query.isNotBlank()) {
            items(vm.hits, key = { it.id }) { m -> MenuChip(m, vm.stats[m.id]) { vm.pick(m) } }
            if (vm.hits.none { it.name.equals(vm.query.trim(), ignoreCase = true) }) item { Chip("+ \"${vm.query.trim()}\" 새로 등록") { vm.submit() } }
        } else {
            item { Chip("하나 뽑기", color = MaterialTheme.colorScheme.primary) { vm.pickRandom() } }
            item { Chip("2주 안 먹은 것", color = if (vm.showOld) MaterialTheme.colorScheme.primary else null) { vm.showOldMenus() } }
            item { Chip("외식만", color = if (vm.filter == true) mc.out else null) { vm.toggleFilter(true) } }
            item { Chip("집밥만", color = if (vm.filter == false) mc.home else null) { vm.toggleFilter(false) } }
            if (vm.showOld) items(vm.hits, key = { it.id }) { m -> MenuChip(m, vm.stats[m.id]) { vm.pick(m) } }
        }
    }
}

@Composable
private fun Chip(text: String, color: Color? = null, onClick: () -> Unit) {
    val mc = LocalMealColors.current
    Text(text, fontSize = 12.5.sp, color = color ?: MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(mc.cell).border(1.dp, color ?: mc.line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 7.dp))
}

@Composable
private fun MenuChip(m: Menu, stat: MenuStat?, onClick: () -> Unit) {
    val mc = LocalMealColors.current
    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(mc.cell).border(1.dp, mc.line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(m.name, fontSize = 12.5.sp, color = if (m.isOut) mc.out else mc.home)
        val info = buildString {
            append(if (m.isOut) "외식" else "집밥")
            if (stat != null && stat.lastDate != null) { val d = LocalDate.parse(stat.lastDate); append(" · ${d.monthValue}.${d.dayOfMonth} · ${stat.count}회") }
        }
        Text(info, fontSize = 10.5.sp, color = mc.mute)
    }
}
