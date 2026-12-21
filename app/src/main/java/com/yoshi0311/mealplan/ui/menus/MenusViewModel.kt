package com.yoshi0311.mealplan.ui.menus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.MealRepository
import com.yoshi0311.mealplan.data.Menu
import com.yoshi0311.mealplan.data.MenuStat
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
