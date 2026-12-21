package com.yoshi0311.mealplan.ui.settings

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.AppSettings
import com.yoshi0311.mealplan.data.Backup
import com.yoshi0311.mealplan.data.sync.SyncApi
import com.yoshi0311.mealplan.data.sync.SyncManager
import com.yoshi0311.mealplan.data.sync.SyncSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 설정 화면: 스위치 둘, 동기화 별명·비밀번호, 자료 옮기기, 버그·요청 보내기. 앱 업데이트는 UpdateViewModel */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: AppSettings, private val syncSettings: SyncSettings, private val sync: SyncManager,
    private val backup: Backup, private val api: SyncApi,
) : ViewModel() {
    // ── 스위치 ──
    var fillEmptyFirst by mutableStateOf(settings.fillEmptyFirst); private set
    fun chooseFillEmptyFirst(v: Boolean) { fillEmptyFirst = v; settings.fillEmptyFirst = v }
    val showMemo get() = settings.showMemo
    fun chooseShowMemo(v: Boolean) { settings.showMemo = v }

    // ── 동기화 ──
    val syncState = sync.state
    var nick by mutableStateOf(syncSettings.nick); private set
    var hasPassword by mutableStateOf(syncSettings.hasPassword); private set

    /** 별명·비밀번호 저장 후 바로 동기화. pw가 비어 있으면 저장돼 있던 비밀번호를 그대로 둔다 */
    fun saveSync(nick: String, pw: String) {
        syncSettings.nick = nick
        if (pw.isNotEmpty()) syncSettings.setPassword(pw)
        this.nick = syncSettings.nick; hasPassword = syncSettings.hasPassword
        viewModelScope.launch { sync.syncNow() }
    }

    // ── 자료 옮기기 ──
    /** 결과 한 줄 */
    var message by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    val hasBeforeUpdate get() = backup.beforeUpdate.isFile

    fun exportData(uri: Uri) = work { backup.exportTo(uri); "자료를 내보냈습니다" }

    /** 고른 zip(없으면 업데이트 직전 사본)으로 갈아 끼우고 앱을 다시 켠다 */
    fun importData(uri: Uri?) = work { backup.importFrom(uri) ?: run { backup.restartApp(); null } }

    /** IO 스레드에서 하고, 돌려준 말(실패하면 까닭)을 [message] 에 싣는다 */
    private fun work(block: () -> String?) {
        if (busy) return
        busy = true; message = null
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) { runCatching(block).getOrElse { "실패: ${it.message}" } }
            message = msg; busy = false
        }
    }

    // ── 버그·요청 보내기 ──
    /** 글이 그대로면 초안 id 도 그대로라, 답을 못 받아 다시 눌러도 서버에 두 번 안 생긴다 */
    var feedbackText by mutableStateOf(""); private set
    var feedbackSending by mutableStateOf(false); private set
    var feedbackMessage by mutableStateOf<String?>(null); private set
    private var feedbackId = UUID.randomUUID().toString()

    fun editFeedback(text: String) {
        val t = text.take(FEEDBACK_MAX)
        if (t == feedbackText) return
        feedbackText = t
        feedbackId = UUID.randomUUID().toString()
    }

    fun sendFeedback(isBug: Boolean) {
        val text = feedbackText.trim()
        if (text.isEmpty() || feedbackSending) return
        feedbackSending = true; feedbackMessage = null
        val id = feedbackId
        viewModelScope.launch {
            val sent = withContext(Dispatchers.IO) { runCatching { api.feedback(id, isBug, text) } }
            // 보내는 사이에 글을 고쳤으면(id 가 바뀜) 그 글은 지우지 않는다
            if (sent.isSuccess && feedbackText.trim() == text) editFeedback("")
            feedbackMessage = sent.fold({ "보냈습니다" }, { "못 보냈습니다: ${it.message}" })
            feedbackSending = false
        }
    }
}

private const val FEEDBACK_MAX = 2000   // 서버(routes/meal.js)의 한도와 같다
