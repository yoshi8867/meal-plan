package com.yoshi0311.mealplan.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import java.time.LocalDate

/** 외식 | 집밥 세그먼트 */
@Composable
fun OutSeg(isOut: Boolean, onChange: (Boolean) -> Unit) {
    val mc = LocalMealColors.current
    Row(Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, mc.line, RoundedCornerShape(10.dp))) {
        for ((v, label, color) in listOf(Triple(true, "외식", mc.out), Triple(false, "집밥", mc.home))) {
            val on = isOut == v
            Text(label, fontSize = 12.5.sp, color = if (on) Color.White else mc.mute, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier.background(if (on) color else Color.Transparent).clickable { onChange(v) }.padding(horizontal = 9.dp, vertical = 9.dp))
        }
    }
}

/** "외식 · 11.19 · 4회" 같은 요약 */
fun menuInfo(isOut: Boolean, count: Int, lastDate: String?): String = buildString {
    append(if (isOut) "외식" else "집밥")
    if (lastDate != null) { val d = LocalDate.parse(lastDate); append(" · ${d.monthValue}.${d.dayOfMonth} · ${count}회") }
}
