package com.yoshi0311.mealplan.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.MealRepository
import com.yoshi0311.mealplan.data.PlanCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/** 페이저 범위: 이번 주 기준 앞뒤 52주 */
const val WEEKS_BACK = 52
const val WEEKS_FWD = 52

@HiltViewModel
class CalendarViewModel @Inject constructor(private val repo: MealRepository) : ViewModel() {
    val today: LocalDate = LocalDate.now()
    val thisMonday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** date -> slot -> 카드들(ord 순). 범위 전체를 한 번에 구독 (카드 수가 작아 충분) */
    val cards: StateFlow<Map<String, Map<String, List<PlanCard>>>> =
        repo.cards(thisMonday.minusWeeks(WEEKS_BACK.toLong()), thisMonday.plusWeeks(WEEKS_FWD.toLong() + 1))
            .map { list -> list.groupBy { it.date }.mapValues { (_, l) -> l.groupBy { it.slot }.mapValues { it.value.sortedBy { c -> c.ord } } } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun weekStart(page: Int): LocalDate = thisMonday.plusWeeks((page - WEEKS_BACK).toLong())
}
