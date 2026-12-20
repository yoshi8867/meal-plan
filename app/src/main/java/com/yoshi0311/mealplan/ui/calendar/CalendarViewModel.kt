package com.yoshi0311.mealplan.ui.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.AppSettings
import com.yoshi0311.mealplan.data.MealRepository
import com.yoshi0311.mealplan.data.sync.SyncManager
import com.yoshi0311.mealplan.data.sync.SyncSettings
import com.yoshi0311.mealplan.data.Menu
import com.yoshi0311.mealplan.data.MenuStat
import com.yoshi0311.mealplan.data.Plan
import com.yoshi0311.mealplan.data.PlanCard
import com.yoshi0311.mealplan.data.Release
import com.yoshi0311.mealplan.data.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/** 페이저 범위: 이번 주 기준 앞뒤 52주 */
const val WEEKS_BACK = 52
const val WEEKS_FWD = 52

val DAY_NAMES = listOf("월", "화", "수", "목", "금", "토", "일")
fun slotName(slot: String) = if (slot == com.yoshi0311.mealplan.data.Slot.LUNCH) "점심" else "저녁"

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repo: MealRepository, private val settings: AppSettings,
    private val sync: SyncManager, private val syncSettings: SyncSettings, private val updater: Updater,
) : ViewModel() {
    // ── 새 판 알림 ──
    /** 달력을 열 때 한 번 조용히 묻는다(안 되면 그냥 없는 것으로). 있으면 동기화 버튼 왼쪽에 표시가 뜬다 */
    var newRelease by mutableStateOf<Release?>(null); private set
    var updating by mutableStateOf(false); private set
    init { viewModelScope.launch(Dispatchers.IO) { newRelease = runCatching { updater.check() }.getOrNull() } }
    fun installUpdate() {
        val r = newRelease ?: return
        if (updating) return
        updating = true
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching { updater.install(r) }.getOrElse { "실패: ${it.message}" }
            withContext(Dispatchers.Main) { updating = false; showNotice(msg ?: "설치 화면을 띄웁니다", 4000) }
        }
    }

    // ── 동기화 버튼 ──
    val syncState = sync.state
    /** 화면 진입 시 조용히 한 번(설정 전이면 아무 일도 안 함) */
    fun refresh() = sync.requestSync(0)
    fun syncNow() {
        if (!syncSettings.ready) { showNotice("설정에서 별명과 동기화 비밀번호를 넣어 주세요", 3000); return }
        viewModelScope.launch {
            sync.syncNow()
            showNotice(sync.state.value.error ?: "동기화했습니다", 2500)
        }
    }

    val today: LocalDate = LocalDate.now()
    val thisMonday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** date -> slot -> 카드들(ord 순). 범위 전체를 한 번에 구독 (카드 수가 작아 충분) */
    val cards: StateFlow<Map<String, Map<String, List<PlanCard>>>> =
        repo.cards(thisMonday.minusWeeks(WEEKS_BACK.toLong()), thisMonday.plusWeeks(WEEKS_FWD.toLong() + 1))
            .map { list -> list.groupBy { it.date }.mapValues { (_, l) -> l.groupBy { it.slot }.mapValues { it.value.sortedBy { c -> c.ord } } } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun weekStart(page: Int): LocalDate = thisMonday.plusWeeks((page - WEEKS_BACK).toLong())

    // ── 드래그 ──
    val gridDrag = DragController(viewModelScope) { c, t -> moveWithUndo(c, t) }
    val sheetDrag = DragController(viewModelScope) { c, t -> repo.moveCard(c.id, LocalDate.parse(t.date), t.slot, t.index) }

    /** 상단 띠 문구 + 되돌리기 스냅샷 */
    var notice by mutableStateOf<String?>(null); private set
    var undo by mutableStateOf<Plan?>(null); private set
    private var noticeJob: Job? = null

    private suspend fun moveWithUndo(c: PlanCard, t: DropTarget) {
        val before = repo.snapshot(c.id)
        repo.moveCard(c.id, LocalDate.parse(t.date), t.slot, t.index)
        val d = LocalDate.parse(t.date)
        undo = before
        showNotice("${DAY_NAMES[d.dayOfWeek.value - 1]} ${d.dayOfMonth}일 ${slotName(t.slot)}으로 옮겼습니다", 2500)
    }
    fun undoMove() { val p = undo ?: return; undo = null; notice = null; viewModelScope.launch { repo.restore(p) } }
    private fun showNotice(text: String, ms: Long) {
        noticeJob?.cancel(); notice = text
        noticeJob = viewModelScope.launch { delay(ms); notice = null; undo = null }
    }

    // ── 바텀시트 상태 ──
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
    val showMemo get() = settings.showMemo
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
    /** FAB "뭐 먹지?": 오늘 시트 + 하나 뽑기 */
    fun openAndPick() { open(today); pickRandom() }

    fun toggleFilter(out: Boolean) { filter = if (filter == out) null else out; if (showOld) showOldMenus() }
    private suspend fun oldMenus(fallback: Boolean): List<Menu> {
        val st = repo.statsNow().associateBy { it.menuId }
        val all = repo.menus().first().filter { filter == null || it.isOut == filter }
        val old = all.filter { m -> st[m.id]?.lastDate?.let { LocalDate.parse(it) <= today.minusDays(14) } ?: true }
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
    fun close() { openDate = null; sheetDrag.cancel() }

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
    fun cancelEdit() { editing = null; query = ""; hits = emptyList(); showOld = false; picked = null; rolled = false; memo = ""; memoOpen = false }

    /** 추가(맨 끝 또는 빈 칸 먼저) 또는 수정 저장 */
    fun submit() {
        val d = openDate ?: return
        val n = query.trim(); if (n.isEmpty() && memo.isBlank()) return // 이름 없이 메모만 → 메모 카드
        val e = editing
        viewModelScope.launch {
            if (e != null) repo.editCard(e.id, n, isOut, memo) else repo.addCard(d, n, isOut, settings.fillEmptyFirst, targetSlot, memo)
            cancelEdit(); refreshStats()
        }
    }
    fun deleteEditing() { val e = editing ?: return; viewModelScope.launch { repo.deleteCard(e.id) }; cancelEdit() }

    private fun refreshStats() { viewModelScope.launch { stats = repo.statsNow().associateBy { it.menuId } } }
}
