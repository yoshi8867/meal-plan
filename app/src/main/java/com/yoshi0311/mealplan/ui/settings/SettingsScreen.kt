package com.yoshi0311.mealplan.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.yoshi0311.mealplan.BuildConfig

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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import com.yoshi0311.mealplan.ui.update.UpdateViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FMT = DateTimeFormatter.ofPattern("M월 d일 HH:mm")

@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel(), update: UpdateViewModel = hiltViewModel()) {
    val mc = LocalMealColors.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).imePadding()) {
        Text("설정", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("빈 칸 먼저 채우기", fontSize = 15.sp)
                Text("켜면 점심이 비었을 때 점심에, 아니면 저녁에. 꺼져 있으면 항상 저녁 끝에 추가", fontSize = 12.sp, color = mc.mute)
            }
            Switch(checked = vm.fillEmptyFirst, onCheckedChange = vm::chooseFillEmptyFirst)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("카드에 메모 보이기", fontSize = 15.sp)
                Text("켜면 메뉴 이름 아래에 메모가 보입니다. 끄면 말풍선 표시만", fontSize = 12.sp, color = mc.mute)
            }
            Switch(checked = vm.showMemo, onCheckedChange = vm::chooseShowMemo)
        }
        SyncSection(vm)
        UpdateSection(vm, update)
        FeedbackSection(vm)
    }
}

/** 버그 리포트·요청을 동기화 서버에 남긴다(같은 별명·비밀번호로). 개발하는 쪽이 나중에 모아서 읽는다 */
@Composable
private fun FeedbackSection(vm: SettingsViewModel) {
    val mc = LocalMealColors.current
    val text = vm.feedbackText
    val sending = vm.feedbackSending
    val msg = vm.feedbackMessage
    var isBug by remember { mutableStateOf(true) }

    Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("버그·요청 보내기", fontSize = 15.sp)
        Text("이상한 점이나 바라는 점을 적어 보내면 다음 판에 반영합니다. 동기화 별명·비밀번호가 들어 있어야 보낼 수 있습니다.", fontSize = 12.sp, color = mc.mute)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((v, label) in listOf(true to "버그", false to "요청")) {
                if (isBug == v) Button(onClick = {}) { Text(label) } else OutlinedButton(onClick = { isBug = v }) { Text(label) }
            }
        }
        OutlinedTextField(
            text, { vm.editFeedback(it) }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(if (isBug) "무엇을 하다가 어떻게 됐는지" else "어떻게 바뀌면 좋겠는지") },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.sendFeedback(isBug) }, enabled = !sending && text.isNotBlank()) { Text(if (sending) "보내는 중…" else "보내기") }
            // 무료 서버가 자고 있으면 첫 요청이 오래 걸린다
            if (sending) Text("서버가 깨어나는 데 1분쯤 걸릴 수 있습니다", fontSize = 12.sp, color = mc.mute)
            else msg?.let { Text(it, fontSize = 12.sp, color = mc.mute) }
        }
    }
}

/** 앱 업데이트(누를 때만 GitHub 에서 찾는다) + 자료 내보내기/들여오기 */
@Composable
private fun UpdateSection(vm: SettingsViewModel, update: UpdateViewModel) {
    val mc = LocalMealColors.current
    val busy = vm.busy || update.busy
    // 달력과 같은 뷰모델이라, 여기서 본 결과가 달력의 안내 띠에 또 뜨지 않게 나갈 때 비운다
    DisposableEffect(Unit) { onDispose { update.resultShown() } }
    val msg = update.result ?: vm.message
    /** 「앱 업데이트」를 누른 뒤에만 새 버전 창을 띄운다 */
    var askUpdate by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf<Uri?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { if (it != null) vm.exportData(it) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirmImport = it }

    Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("앱 업데이트", fontSize = 15.sp)
        Text("지금 버전 ${BuildConfig.VERSION_NAME}. 새 버전이 있으면 달력 오른쪽 위에도 표시가 뜹니다. 덮어 까므로 식단·설정·동기화는 그대로 남고, 설치 직전에 자료 사본을 하나 만들어 둡니다.", fontSize = 12.sp, color = mc.mute)
        OutlinedButton(onClick = { askUpdate = true; update.check() }, enabled = !busy) { Text(if (busy) "하는 중…" else "앱 업데이트") }

        Text("자료 옮기기", fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
        Text("식단 DB와 설정을 zip 하나로 내보내고 들여옵니다. 동기화 비밀번호는 담지 않습니다.", fontSize = 12.sp, color = mc.mute)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { save.launch("뭐먹-자료.zip") }, enabled = !busy) { Text("내보내기") }
            OutlinedButton(onClick = { open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, enabled = !busy) { Text("들여오기") }
        }
        if (vm.hasBeforeUpdate) TextButton(onClick = { confirmRestore = true }, enabled = !busy) { Text("업데이트 전으로 되돌리기") }
        msg?.let { Text(it, fontSize = 12.sp, color = mc.mute) }
    }

    update.newRelease?.takeIf { askUpdate && !update.busy }?.let { r ->
        AlertDialog(
            onDismissRequest = { askUpdate = false },
            title = { Text("새 버전 ${r.name}") },
            text = { Text(r.dialogText + "\n\n받아서 서명을 확인한 뒤 설치 화면을 띄웁니다.") },
            confirmButton = { TextButton(onClick = { askUpdate = false; update.install() }) { Text("받아서 설치") } },
            dismissButton = { TextButton(onClick = { askUpdate = false }) { Text("나중에") } },
        )
    }
    if (confirmImport != null || confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmImport = null; confirmRestore = false },
            title = { Text(if (confirmRestore) "업데이트 전으로 되돌릴까요?" else "자료를 들여올까요?") },
            text = { Text("지금 폰의 식단·설정을 " + (if (confirmRestore) "마지막 업데이트 직전 사본" else "zip의 것") + "으로 바꾸고 앱을 다시 켭니다. 다음 동기화에서 서버 것을 다시 받습니다.") },
            confirmButton = { TextButton(onClick = { val u = confirmImport; confirmImport = null; confirmRestore = false; vm.importData(u) }) { Text("바꾸기") } },
            dismissButton = { TextButton(onClick = { confirmImport = null; confirmRestore = false }) { Text("취소") } },
        )
    }
}

/** 계정 로그인 없이 별명 + 동기화 비밀번호. 같은 비밀번호를 넣은 폰끼리 식단을 같이 본다 */
@Composable
private fun SyncSection(vm: SettingsViewModel) {
    val mc = LocalMealColors.current
    val state by vm.syncState.collectAsStateWithLifecycle()
    var nick by remember { mutableStateOf(vm.nick) }
    var pw by remember { mutableStateOf("") }
    val hasPw = vm.hasPassword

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
            Button(onClick = { vm.saveSync(nick, pw); pw = "" }, enabled = !state.running && nick.isNotBlank() && (pw.isNotEmpty() || hasPw)) {
                Text(if (pw.isNotEmpty() || nick.trim() != vm.nick) "저장하고 동기화" else "지금 동기화")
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
