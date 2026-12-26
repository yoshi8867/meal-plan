package com.yoshi0311.mealplan.ui.day

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.AppSettings
import com.yoshi0311.mealplan.data.MealRepository
import com.yoshi0311.mealplan.data.Menu
import com.yoshi0311.mealplan.data.MenuStat
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Slot
import com.yoshi0311.mealplan.data.WISH_DATE
import com.yoshi0311.mealplan.ui.calendar.DropTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** 하루 입력 시트: 어느 날이 열려 있는지, 입력창·제안 띠·수정 중인 카드 */
@HiltViewModel
class DayViewModel @Inject constructor(private val repo: MealRepository, private val settings: AppSettings) : ViewModel() {
    /** 시트 안에서 카드를 끌어다 놓음 */
    fun move(c: PlanCard, t: DropTarget) { viewModelScope.launch { repo.moveCard(c.id, LocalDate.parse(t.date), t.slot, t.index) } }

    var openDate by mutableStateOf<LocalDate?>(null); private set
    var query by mutableStateOf(""); private set
    var isOut by mutableStateOf(true); private set
    var editing by mutableStateOf<PlanCard?>(null); private set
    var hits by mutableStateOf<List<Menu>>(emptyList()); private set
    var stats by mutableStateOf<Map<Int, MenuStat>>(emptyMap()); private set
    /** 시트에서 점심/저녁 영역을 탭하면 거기에 추가. null이면 기본 규칙 */
    var targetSlot by mutableStateOf<String?>(null); private set
    /** 카드 메모 (메뉴가 아니라 이 카드에 귀속) */
    var memo by mutableStateOf(""); private set
    var memoOpen by mutableStateOf(false); private set
    fun onMemo(s: String) { memo = s }
    fun toggleMemo() { memoOpen = !memoOpen }
    fun chooseSlot(slot: String) { targetSlot = slot; cancelEdit() }

    /** 제안 필터: null 전체, true 외식만, false 집밥만. showOld = 띠에 "2주 안 먹은 것" 목록 표시 중 */
    var filter by mutableStateOf<Boolean?>(null); private set
    var showOld by mutableStateOf(false); private set
    /** 띠에서 고른 메뉴(칩 강조용). 직접 타이핑하면 풀린다 */
    var picked by mutableStateOf<Menu?>(null); private set
    /** 방금 "하나 뽑기"로 채운 상태. 띠를 제안 모드로 두고 "다시 뽑기"를 보여준다 */
    var rolled by mutableStateOf(false); private set

    /** slot = 격자에서 탭한 칸. 그 칸이 추가 대상으로 선택된 채 열린다(null이면 설정의 기본 규칙) */
    fun open(date: LocalDate, slot: String? = null) { openDate = date; query = ""; editing = null; hits = emptyList(); showOld = false; picked = null; rolled = false; targetSlot = slot; refreshStats() }
    /** 위시리스트 시트. 목록은 달력의 패널에 있으므로 시트에는 카드 하나의 입력창만 보인다 */
    val wish get() = openDate?.toString() == WISH_DATE
    /** 위시리스트에 새 카드 넣기 */
    fun openWish() { open(LocalDate.parse(WISH_DATE), Slot.LUNCH); memo = ""; memoOpen = false }
    /** 위시리스트 카드 하나 고치기 */
    fun openWishCard(c: PlanCard) { open(LocalDate.parse(WISH_DATE), Slot.LUNCH); startEdit(c) }
    fun close() { openDate = null }

    fun toggleFilter(out: Boolean) { filter = if (filter == out) null else out; if (showOld) showOldMenus() }
    private suspend fun oldMenus(fallback: Boolean): List<Menu> {
        val st = repo.statsNow().associateBy { it.menuId }
        val all = repo.menus().first().filter { filter == null || it.isOut == filter }
        val limit = LocalDate.now().minusDays(OLD_DAYS)
        val old = all.filter { m -> st[m.id]?.lastDate?.let { LocalDate.parse(it) <= limit } ?: true }
        return if (fallback) old.ifEmpty { all } else old
    }
    /** 2주 안 먹은 것 우선, 없으면 전체에서. 뽑을 메뉴가 아예 없으면 띠에 빈 목록 안내 */
    fun pickRandom() {
        viewModelScope.launch {
            val pool = oldMenus(true)
            // 다시 뽑기: 후보가 둘 이상이면 방금 것은 빼고
            val m = (pool.filter { it.id != picked?.id }.ifEmpty { pool }).randomOrNull()
            if (m != null) { pick(m); rolled = true; if (!showOld) hits = emptyList() } else { hits = emptyList(); showOld = true }
        }
    }
    fun showOldMenus() { viewModelScope.launch { hits = oldMenus(false); showOld = true } }

    fun onQuery(q: String) {
        query = q; showOld = false; picked = null; rolled = false
        viewModelScope.launch {
            hits = if (q.isBlank()) emptyList() else repo.search(q.trim())
            // 새 카드에 이미 있는 메뉴 이름을 다 쳤으면 토글을 그 메뉴의 기본값으로 맞춰 준다(바꾸는 건 자유)
            if (editing == null && q == query) repo.findMenu(q)?.let { isOut = it.isOut }
        }
    }
    fun chooseOut(v: Boolean) { isOut = v }
    /** 칩 선택: 입력창만 채우고 띠의 목록은 그대로 둔다(다른 칩으로 바꿔 고를 수 있게) */
    fun pick(m: Menu) { query = m.name; isOut = m.isOut; picked = m; rolled = false }
    fun startEdit(c: PlanCard) { picked = null; rolled = false; editing = c; query = c.name; isOut = c.isOut; hits = emptyList(); memo = c.memo ?: ""; memoOpen = memo.isNotEmpty() }
    /** 입력폼 X: 이름·메모 다 비움. 수정 중이면 수정 상태는 유지 */
    fun clearInput() { query = ""; hits = emptyList(); showOld = false; picked = null; rolled = false; memo = ""; memoOpen = false }
    fun cancelEdit() { editing = null; clearInput() }

    /** 추가(맨 끝 또는 빈 칸 먼저) 또는 수정 저장 */
    fun submit() {
        val d = openDate ?: return
        val n = query.trim(); if (n.isEmpty() && memo.isBlank()) return // 이름 없이 메모만 → 메모 카드
        val e = editing
        viewModelScope.launch {
            if (e != null) repo.editCard(e.id, n, isOut, memo) else repo.addCard(d, n, isOut, settings.fillEmptyFirst, targetSlot, memo)
            val w = wish
            cancelEdit(); refreshStats()
            if (w) close() // 위시리스트 시트는 카드 하나만 다루므로 넣거나 고치면 닫는다
        }
    }
    fun deleteEditing() { val e = editing ?: return; viewModelScope.launch { repo.deleteCard(e.id) }; stopEdit() }
    /** 수정 그만두기. 위시리스트 시트는 고치던 카드 말고는 보여 줄 것이 없어 닫는다 */
    fun stopEdit() { val w = wish; cancelEdit(); if (w) close() }

    private fun refreshStats() { viewModelScope.launch { stats = repo.statsNow().associateBy { it.menuId } } }
}

/** 이만큼 안 먹은 메뉴를 "오래 안 먹은 것"으로 친다 */
private const val OLD_DAYS = 14L
