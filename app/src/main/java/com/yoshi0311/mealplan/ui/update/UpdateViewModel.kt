package com.yoshi0311.mealplan.ui.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.mealplan.data.Release
import com.yoshi0311.mealplan.data.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** 달력 머리의 새 버전 알림: 열 때 한 번 조용히 묻고, 누르면 받아서 설치한다 */
@HiltViewModel
class UpdateViewModel @Inject constructor(private val updater: Updater) : ViewModel() {
    /** 새 버전이 있으면 그 내용. 못 물어봤으면 그냥 없는 것으로 둔다 */
    var newRelease by mutableStateOf<Release?>(null); private set
    var updating by mutableStateOf(false); private set
    /** 설치를 시도한 결과 한 줄. 화면이 띠에 띄운 뒤 [resultShown] 으로 비운다 */
    var result by mutableStateOf<String?>(null); private set

    init { viewModelScope.launch(Dispatchers.IO) { newRelease = runCatching { updater.check() }.getOrNull() } }

    fun install() {
        val r = newRelease ?: return
        if (updating) return
        updating = true
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching { updater.install(r) }.getOrElse { "실패: ${it.message}" }
            withContext(Dispatchers.Main) { updating = false; result = msg ?: "설치 화면을 띄웁니다" }
        }
    }
    fun resultShown() { result = null }
}
