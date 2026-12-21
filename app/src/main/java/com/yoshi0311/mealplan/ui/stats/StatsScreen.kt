package com.yoshi0311.mealplan.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun StatsScreen(vm: StatsViewModel = hiltViewModel()) {
    val s by vm.stats.collectAsStateWithLifecycle()
    val mc = LocalMealColors.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("통계", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.shift(-1) }) { Icon(painterResource(R.drawable.ic_expand_more), contentDescription = "이전 달", modifier = Modifier.rotate(90f)) }
            Text("${s.month.year}년 ${s.month.monthValue}월", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            IconButton(onClick = { vm.shift(1) }) { Icon(painterResource(R.drawable.ic_expand_more), contentDescription = "다음 달", modifier = Modifier.rotate(-90f)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("외식", s.out, mc.out, Modifier.weight(1f))
            StatTile("집밥", s.home, mc.home, Modifier.weight(1f))
        }
        Text("많이 먹은 순", fontSize = 11.sp, color = mc.mute, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
        val max = s.top.firstOrNull()?.third ?: 1
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(s.top) { (name, isOut, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = 14.sp, color = if (isOut) mc.out else mc.home, modifier = Modifier.width(110.dp))
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(mc.cell)) {
                        Box(Modifier.fillMaxWidth(n.toFloat() / max).height(10.dp).clip(RoundedCornerShape(5.dp)).background(if (isOut) mc.out else mc.home))
                    }
                    Text("${n}회", fontSize = 12.sp, color = mc.mute, modifier = Modifier.padding(start = 8.dp).width(32.dp))
                }
            }
            if (s.top.isEmpty()) item { Text("이 달엔 먹은 기록이 없어요", color = mc.mute, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun StatTile(label: String, n: Int, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val mc = LocalMealColors.current
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(mc.cell).padding(14.dp)) {
        Text(label, fontSize = 11.sp, color = mc.mute)
        Text("${n}회", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
