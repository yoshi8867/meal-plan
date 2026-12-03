package com.yoshi0311.mealplan.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import java.time.LocalDate

/** 입력 행에 나란히 놓이는 것들(세그먼트·입력창·버튼)의 공통 높이 */
val FIELD_H = 44.dp

/** 외식 | 집밥 세그먼트 */
@Composable
fun OutSeg(isOut: Boolean, onChange: (Boolean) -> Unit) {
    val mc = LocalMealColors.current
    Row(Modifier.height(FIELD_H).clip(RoundedCornerShape(10.dp)).border(1.dp, mc.line, RoundedCornerShape(10.dp))) {
        for ((v, label, color) in listOf(Triple(true, "외식", mc.out), Triple(false, "집밥", mc.home))) {
            val on = isOut == v
            Box(Modifier.fillMaxHeight().background(if (on) color else Color.Transparent).clickable { onChange(v) }.padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                Text(label, fontSize = 12.5.sp, lineHeight = 16.sp, color = if (on) Color.White else mc.mute, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

/** "외식 · 11.19 · 4회" 같은 요약 */
fun menuInfo(isOut: Boolean, count: Int, lastDate: String?): String = buildString {
    append(if (isOut) "외식" else "집밥")
    if (lastDate != null) { val d = LocalDate.parse(lastDate); append(" · ${d.monthValue}.${d.dayOfMonth} · ${count}회") }
}
