package com.yoshi0311.mealplan.ui.menus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.data.hangulMatch
import com.yoshi0311.mealplan.data.MealRepository
import com.yoshi0311.mealplan.data.Menu
import com.yoshi0311.mealplan.data.MenuStat
import com.yoshi0311.mealplan.ui.common.OutSeg
import com.yoshi0311.mealplan.ui.common.menuInfo
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MenuRow(val menu: Menu, val stat: MenuStat?)

@HiltViewModel
class MenusViewModel @Inject constructor(private val repo: MealRepository) : ViewModel() {
    val rows = combine(repo.menus(), repo.stats()) { menus, stats ->
        val st = stats.associateBy { it.menuId }
        menus.map { MenuRow(it, st[it.id]) }.sortedWith(compareByDescending<MenuRow> { it.stat?.lastDate ?: "" }.thenBy { it.menu.name })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(id: Int?, name: String, isOut: Boolean) = viewModelScope.launch {
        if (id == null) repo.upsertMenu(name, isOut, setDefault = true) else repo.renameMenu(id, name, isOut)
    }
    fun delete(id: Int) = viewModelScope.launch { repo.deleteMenu(id) }
}

/** 메뉴 pool: 최근 먹은 순. 탭 → 수정 다이얼로그, + → 새 메뉴 */
@Composable
fun MenusScreen(vm: MenusViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val mc = LocalMealColors.current
    var q by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<MenuRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    val shown = if (q.isBlank()) rows else rows.filter { hangulMatch(it.menu.name, q.trim()) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("메뉴", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("  ${rows.size}개", style = MaterialTheme.typography.bodySmall, color = mc.mute)
            }
            OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("검색") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            LazyColumn(Modifier.fillMaxSize().padding(top = 4.dp)) {
                items(shown, key = { it.menu.id }) { r ->
                    Row(Modifier.fillMaxWidth().clickable { editing = r }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.menu.name, fontSize = 15.sp, color = if (r.menu.isOut) mc.out else mc.home, modifier = Modifier.weight(1f))
                        Text(menuInfo(r.menu.isOut, r.stat?.count ?: 0, r.stat?.lastDate), fontSize = 11.5.sp, color = mc.mute)
                    }
                    HorizontalDivider(color = mc.line)
                }
                if (shown.isEmpty()) item { Text(if (rows.isEmpty()) "아직 메뉴가 없어요. + 로 등록하거나 달력에서 추가하면 쌓입니다." else "없음", color = mc.mute, modifier = Modifier.padding(16.dp)) }
            }
        }
        FloatingActionButton(onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = "새 메뉴")
        }
    }
    if (adding) MenuDialog(null, { adding = false }, { n, o -> vm.save(null, n, o); adding = false }, null)
    editing?.let { r -> MenuDialog(r.menu, { editing = null }, { n, o -> vm.save(r.menu.id, n, o); editing = null }) { vm.delete(r.menu.id); editing = null } }
}

@Composable
private fun MenuDialog(menu: Menu?, onDismiss: () -> Unit, onSave: (String, Boolean) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(menu?.name ?: "") }
    var isOut by remember { mutableStateOf(menu?.isOut ?: true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (menu == null) "새 메뉴" else "메뉴 수정") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("메뉴 또는 식당") }, modifier = Modifier.fillMaxWidth())
                OutSeg(isOut) { isOut = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, isOut) }, enabled = name.isNotBlank()) { Text(if (menu == null) "등록" else "저장") } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("삭제", color = LocalMealColors.current.out) }
                TextButton(onClick = onDismiss) { Text("취소") }
            }
        },
    )
}
