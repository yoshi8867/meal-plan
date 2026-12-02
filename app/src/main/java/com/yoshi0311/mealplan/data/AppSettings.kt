package com.yoshi0311.mealplan.data

import android.content.Context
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
}
