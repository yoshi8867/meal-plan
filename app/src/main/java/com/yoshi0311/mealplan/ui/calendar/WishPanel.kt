package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.data.WISH_DATE
import com.yoshi0311.mealplan.ui.theme.LocalMealColors

/** 뭐먹 단추에 무작위로 뜨는 그림: 먹거리(food_*)와 가게 로고(logo_*). drawable-nodpi 의 webp */
val FOOD_ICONS = listOf(
    R.drawable.food_acai_bowl, R.drawable.food_bacon, R.drawable.food_bagel, R.drawable.food_baguette,
    R.drawable.food_bibimbap, R.drawable.food_bossam, R.drawable.food_brownie, R.drawable.food_bungeoppang,
    R.drawable.food_burger, R.drawable.food_cake, R.drawable.food_caramel_popcorn, R.drawable.food_cheese,
    R.drawable.food_chocolate, R.drawable.food_cookie, R.drawable.food_corn_dog, R.drawable.food_cupcake,
    R.drawable.food_donut, R.drawable.food_dumpling, R.drawable.food_french_toast, R.drawable.food_fried_chicken,
    R.drawable.food_fried_egg_dish, R.drawable.food_fries, R.drawable.food_gimbap_2, R.drawable.food_grilled_mackerel,
    R.drawable.food_ice_cream, R.drawable.food_jambon_beurre, R.drawable.food_jjajangmyeon, R.drawable.food_jjigae,
    R.drawable.food_pancake, R.drawable.food_pasta_dish, R.drawable.food_pho, R.drawable.food_pizza,
    R.drawable.food_ramen, R.drawable.food_salmon, R.drawable.food_salmon_sushi_2, R.drawable.food_samgyeopsal,
    R.drawable.food_samgyetang, R.drawable.food_sandwich, R.drawable.food_sausage, R.drawable.food_steak,
    R.drawable.food_strawberry, R.drawable.food_sushi, R.drawable.food_taco, R.drawable.food_tomato_pasta,
    R.drawable.food_tonkatsu, R.drawable.food_tteokbokki, R.drawable.food_turkey, R.drawable.food_wang_donkatsu,
    R.drawable.food_watermelon, R.drawable.food_yangnyeom_chicken, R.drawable.logo_baskin_robbins, R.drawable.logo_bbq,
    R.drawable.logo_bhc, R.drawable.logo_bonjuk, R.drawable.logo_burger_king, R.drawable.logo_cheogajip,
    R.drawable.logo_cuchara, R.drawable.logo_dunkin, R.drawable.logo_geujip_hodu, R.drawable.logo_gongcha,
    R.drawable.logo_heki, R.drawable.logo_isaac_toast, R.drawable.logo_kfc, R.drawable.logo_krispy_kreme,
    R.drawable.logo_kyochon, R.drawable.logo_matichina, R.drawable.logo_mcmorning, R.drawable.logo_miltonia_bakery,
    R.drawable.logo_moms_touch, R.drawable.logo_myungrang_hotdog, R.drawable.logo_old_ferry_donut, R.drawable.logo_original_pancake_house,
    R.drawable.logo_outback, R.drawable.logo_papa_johns, R.drawable.logo_paris_baguette, R.drawable.logo_pizza_hut,
    R.drawable.logo_popeyes, R.drawable.logo_salt_house, R.drawable.logo_samcheongdang, R.drawable.logo_scoff,
    R.drawable.logo_shake_shack, R.drawable.logo_subway, R.drawable.logo_taco_bell, R.drawable.logo_the_place,
    R.drawable.logo_waffle_university,
)

/**
 * 위시리스트 패널. 달력의 아래 주 자리에 뜬다. 카드를 길게 눌러 위 달력의 칸으로 끌어가면 그 날로 옮겨지고(목록에서 빠진다),
 * 달력 카드를 여기로 끌어오면 목록으로 돌아온다. 패널이나 "추가"를 누르면 목록 시트가 열려 넣고 고치고 지운다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WishPanel(cards: List<PlanCard>, drag: DragController, onOpen: () -> Unit, onPickToday: () -> Unit, modifier: Modifier = Modifier) {
    val mc = LocalMealColors.current
    val haptic = LocalHapticFeedback.current
    val target = drag.target?.date == WISH_DATE
    DisposableEffect(drag) { onDispose { drag.cellBounds.remove(WISH_CELL) } } // 닫힌 패널 자리가 놓을 곳으로 남지 않게
    Column(
        modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 4.dp)
            .dropCell(drag, WISH_DATE, Slot.LUNCH)
            .clip(RoundedCornerShape(12.dp)).background(if (target) mc.card else mc.cell)
            .then(if (target) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(enabled = !drag.active, onClick = onOpen)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("위시리스트", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("  ${cards.size}", fontSize = 11.sp, color = mc.mute)
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !drag.active, onClick = onPickToday).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_dice), contentDescription = null, tint = mc.mute, modifier = Modifier.size(15.dp))
                Text(" 오늘 뽑기", fontSize = 12.sp, color = mc.mute)
            }
            Text("+ 추가", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !drag.active, onClick = onOpen).padding(horizontal = 8.dp, vertical = 4.dp))
        }
        if (cards.isEmpty()) Text("먹고 싶은 메뉴를 추가해 두고, 길게 눌러 달력의 날짜로 끌어다 놓으세요.", fontSize = 12.sp, color = mc.mute)
        // 아래 여백은 오른쪽 아래 단추에 카드가 가리지 않게
        else FlowRow(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 84.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            cards.forEach { c -> MenuCard(c, Modifier.width(76.dp).dragCard(drag, c, haptic).alpha(if (c.id == drag.card?.id) 0.25f else 1f)) }
        }
    }
}
