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
import com.yoshi0311.mealplan.data.WISH_DATE
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

    /** 앱을 켜 둔 채 자정을 넘길 수 있어, 화면이 다시 보일 때마다 [onResume] 으로 맞춘다 */
    var today: LocalDate by mutableStateOf(LocalDate.now()); private set
    val thisMonday: LocalDate get() = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun onResume() { today = LocalDate.now() }

    /** 페이저의 가운데 쪽. 쪽 번호가 흔들리지 않게 뷰모델이 생길 때의 주에 묶어 둔다 */
    private val anchorMonday: LocalDate = thisMonday

    /** date -> slot -> 카드들(ord 순). 범위 전체를 한 번에 구독 (카드 수가 작아 충분) */
    val cards: StateFlow<Map<String, Map<String, List<PlanCard>>>> =
        repo.cards(anchorMonday.minusWeeks(WEEKS_BACK.toLong()), anchorMonday.plusWeeks(WEEKS_FWD.toLong() + 1))
            .combine(repo.wishes()) { cards, wishes -> cards + wishes } // 위시리스트은 WISH_DATE 칸으로 같이 싣는다
            .map { list -> list.groupBy { it.date }.mapValues { (_, l) -> l.groupBy { it.slot }.mapValues { it.value.sortedBy { c -> c.ord } } } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun weekStart(page: Int): LocalDate = anchorMonday.plusWeeks((page - WEEKS_BACK).toLong())

    val showMemo get() = settings.showMemo

    /** 상단 띠 문구 + 되돌리기 스냅샷 */
    var notice by mutableStateOf<String?>(null); private set
    var undo by mutableStateOf<Plan?>(null); private set
    private var noticeJob: Job? = null

    /** 격자에서 카드를 끌어다 놓음. 되돌릴 수 있게 옮기기 전 모습을 잡아 둔다 */
    fun move(c: PlanCard, t: DropTarget) {
        viewModelScope.launch {
            val before = repo.snapshot(c.id)
            if (t.date == TRASH_DATE) { // 휴지통에 놓음: 지우되 되돌릴 수 있게
                repo.deleteCard(c.id)
                undo = before
                showNotice("${c.name.ifBlank { "카드" }} 삭제했습니다", 4000)
                return@launch
            }
            val d = LocalDate.parse(t.date)
            repo.moveCard(c.id, d, t.slot, t.index)
            undo = before
            showNotice(if (t.date == WISH_DATE) (if (c.date == WISH_DATE) "위시리스트 순서를 바꿨습니다" else "위시리스트로 옮겼습니다") else "${DAY_NAMES[d.dayOfWeek.value - 1]} ${d.dayOfMonth}일 ${slotName(t.slot)}으로 옮겼습니다", 2500)
        }
    }
    fun undoMove() { val p = undo ?: return; undo = null; notice = null; viewModelScope.launch { repo.restore(p) } }
    /** 안내 한 줄. 되돌리기가 떠 있는 동안에는 그 띠를 덮지 않는다 */
    fun hint(text: String) { if (undo == null) showNotice(text, 2500) }
    fun showNotice(text: String, ms: Long) {
        noticeJob?.cancel(); notice = text
        noticeJob = viewModelScope.launch { delay(ms); notice = null; undo = null }
    }
}
