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
import com.yoshi0311.mealplan.data.Plan
import com.yoshi0311.mealplan.data.PlanCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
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
    private val sync: SyncManager, private val syncSettings: SyncSettings,
) : ViewModel() {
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

    val showMemo get() = settings.showMemo

    // ── 드래그 ──
    val gridDrag = DragController(viewModelScope) { c, t -> moveWithUndo(c, t) }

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
    fun showNotice(text: String, ms: Long) {
        noticeJob?.cancel(); notice = text
        noticeJob = viewModelScope.launch { delay(ms); notice = null; undo = null }
    }
}
