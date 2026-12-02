package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.ui.day.DaySheet
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import kotlinx.coroutines.launch
import java.time.LocalDate

private val DAY_NAMES = listOf("월", "화", "수", "목", "금", "토", "일")

/** 한 페이지 = 한 주 = 화면 절반. 두 주가 보이고 한 주씩 스냅 */
private val HalfPage = object : PageSize {
    override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int) = (availableSpace - pageSpacing) / 2
}

@Composable
fun CalendarScreen(vm: CalendarViewModel = hiltViewModel()) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val onDayClick: (LocalDate) -> Unit = vm::open
    vm.openDate?.let { d -> DaySheet(d, cards[d.toString()].orEmpty(), vm) }
    val pager = rememberPagerState(initialPage = WEEKS_BACK) { WEEKS_BACK + WEEKS_FWD + 1 }
    val scope = rememberCoroutineScope()
    val monthOf = vm.weekStart(pager.currentPage).plusDays(3)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("식단", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("  ${monthOf.monthValue}월", style = MaterialTheme.typography.bodySmall, color = LocalMealColors.current.mute)
                Box(Modifier.weight(1f))
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(WEEKS_BACK) } }) {
                    Icon(painterResource(R.drawable.ic_today), contentDescription = "오늘")
                }
            }
            VerticalPager(state = pager, pageSize = HalfPage, beyondViewportPageCount = 1, modifier = Modifier.weight(1f)) { page ->
                WeekPage(vm.weekStart(page), vm.thisMonday, vm.today, cards, onDayClick)
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onDayClick(vm.today) },
            icon = { Icon(painterResource(R.drawable.ic_casino), contentDescription = null) },
            text = { Text("뭐 먹지?") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
private fun WeekPage(start: LocalDate, thisMonday: LocalDate, today: LocalDate, cards: Map<String, Map<String, List<PlanCard>>>, onDayClick: (LocalDate) -> Unit) {
    val mc = LocalMealColors.current
    val label = when (start) {
        thisMonday -> "이번 주"; thisMonday.plusWeeks(1) -> "다음 주"; thisMonday.minusWeeks(1) -> "지난 주"
        else -> { val th = start.plusDays(3); "${th.monthValue}월 ${(th.dayOfMonth - 1) / 7 + 1}주" }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = if (start == thisMonday) MaterialTheme.colorScheme.primary else mc.mute, fontWeight = FontWeight.Medium)
            Text("${start.monthValue}.${start.dayOfMonth} – ${start.plusDays(6).monthValue}.${start.plusDays(6).dayOfMonth}", fontSize = 11.sp, color = mc.mute)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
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
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0..6) {
                    val d = start.plusDays(i.toLong())
                    DayCell(d, today, cards[d.toString()]?.get(slot).orEmpty(), Modifier.weight(1f).fillMaxSize(), onDayClick)
                }
            }
        }
        Box(Modifier.height(6.dp))
    }
}

@Composable
private fun DayCell(date: LocalDate, today: LocalDate, cards: List<PlanCard>, modifier: Modifier, onDayClick: (LocalDate) -> Unit) {
    val mc = LocalMealColors.current
    Column(
        modifier
            .alpha(if (date < today) 0.55f else 1f)
            .clip(RoundedCornerShape(7.dp))
            .background(if (date == today) mc.today else mc.cell)
            .clickable { onDayClick(date) }
            .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        cards.forEach { MenuCard(it) }
    }
}

/** 카드엔 이름만. 외식/집밥은 글자색 */
@Composable
fun MenuCard(card: PlanCard, modifier: Modifier = Modifier) {
    val mc = LocalMealColors.current
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(mc.card).padding(horizontal = 4.dp, vertical = 3.dp)) {
        Text(card.name, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = if (card.isOut) mc.out else mc.home, textAlign = TextAlign.Start)
    }
}
