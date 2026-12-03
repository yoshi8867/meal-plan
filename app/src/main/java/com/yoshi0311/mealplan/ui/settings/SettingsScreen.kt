package com.yoshi0311.mealplan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.AppSettings
import com.yoshi0311.mealplan.data.sync.SyncManager
import com.yoshi0311.mealplan.data.sync.SyncSettings
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(val settings: AppSettings, val syncSettings: SyncSettings, private val sync: SyncManager) : ViewModel() {
    val syncState = sync.state

    /** 별명·비밀번호 저장 후 바로 동기화. pw가 비어 있으면 저장돼 있던 비밀번호를 그대로 둔다 */
    fun saveSync(nick: String, pw: String) {
        syncSettings.nick = nick
        if (pw.isNotEmpty()) syncSettings.setPassword(pw)
        viewModelScope.launch { sync.syncNow() }
    }
}

private val TIME_FMT = DateTimeFormatter.ofPattern("M월 d일 HH:mm")

@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val mc = LocalMealColors.current
    var fill by remember { mutableStateOf(vm.settings.fillEmptyFirst) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).imePadding()) {
        Text("설정", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("빈 칸 먼저 채우기", fontSize = 15.sp)
                Text("켜면 점심이 비었을 때 점심에, 아니면 저녁에. 꺼져 있으면 항상 저녁 끝에 추가", fontSize = 12.sp, color = mc.mute)
            }
            Switch(checked = fill, onCheckedChange = { fill = it; vm.settings.fillEmptyFirst = it })
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("카드에 메모 보이기", fontSize = 15.sp)
                Text("켜면 메뉴 이름 아래에 메모가 보입니다. 끄면 말풍선 표시만", fontSize = 12.sp, color = mc.mute)
            }
            Switch(checked = vm.settings.showMemo, onCheckedChange = { vm.settings.showMemo = it })
        }
        SyncSection(vm)
    }
}

/** 계정 로그인 없이 별명 + 동기화 비밀번호. 같은 비밀번호를 넣은 폰끼리 식단을 같이 본다 */
@Composable
private fun SyncSection(vm: SettingsViewModel) {
    val mc = LocalMealColors.current
    val state by vm.syncState.collectAsStateWithLifecycle()
    var nick by remember { mutableStateOf(vm.syncSettings.nick) }
    var pw by remember { mutableStateOf("") }
    var hasPw by remember { mutableStateOf(vm.syncSettings.hasPassword) }

    Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("동기화", fontSize = 15.sp)
        Text("두 폰에 같은 비밀번호를 넣으면 식단을 같이 봅니다. 별명은 누가 고쳤는지 서버에 남기는 이름입니다.", fontSize = 12.sp, color = mc.mute)
        OutlinedTextField(nick, { nick = it.take(20) }, singleLine = true, label = { Text("별명") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            pw, { pw = it }, singleLine = true, label = { Text("동기화 비밀번호") },
            placeholder = { if (hasPw) Text("저장됨 · 바꾸려면 새로 입력") },
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.saveSync(nick, pw); pw = ""; hasPw = true }, enabled = !state.running && nick.isNotBlank() && (pw.isNotEmpty() || hasPw)) {
                Text(if (pw.isNotEmpty() || nick.trim() != vm.syncSettings.nick) "저장하고 동기화" else "지금 동기화")
            }
            val err = state.error
            when {
                state.running -> Text("동기화 중…", fontSize = 12.sp, color = mc.mute)
                err != null -> Text(err, fontSize = 12.sp, color = mc.out)
                state.lastSyncAt > 0 -> Text("마지막 동기화 " + TIME_FMT.format(Instant.ofEpochMilli(state.lastSyncAt).atZone(ZoneId.systemDefault())), fontSize = 12.sp, color = mc.mute)
                else -> Text("아직 동기화한 적 없음", fontSize = 12.sp, color = mc.mute)
            }
        }
    }
}
