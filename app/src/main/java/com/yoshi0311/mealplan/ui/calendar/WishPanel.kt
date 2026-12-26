package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.data.WISH_DATE
import com.yoshi0311.mealplan.data.wishCol
import com.yoshi0311.mealplan.data.wishRow
import com.yoshi0311.mealplan.ui.theme.LocalMealColors

/** 뭐먹 단추에 무작위로 뜨는 그림: 먹거리(food_*)와 가게 로고(logo_*). drawable-nodpi 의 webp */
val FOOD_ICONS = listOf(
    R.drawable.food_acai_bowl, R.drawable.food_bacon, R.drawable.food_bagel, R.drawable.food_baguette,
    R.drawable.food_bibimbap, R.drawable.food_bossam, R.drawable.food_brownie, R.drawable.food_bungeoppang,
    R.drawable.food_burger, R.drawable.food_cake, R.drawable.food_caramel_popcorn, R.drawable.food_cheese,
    R.drawable.food_chocolate, R.drawable.food_cookie, R.drawable.food_corn_dog, R.drawable.food_cupcake,
    R.drawable.food_donut, R.drawable.food_dumpling, R.drawable.food_french_toast, R.drawable.food_fried_chicken,
    R.drawable.food_fried_egg_dish, R.drawable.food_fries, R.drawable.food_gimbap_2, R.drawable.food_grilled_mackerel,
    R.drawable.food_hotteok, R.drawable.food_ice_cream, R.drawable.food_jambon_beurre, R.drawable.food_jjajangmyeon,
    R.drawable.food_jjigae, R.drawable.food_kkwabaegi, R.drawable.food_pancake, R.drawable.food_patbingsu,
    R.drawable.food_pho, R.drawable.food_pizza, R.drawable.food_ramen, R.drawable.food_roasted_sweet_potato,
    R.drawable.food_salmon, R.drawable.food_salmon_sushi_2, R.drawable.food_salt_bread, R.drawable.food_samgyeopsal,
    R.drawable.food_samgyetang, R.drawable.food_sandwich, R.drawable.food_sausage, R.drawable.food_steak,
    R.drawable.food_strawberry, R.drawable.food_sushi, R.drawable.food_taco, R.drawable.food_takoyaki,
    R.drawable.food_tonkatsu, R.drawable.food_tteokbokki, R.drawable.food_turkey, R.drawable.food_wang_donkatsu,
    R.drawable.food_watermelon, R.drawable.food_yangnyeom_chicken, R.drawable.logo_auntie_annes, R.drawable.logo_baeknyeon_samgyetang,
    R.drawable.logo_baskin_robbins, R.drawable.logo_bbq, R.drawable.logo_bhc, R.drawable.logo_bonjuk,
    R.drawable.logo_burger_king, R.drawable.logo_cheogajip, R.drawable.logo_cuchara, R.drawable.logo_dunkin,
    R.drawable.logo_geujip_hodu, R.drawable.logo_gongcha, R.drawable.logo_heki, R.drawable.logo_ihwa_samgyetang,
    R.drawable.logo_isaac_toast, R.drawable.logo_kfc, R.drawable.logo_krispy_kreme, R.drawable.logo_kyochon,
    R.drawable.logo_matichina, R.drawable.logo_mcmorning, R.drawable.logo_miltonia_bakery, R.drawable.logo_moms_touch,
    R.drawable.logo_myungrang_hotdog, R.drawable.logo_no_more_pizza, R.drawable.logo_old_ferry_donut, R.drawable.logo_original_pancake_house,
    R.drawable.logo_outback, R.drawable.logo_papa_johns, R.drawable.logo_paris_baguette, R.drawable.logo_pizza_hut,
    R.drawable.logo_popeyes, R.drawable.logo_salt_house, R.drawable.logo_samcheongdang, R.drawable.logo_scoff,
    R.drawable.logo_seventh_street_pizza, R.drawable.logo_shake_shack, R.drawable.logo_subway, R.drawable.logo_taco_bell,
    R.drawable.logo_the_place, R.drawable.logo_waffle_university,
)

/** 한 화면에 보이는 열 수 */
private const val WISH_COLUMNS = 5
private val COL_GAP = 4.dp

/**
 * 위시리스트 패널. 달력의 아래 주 자리에 뜬다. 카드는 열로 나뉘어 열마다 세로로 쌓인다(열 = ord 의 천 자리, [wishCol]).
 * 열이 많으면 옆으로, 한 열의 카드가 많으면 그 열만 위아래로 스크롤된다.
 * 카드를 길게 눌러 끌면 다른 열·다른 자리로 옮기고, 맨 오른쪽 빈 자리에 놓으면 새 열이 생긴다. 카드가 다 빠진 열은 사라진다.
 * 위 달력의 칸으로 끌어가면 그 날로 옮겨지고, 달력 카드를 여기로 끌어오면 목록으로 돌아온다. 카드를 누르면 그 카드만 고치는 시트가 열린다.
 */
@Composable
fun WishPanel(cards: List<PlanCard>, drag: DragController, onAdd: () -> Unit, onEdit: (PlanCard) -> Unit, modifier: Modifier = Modifier) {
    val mc = LocalMealColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val target = drag.target?.takeIf { it.date == WISH_DATE }
    val columns = cards.groupBy { wishCol(it.ord) }.toSortedMap()
    val newColumn = target != null && wishCol(target.index) !in columns
    val hScroll = rememberScrollState()
    val vScrolls = remember { mutableMapOf<Int, ScrollState>() }
    var board by remember { mutableStateOf(Rect.Zero) }
    DisposableEffect(drag) { onDispose { drag.cellBounds.remove(WISH_CELL); drag.colBounds.clear() } } // 닫힌 패널 자리가 놓을 곳으로 남지 않게
    SideEffect { drag.colGap = with(density) { COL_GAP.toPx() } }

    // 끄는 동안 손가락이 가장자리에 닿으면 저절로 넘긴다: 좌우는 열 전체, 위아래는 손가락이 있는 열만
    LaunchedEffect(drag.active) {
        if (!drag.active) return@LaunchedEffect
        val zone = with(density) { 36.dp.toPx() }
        val max = with(density) { 10.dp.toPx() }
        fun push(v: Float, lo: Float, hi: Float) = when {
            v < lo + zone -> -max * ((lo + zone - v) / zone).coerceAtMost(1f)
            v > hi - zone -> max * ((v - (hi - zone)) / zone).coerceAtMost(1f)
            else -> 0f
        }
        while (true) {
            withFrameNanos { }
            val p = drag.pos
            if (!board.contains(p) || drag.target?.date != WISH_DATE) continue
            val dx = push(p.x, board.left, board.right)
            val col = drag.colBounds.entries.firstOrNull { (_, b) -> b.width > 0f && p.x >= b.left && p.x < b.right }?.key
            val dy = if (col != null) push(p.y, board.top, board.bottom) else 0f
            val moved = (if (dx != 0f) hScroll.scrollBy(dx) else 0f) != 0f || (if (dy != 0f) vScrolls[col]?.scrollBy(dy) ?: 0f else 0f) != 0f
            if (moved) { withFrameNanos { }; drag.refresh() }
        }
    }

    Column(
        modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 4.dp)
            .dropCell(drag, WISH_DATE, Slot.LUNCH)
            .clip(RoundedCornerShape(12.dp)).background(if (target != null) mc.card else mc.cell)
            .then(if (target != null) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("위시리스트", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("  ${cards.size}", fontSize = 11.sp, color = mc.mute)
            Spacer(Modifier.weight(1f))
            Text("+ 추가", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !drag.active, onClick = onAdd).padding(horizontal = 8.dp, vertical = 4.dp))
        }
        if (cards.isEmpty()) { Text("먹고 싶은 메뉴를 추가해 두고, 길게 눌러 달력의 날짜로 끌어다 놓으세요.", fontSize = 12.sp, color = mc.mute); return@Column }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { board = it.boundsInRoot() }) {
            val colWidth = (maxWidth - COL_GAP * (WISH_COLUMNS - 1)) / WISH_COLUMNS
            Row(Modifier.fillMaxSize().horizontalScroll(hScroll), horizontalArrangement = Arrangement.spacedBy(COL_GAP)) {
                columns.forEach { (k, list) ->
                    key(k) {
                        val vScroll = rememberScrollState()
                        DisposableEffect(k) { vScrolls[k] = vScroll; onDispose { vScrolls.remove(k); drag.colBounds.remove(k) } }
                        val row = target?.takeIf { wishCol(it.index) == k }?.let { wishRow(it.index) }
                        val others = list.filter { it.id != drag.card?.id }
                        // 아래 여백은 오른쪽 아래 단추에 카드가 가리지 않게
                        Column(Modifier.width(colWidth).fillMaxHeight().onGloballyPositioned { drag.colBounds[k] = it.boundsInRoot() }
                            .verticalScroll(vScroll).padding(bottom = 84.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            list.forEach { c ->
                                val lifted = c.id == drag.card?.id
                                if (row != null && !lifted && others.indexOf(c) == row) InsertLine()
                                MenuCard(c, Modifier.dragCard(drag, c, haptic).clickable(enabled = !drag.active) { onEdit(c) }.alpha(if (lifted) 0.25f else 1f))
                            }
                            if (row != null && row >= others.size) InsertLine()
                        }
                    }
                }
                // 맨 오른쪽: 여기에 놓으면 새 열. 끄는 동안에만 테두리가 보인다
                Box(Modifier.width(colWidth).height(44.dp).clip(RoundedCornerShape(6.dp))
                    .then(if (drag.active) Modifier.border(if (newColumn) 1.5.dp else 1.dp, if (newColumn) MaterialTheme.colorScheme.primary else mc.line, RoundedCornerShape(6.dp)) else Modifier),
                    contentAlignment = Alignment.Center) {
                    if (drag.active) Text("새 열", fontSize = 11.sp, color = if (newColumn) MaterialTheme.colorScheme.primary else mc.mute)
                }
            }
        }
    }
}
