package com.yoshi0311.mealplan.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.yoshi0311.mealplan.data.AppSettings
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(val settings: AppSettings) : ViewModel()

/** 동기화 항목은 ROADMAP 12에서 추가 */
@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val mc = LocalMealColors.current
    var fill by remember { mutableStateOf(vm.settings.fillEmptyFirst) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("설정", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("빈 칸 먼저 채우기", fontSize = 15.sp)
                Text("켜면 점심이 비었을 때 점심에, 아니면 저녁에. 꺼져 있으면 항상 저녁 끝에 추가", fontSize = 12.sp, color = mc.mute)
            }
            Switch(checked = fill, onCheckedChange = { fill = it; vm.settings.fillEmptyFirst = it })
        }
        Text("동기화 (준비 중)", fontSize = 13.sp, color = mc.mute, modifier = Modifier.padding(top = 32.dp))
    }
}
