package com.yoshi0311.mealplan.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.yoshi0311.mealplan.BuildConfig
import com.yoshi0311.mealplan.data.Backup
import com.yoshi0311.mealplan.data.Release
import com.yoshi0311.mealplan.data.Updater
import com.yoshi0311.mealplan.ui.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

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
import android.os.Build
import com.yoshi0311.mealplan.data.sync.SyncApi
import com.yoshi0311.mealplan.data.sync.SyncManager
import org.json.JSONObject
import java.util.UUID
import com.yoshi0311.mealplan.data.sync.SyncSettings
import com.yoshi0311.mealplan.ui.theme.LocalMealColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val settings: AppSettings, val syncSettings: SyncSettings, private val sync: SyncManager,
    @ApplicationContext private val ctx: Context, private val updater: Updater, private val backup: Backup,
    private val api: SyncApi,
) : ViewModel() {
    val syncState = sync.state

    /** 버그·요청 보내기. 글이 그대로면 초안 id 도 그대로라, 답을 못 받아 다시 눌러도 서버에 두 번 안 생긴다 */
    val feedbackText = MutableStateFlow("")
    val feedbackSending = MutableStateFlow(false)
    val feedbackMessage = MutableStateFlow<String?>(null)
    private var feedbackId = UUID.randomUUID().toString()

    fun editFeedback(text: String) {
        val t = text.take(FEEDBACK_MAX)
        if (t == feedbackText.value) return
        feedbackText.value = t
        feedbackId = UUID.randomUUID().toString()
    }

    fun sendFeedback(isBug: Boolean) {
        val text = feedbackText.value.trim()
        if (text.isEmpty() || feedbackSending.value) return
        feedbackSending.value = true; feedbackMessage.value = null
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                api.feedback(JSONObject().put("id", feedbackId).put("kind", if (isBug) "bug" else "request").put("text", text)
                    .put("appVersion", BuildConfig.VERSION_NAME).put("device", "${Build.MODEL} · Android ${Build.VERSION.RELEASE}"))
            }.onSuccess {
                // 보내는 사이에 글을 고쳤으면(id 가 바뀜) 그 글은 지우지 않는다
                if (feedbackText.value.trim() == text) editFeedback("")
                feedbackMessage.value = "보냈습니다"
            }.onFailure { feedbackMessage.value = "못 보냈습니다: ${it.message}" }
            feedbackSending.value = false
        }
    }

    /** 앱 업데이트·자료 옮기기 결과 한 줄 */
    val message = MutableStateFlow<String?>(null)
    val newRelease = MutableStateFlow<Release?>(null)
    val busy = MutableStateFlow(false)
    val hasBeforeUpdate get() = backup.beforeUpdate.isFile

    /** 누를 때만 묻는다. 새 판이 있으면 newRelease 에 실어 확인 창을 띄운다 */
    fun checkUpdate() = work { updater.check()?.also { newRelease.value = it } ?: run { message.value = "최신 판입니다 (${BuildConfig.VERSION_NAME})" } }
    fun installUpdate(r: Release) = work { newRelease.value = null; message.value = updater.install(r) }

    fun exportData(uri: Uri) = work {
        ctx.contentResolver.openOutputStream(uri)!!.use { backup.export(it) }
        message.value = "자료를 내보냈습니다"
    }

    /** 고른 zip(없으면 업데이트 직전 사본)으로 갈아 끼우고 앱을 다시 켠다(열려 있던 DB·설정을 버리려고) */
    fun importData(uri: Uri?) = work {
        val err = if (uri == null) backup.beforeUpdate.inputStream().use { backup.import(it) }
                  else ctx.contentResolver.openInputStream(uri)!!.use { backup.import(it) }
        if (err != null) { message.value = err; return@work }
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Process.killProcess(Process.myPid())
    }

    private fun work(block: () -> Unit) {
        if (busy.value) return
        busy.value = true; message.value = null
        viewModelScope.launch(Dispatchers.IO) {
            runCatching(block).onFailure { message.value = "실패: ${it.message}" }
            busy.value = false
        }
    }

    /** 별명·비밀번호 저장 후 바로 동기화. pw가 비어 있으면 저장돼 있던 비밀번호를 그대로 둔다 */
    fun saveSync(nick: String, pw: String) {
        syncSettings.nick = nick
        if (pw.isNotEmpty()) syncSettings.setPassword(pw)
        viewModelScope.launch { sync.syncNow() }
    }
}

private val TIME_FMT = DateTimeFormatter.ofPattern("M월 d일 HH:mm")
private const val FEEDBACK_MAX = 2000   // 서버(routes/meal.js)의 한도와 같다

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
        UpdateSection(vm)
        FeedbackSection(vm)
    }
}

/** 버그 리포트·요청을 동기화 서버에 남긴다(같은 별명·비밀번호로). 개발하는 쪽이 나중에 모아서 읽는다 */
@Composable
private fun FeedbackSection(vm: SettingsViewModel) {
    val mc = LocalMealColors.current
    val text by vm.feedbackText.collectAsStateWithLifecycle()
    val sending by vm.feedbackSending.collectAsStateWithLifecycle()
    val msg by vm.feedbackMessage.collectAsStateWithLifecycle()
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
private fun UpdateSection(vm: SettingsViewModel) {
    val mc = LocalMealColors.current
    val busy by vm.busy.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val newRelease by vm.newRelease.collectAsStateWithLifecycle()
    var confirmImport by remember { mutableStateOf<Uri?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { if (it != null) vm.exportData(it) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirmImport = it }

    Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("앱 업데이트", fontSize = 15.sp)
        Text("지금 판 ${BuildConfig.VERSION_NAME}. 새 판이 있으면 달력 오른쪽 위에도 표시가 뜹니다. 덮어 까므로 식단·설정·동기화는 그대로 남고, 설치 직전에 자료 사본을 하나 만들어 둡니다.", fontSize = 12.sp, color = mc.mute)
        OutlinedButton(onClick = { vm.checkUpdate() }, enabled = !busy) { Text(if (busy) "하는 중…" else "앱 업데이트") }

        Text("자료 옮기기", fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
        Text("식단 DB와 설정을 zip 하나로 내보내고 들여옵니다. 동기화 비밀번호는 담지 않습니다.", fontSize = 12.sp, color = mc.mute)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { save.launch("뭐먹-자료.zip") }, enabled = !busy) { Text("내보내기") }
            OutlinedButton(onClick = { open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, enabled = !busy) { Text("들여오기") }
        }
        if (vm.hasBeforeUpdate) TextButton(onClick = { confirmRestore = true }, enabled = !busy) { Text("업데이트 전으로 되돌리기") }
        msg?.let { Text(it, fontSize = 12.sp, color = mc.mute) }
    }

    newRelease?.let { r ->
        AlertDialog(
            onDismissRequest = { vm.newRelease.value = null },
            title = { Text("새 판 ${r.name}") },
            text = { Text(r.notes.ifBlank { "고친 것 설명이 없습니다." } + "\n\n받아서 서명을 확인한 뒤 설치 화면을 띄웁니다.") },
            confirmButton = { TextButton(onClick = { vm.installUpdate(r) }) { Text("받아서 설치") } },
            dismissButton = { TextButton(onClick = { vm.newRelease.value = null }) { Text("나중에") } },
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
