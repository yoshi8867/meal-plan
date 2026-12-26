package com.yoshi0311.mealplan.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 메뉴 pool. 식당·요리 구분 없이 한 테이블. isOut은 카드 만들 때 미리 맞춰 주는 기본값일 뿐이고 실제 외식/집밥은 카드(Plan.isOut)가 가진다. 동기화 컬럼은 ledger와 같은 꼴 */
@Entity(tableName = "menus", indices = [Index("name")])
data class Menu(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val isOut: Boolean,
    val serverId: String? = null,
    val syncStatus: String = SyncStatus.PENDING,
    val localUpdatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

object Slot {
    const val LUNCH = "LUNCH"
    const val DINNER = "DINNER"
}

/**
 * "먹고 싶은 것" 목록의 카드가 갖는 날짜. 표를 따로 두지 않고, 아직 날짜가 없는 카드를 이 약속된 날짜(점심 칸)에 꽂아 둔다.
 * 그래서 동기화·메모·옮기기가 보통 카드와 똑같이 돈다(서버는 날짜 꼴만 본다). 달력 범위 밖이고 "오늘 이전"도 아니라 통계에 안 잡힌다.
 */
const val WISH_DATE = "9999-12-31"

/** 어느 날 어느 끼니에 꽂힌 카드. 같은 (date, slot) 안에서 ord 순 */
@Entity(
    tableName = "plans",
    foreignKeys = [ForeignKey(entity = Menu::class, parentColumns = ["id"], childColumns = ["menuId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("date"), Index("menuId")],
)
data class Plan(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String,          // yyyy-MM-dd
    val slot: String,          // Slot.LUNCH | Slot.DINNER
    val menuId: Int?,          // null = 메모만 있는 카드
    val ord: Int = 0,
    val memo: String? = null,   // 메뉴 인스턴스(카드)에 붙는 메모. 옮기면 따라감
    val isOut: Boolean = false, // 이 카드의 외식/집밥. 같은 메뉴라도 카드마다 다를 수 있음
    val serverId: String? = null,
    val syncStatus: String = SyncStatus.PENDING,
    val localUpdatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
}

/** 화면용: 카드 + 메뉴 이름. isOut은 카드의 값 */
data class PlanCard(
    val id: Int,
    val date: String,
    val slot: String,
    val ord: Int,
    val menuId: Int?,
    val name: String,          // 메모만 있는 카드는 ""
    val isOut: Boolean,
    val memo: String? = null,
)

/** 메뉴별 집계: 오늘 이전 카드 수와 마지막 날 */
data class MenuStat(val menuId: Int, val count: Int, val lastDate: String?)
