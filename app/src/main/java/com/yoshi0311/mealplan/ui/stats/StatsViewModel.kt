package com.yoshi0311.mealplan.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.MealRepository
import com.yoshi0311.mealplan.data.PlanCard
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class MonthStats(val month: YearMonth, val out: Int, val home: Int, val top: List<Triple<String, Boolean, Int>>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(private val repo: MealRepository) : ViewModel() {
    val month = MutableStateFlow(YearMonth.now())
    private val today = LocalDate.now()

    /** 그 달의 오늘 이전 카드만 집계 */
    val stats = month.flatMapLatest { m ->
        repo.cards(m.atDay(1), m.atEndOfMonth()).map { cards -> summarize(m, cards.filter { it.menuId != null && LocalDate.parse(it.date) < today }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthStats(YearMonth.now(), 0, 0, emptyList()))

    private fun summarize(m: YearMonth, cards: List<PlanCard>) = MonthStats(
        m, cards.count { it.isOut }, cards.count { !it.isOut },
        cards.groupBy { it.menuId }.values.map { l -> Triple(l[0].name, l.count { it.isOut } * 2 >= l.size, l.size) }.sortedByDescending { it.third }.take(10),
    )
    fun shift(d: Int) { month.value = month.value.plusMonths(d.toLong()) }
}
