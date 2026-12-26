package com.yoshi0311.mealplan.ui.update

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.BuildConfig
import com.yoshi0311.mealplan.data.Release
import com.yoshi0311.mealplan.data.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 새 버전 확인과 설치. 달력 머리의 알림과 설정의 「앱 업데이트」가 같이 쓴다.
 * 앱을 열 때 한 번 조용히 묻고, 설정에서 누르면 결과를 말해 준다.
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(private val updater: Updater) : ViewModel() {
    /** 새 버전이 있으면 그 내용. 못 물어봤으면 그냥 없는 것으로 둔다 */
    var newRelease by mutableStateOf<Release?>(null); private set
    /** 묻거나 받는 중 */
    var busy by mutableStateOf(false); private set
    /** 확인·설치 결과 한 줄. 화면이 보여 준 뒤 [resultShown] 으로 비운다 */
    var result by mutableStateOf<String?>(null); private set
    /** 사용자가 눌러서 묻는 중이면 결과(최신·실패)를 말해 준다 */
    private var asked = false

    /** 마지막으로 답을 받은 때(elapsedRealtime). 못 물어봤으면 0 이라 다음에 바로 다시 묻는다 */
    private var checkedAt = 0L

    init { load() }

    /** 화면으로 돌아올 때마다. 켜 둔 채 며칠 써도 새 버전을 알 수 있게 다시 묻되, 방금 물었으면 건너뛴다 */
    fun onResume() {
        if (checkedAt == 0L || SystemClock.elapsedRealtime() - checkedAt >= RECHECK_MS) load()
    }

    /** 설정에서 누를 때. 조용히 묻는 중이었으면 그 답을 기다렸다가 말해 준다 */
    fun check() { asked = true; result = null; load() }

    private fun load() {
        if (busy) return
        busy = true
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { updater.check() }
            withContext(Dispatchers.Main) {
                busy = false
                r.onSuccess { newRelease = it; checkedAt = SystemClock.elapsedRealtime() }
                if (asked) result = r.fold({ if (it == null) "최신 버전입니다 (${BuildConfig.VERSION_NAME})" else null }, { "실패: ${it.message}" })
                asked = false
            }
        }
    }

    fun install() {
        val r = newRelease ?: return
        if (busy) return
        busy = true
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching { updater.install(r) }.getOrElse { "실패: ${it.message}" }
            withContext(Dispatchers.Main) { busy = false; result = msg ?: "설치 화면을 띄웁니다" }
        }
    }
    fun resultShown() { result = null }

    private companion object { const val RECHECK_MS = 10 * 60_000L }
}
