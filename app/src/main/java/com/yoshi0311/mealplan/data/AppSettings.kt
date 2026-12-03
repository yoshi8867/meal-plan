package com.yoshi0311.mealplan.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** ponytail: 설정 몇 개는 SharedPreferences로 충분 */
@Singleton
class AppSettings @Inject constructor(@ApplicationContext ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** 카드 추가 위치: true = 점심 비었으면 점심부터, false = 무조건 맨 끝(저녁) */
    var fillEmptyFirst: Boolean
        get() = p.getBoolean("fill_empty_first", false)
        set(v) = p.edit().putBoolean("fill_empty_first", v).apply()

    /** 달력 카드에 메모 글을 보일지(true) 말풍선만 띄울지(false). 화면이 바로 따라오게 Compose state로 */
    private val _showMemo = mutableStateOf(p.getBoolean("show_memo", true))
    var showMemo: Boolean
        get() = _showMemo.value
        set(v) { _showMemo.value = v; p.edit().putBoolean("show_memo", v).apply() }
}
