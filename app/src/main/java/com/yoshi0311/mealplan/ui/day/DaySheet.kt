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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import com.yoshi0311.mealplan.ui.common.FIELD_H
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
import com.yoshi0311.mealplan.data.WISH_DATE
import com.yoshi0311.mealplan.ui.calendar.DAY_NAMES
import com.yoshi0311.mealplan.ui.calendar.DragController
import com.yoshi0311.mealplan.ui.calendar.InsertLine
import com.yoshi0311.mealplan.ui.calendar.dragCard
import com.yoshi0311.mealplan.ui.calendar.rememberDragController
import com.yoshi0311.mealplan.ui.calendar.dropCell
import com.yoshi0311.mealplan.ui.calendar.slotName
import com.yoshi0311.mealplan.ui.common.OutSeg
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 그날 점심/저녁 칸(스크롤) + 자동완성 띠 + 입력 행(고정) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(date: LocalDate, cards: Map<String, List<PlanCard>>, vm: DayViewModel) {
    val mc = LocalMealColors.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = remember { FocusRequester() }
    val memoFocus = remember { FocusRequester() }
    var memoTapped by remember { mutableStateOf(false) }
    // 시트를 열 때는 키보드를 올리지 않는다(시트와 키보드가 따로 올라와 어색함). 카드 수정에 들어갈 때만 포커스
    // 메모만 있는 카드는 메모 입력창에 포커스
    LaunchedEffect(vm.editing?.id) { vm.editing?.let { if (it.menuId == null) memoTapped = true else focus.requestFocus() } }
    val drag = rememberDragController(mapOf(date.toString() to cards), vm::move)
    var origin by remember { mutableStateOf(Offset.Zero) }
    // 메모 버튼으로 열었을 때만 메모 입력창에 포커스(수정 진입으로 열린 경우는 이름 입력창에 둔다)
    ModalBottomSheet(onDismissRequest = vm::close, sheetState = sheet) {
        Box(Modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 12.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                // 카드가 많으면 이 부분만 스크롤. 아래 띠·입력 행은 제 높이를 지킨다
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    val wish = date.toString() == WISH_DATE // 먹고 싶은 것 목록: 끼니 구분 없이 한 칸
                    Text(if (wish) "먹고 싶은 것" else "${DAY_NAMES[date.dayOfWeek.value - 1]} ${date.monthValue}/${date.dayOfMonth}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    if (wish) SlotBox(date.toString(), Slot.LUNCH, cards[Slot.LUNCH].orEmpty(), drag, vm, label = null)
                    else for (slot in listOf(Slot.LUNCH, Slot.DINNER)) SlotBox(date.toString(), slot, cards[slot].orEmpty(), drag, vm)
                }

                Strip(vm)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutSeg(vm.isOut, vm::chooseOut)
                    // 수정 진입·칩 선택처럼 밖에서 글이 바뀌면 커서를 맨 끝으로
                    var tfv by remember { mutableStateOf(TextFieldValue(vm.query)) }
                    LaunchedEffect(vm.query) { if (tfv.text != vm.query) tfv = TextFieldValue(vm.query, TextRange(vm.query.length)) }
                    val nameIx = remember { MutableInteractionSource() }
                    BasicTextField(
                        value = tfv, onValueChange = { tfv = it; if (it.text != vm.query) vm.onQuery(it.text) }, singleLine = true,
                        textStyle = fieldStyle(), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), interactionSource = nameIx,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.submit() }),
                        modifier = Modifier.weight(1f).height(FIELD_H).focusRequester(focus),
                        decorationBox = { FieldBox(tfv.text, "메뉴 또는 식당", nameIx, it, trailing = if (vm.query.isNotEmpty() || vm.memo.isNotEmpty()) ({
                            IconButton(onClick = vm::clearInput, modifier = Modifier.size(32.dp)) { Icon(painterResource(R.drawable.ic_close), contentDescription = "입력 지우기", tint = mc.mute, modifier = Modifier.size(18.dp)) }
                        }) else null) },
                    )
                    IconButton(onClick = { memoTapped = !vm.memoOpen; vm.toggleMemo() }, modifier = Modifier.width(36.dp).height(FIELD_H)) {
                        Icon(painterResource(R.drawable.ic_sticky_note_2), contentDescription = "메모",
                            tint = if (vm.memoOpen || vm.memo.isNotBlank()) MaterialTheme.colorScheme.primary else mc.mute)
                    }
                    Button(onClick = vm::submit, enabled = vm.query.isNotBlank() || vm.memo.isNotBlank(), modifier = Modifier.height(FIELD_H)) { Text(if (vm.editing != null) "저장" else "추가") }
                }
                if (vm.memoOpen) {
                    LaunchedEffect(memoTapped) { if (memoTapped) { memoFocus.requestFocus(); memoTapped = false } }
                    val memoIx = remember { MutableInteractionSource() }
                    // 닫았다 다시 열어도 커서는 글 끝에
                    var mtfv by remember { mutableStateOf(TextFieldValue(vm.memo, TextRange(vm.memo.length))) }
                    LaunchedEffect(vm.memo) { if (mtfv.text != vm.memo) mtfv = TextFieldValue(vm.memo, TextRange(vm.memo.length)) }
                    BasicTextField(
                        value = mtfv, onValueChange = { mtfv = it; if (it.text != vm.memo) vm.onMemo(it.text) }, singleLine = true,
                        textStyle = fieldStyle(), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), interactionSource = memoIx,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { vm.submit() }),
                        modifier = Modifier.fillMaxWidth().height(FIELD_H).focusRequester(memoFocus),
                        decorationBox = { FieldBox(mtfv.text, "메모 (이 카드에만)", memoIx, it, trailing = if (vm.memo.isNotEmpty()) ({
                            IconButton(onClick = { vm.onMemo("") }, modifier = Modifier.size(32.dp)) { Icon(painterResource(R.drawable.ic_close), contentDescription = "메모 지우기", tint = mc.mute, modifier = Modifier.size(18.dp)) }
                        }) else null) },
                    )
                }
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

@Composable
private fun fieldStyle() = LocalTextStyle.current.merge(TextStyle(fontSize = 15.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface))

/** 테두리 입력창 겉모양. 기본 OutlinedTextField(56dp)보다 낮은 FIELD_H에 맞추려고 안쪽 세로 여백을 없앤다 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FieldBox(text: String, placeholder: String, interaction: MutableInteractionSource, inner: @Composable () -> Unit, trailing: (@Composable () -> Unit)? = null) =
    OutlinedTextFieldDefaults.DecorationBox(
        value = text, innerTextField = inner, enabled = true, singleLine = true, visualTransformation = VisualTransformation.None, interactionSource = interaction,
        placeholder = { Text(placeholder, fontSize = 15.sp, lineHeight = 20.sp) }, trailingIcon = trailing,
        contentPadding = PaddingValues(start = 12.dp, end = if (trailing != null) 0.dp else 12.dp),
    )

/** 점심 또는 저녁 칸: 카드 세로 목록 + 드롭 대상 */
@Composable
private fun SlotBox(date: String, slot: String, cards: List<PlanCard>, drag: DragController, vm: DayViewModel, label: String? = slotName(slot)) {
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
        if (label != null) Text(label, fontSize = 10.5.sp, color = mc.mute, modifier = Modifier.padding(horizontal = 4.dp))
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
        if (c.menuId == null) { Text(c.memo ?: "", fontSize = 14.sp, color = mc.memo, maxLines = 1, overflow = TextOverflow.Ellipsis); return@Row }
        Text(c.name, fontSize = 14.sp, color = if (c.isOut) mc.out else mc.home)
        c.memo?.let { Text(it, fontSize = 11.sp, color = mc.mute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).weight(1f)) }
    }
}

private val CHIP_H = 34.dp

/** 한 줄 띠: 수정 중이면 삭제·취소, 입력 중이면 자동완성, 비었으면 제안(ROADMAP 8) */
@Composable
private fun Strip(vm: DayViewModel) {
    val mc = LocalMealColors.current
    // 수정 중의 삭제·취소는 오른쪽에 붙인다
    LazyRow(Modifier.fillMaxWidth().height(CHIP_H), horizontalArrangement = Arrangement.spacedBy(6.dp, if (vm.editing != null) Alignment.End else Alignment.Start), verticalAlignment = Alignment.CenterVertically) {
        if (vm.editing != null) {
            item { Chip("삭제", color = mc.out, tintBorder = false) { vm.deleteEditing() } }
            item { Chip("수정 취소") { vm.cancelEdit() } }
        } else if (vm.query.isNotBlank() && !vm.showOld && !vm.rolled) {
            items(vm.hits, key = { it.id }) { m -> MenuChip(m, vm.stats[m.id], vm.picked?.id == m.id) { vm.pick(m) } }
            if (vm.hits.none { it.name.equals(vm.query.trim(), ignoreCase = true) }) item { Chip("+ \"${vm.query.trim()}\" 새로 등록") { vm.submit() } }
        } else {
            item { Chip("랜덤", color = MaterialTheme.colorScheme.primary) { vm.pickRandom() } }
            item { Chip("2주↑", color = if (vm.showOld) MaterialTheme.colorScheme.primary else null) { vm.showOldMenus() } }
            item { Chip("외식만", color = if (vm.filter == true) mc.out else null) { vm.toggleFilter(true) } }
            item { Chip("집밥만", color = if (vm.filter == false) mc.home else null) { vm.toggleFilter(false) } }
            if (vm.showOld) items(vm.hits, key = { it.id }) { m -> MenuChip(m, vm.stats[m.id], vm.picked?.id == m.id) { vm.pick(m) } }
            if (vm.showOld && vm.hits.isEmpty()) item { Text("해당하는 메뉴가 없습니다", fontSize = 12.5.sp, lineHeight = 16.sp, color = mc.mute) }
        }
    }
}

@Composable
private fun Chip(text: String, color: Color? = null, tintBorder: Boolean = true, onClick: () -> Unit) {
    val mc = LocalMealColors.current
    Box(Modifier.height(CHIP_H).clip(RoundedCornerShape(14.dp)).background(mc.cell).border(1.dp, color?.takeIf { tintBorder } ?: mc.line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 12.5.sp, lineHeight = 16.sp, color = color ?: MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MenuChip(m: Menu, stat: MenuStat?, selected: Boolean, onClick: () -> Unit) {
    val mc = LocalMealColors.current
    Box(Modifier.height(CHIP_H).clip(RoundedCornerShape(14.dp)).background(mc.cell).border(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else mc.line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(m.name, fontSize = 12.5.sp, lineHeight = 16.sp, color = if (m.isOut) mc.out else mc.home, modifier = Modifier.alignByBaseline())
        // 외식/집밥은 이름 색으로 구별. 먹은 적 있으면 마지막 날짜·횟수만
        if (stat != null && stat.lastDate != null) {
            // 1년 안이면 M/d, 그보다 오래됐으면 "1년", "2년"…
            val d = LocalDate.parse(stat.lastDate)
            val years = ChronoUnit.YEARS.between(d, LocalDate.now())
            Text("${if (years >= 1) "${years}년" else "${d.monthValue}/${d.dayOfMonth}"} · ${stat.count}회", fontSize = 10.5.sp, lineHeight = 16.sp, color = mc.mute, modifier = Modifier.alignByBaseline())
        }
      }
    }
}
