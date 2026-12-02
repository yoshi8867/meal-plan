package com.yoshi0311.mealplan.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.yoshi0311.mealplan.R
import com.yoshi0311.mealplan.ui.calendar.CalendarScreen

private val tabs: List<Triple<NavKey, String, Int>> = listOf(
    Triple(Main, "달력", R.drawable.ic_calendar_month),
    Triple(Menus, "메뉴", R.drawable.ic_restaurant),
    Triple(Stats, "통계", R.drawable.ic_bar_chart),
    Triple(Settings, "설정", R.drawable.ic_settings),
)

@Composable
fun MainNavigation() {
    val backStack = rememberNavBackStack(Main)
    val current = backStack.lastOrNull() ?: Main
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { (key, label, icon) ->
                    NavigationBarItem(
                        selected = current == key,
                        // ponytail: 탭은 깊이 1. 달력 위에 탭 하나만 올려 뒤로가기가 항상 달력으로 오게
                        onClick = { if (current != key) { while (backStack.size > 1) backStack.removeLastOrNull(); if (key != Main) backStack.add(key) } },
                        icon = { Icon(painterResource(icon), contentDescription = label) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { padding ->
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            modifier = Modifier.padding(padding),
            entryProvider = entryProvider {
                entry<Main> { CalendarScreen() }
                entry<Menus> { Placeholder("메뉴") }
                entry<Stats> { Placeholder("통계") }
                entry<Settings> { Placeholder("설정") }
            },
        )
    }
}

@Composable
private fun Placeholder(name: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$name (준비 중)") }
}
