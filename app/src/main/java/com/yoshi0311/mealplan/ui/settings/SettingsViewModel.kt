package com.yoshi0311.mealplan.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.BuildConfig
import com.yoshi0311.mealplan.data.AppSettings
import com.yoshi0311.mealplan.data.Backup
import com.yoshi0311.mealplan.data.Release
import com.yoshi0311.mealplan.data.Updater
import com.yoshi0311.mealplan.data.sync.SyncApi
import com.yoshi0311.mealplan.data.sync.SyncManager
import com.yoshi0311.mealplan.data.sync.SyncSettings
import com.yoshi0311.mealplan.ui.MainActivity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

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
    fun checkUpdate() = work { updater.check()?.also { newRelease.value = it } ?: run { message.value = "최신 버전입니다 (${BuildConfig.VERSION_NAME})" } }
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

private const val FEEDBACK_MAX = 2000   // 서버(routes/meal.js)의 한도와 같다
