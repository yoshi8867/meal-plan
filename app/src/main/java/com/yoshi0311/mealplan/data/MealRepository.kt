package com.yoshi0311.mealplan.data

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** 카드·메뉴 쓰기는 전부 여기로. 쓰기마다 PENDING 표시 → 동기화가 나중에 가져감 */
@Singleton
class MealRepository @Inject constructor(
    private val menuDao: MenuDao,
    private val planDao: PlanDao,
) {
    fun cards(from: LocalDate, to: LocalDate): Flow<List<PlanCard>> = planDao.observeCards(from.toString(), to.toString())
    fun menus(): Flow<List<Menu>> = menuDao.observeAll()
    fun stats(): Flow<List<MenuStat>> = planDao.observeStats(LocalDate.now().toString())
    suspend fun search(q: String): List<Menu> = menuDao.search(q)
    suspend fun statsNow(): List<MenuStat> = planDao.stats(LocalDate.now().toString())

    /** 이름으로 메뉴 찾거나 만들기. 있으면 외식 여부만 갱신 */
    suspend fun upsertMenu(name: String, isOut: Boolean): Menu {
        val n = name.trim()
        val found = menuDao.byName(n)
        if (found != null) {
            if (found.isOut != isOut) menuDao.update(found.copy(isOut = isOut, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
            return found.copy(isOut = isOut)
        }
        val m = Menu(name = n, isOut = isOut)
        return m.copy(id = menuDao.insert(m).toInt())
    }

    suspend fun renameMenu(id: Int, name: String, isOut: Boolean) {
        val m = menuDao.byId(id) ?: return
        menuDao.update(m.copy(name = name.trim(), isOut = isOut, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
    }

    suspend fun deleteMenu(id: Int) {
        val m = menuDao.byId(id) ?: return
        menuDao.update(m.copy(isDeleted = true, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
    }

    /** 카드 추가. fillEmptyFirst면 점심 비었을 때 점심, 아니면 저녁 끝 */
    suspend fun addCard(date: LocalDate, name: String, isOut: Boolean, fillEmptyFirst: Boolean, slotOverride: String? = null, memo: String? = null): Plan {
        val menu = upsertMenu(name, isOut)
        val d = date.toString()
        val slot = slotOverride ?: if (fillEmptyFirst && planDao.slotList(d, Slot.LUNCH).isEmpty()) Slot.LUNCH else Slot.DINNER
        val ord = planDao.slotList(d, slot).size
        val p = Plan(date = d, slot = slot, menuId = menu.id, ord = ord, memo = memo?.trim()?.ifEmpty { null })
        return p.copy(id = planDao.insert(p).toInt())
    }

    /** 카드를 (date, slot)의 index 자리로. 같은 칸 안 재배치 포함 */
    suspend fun moveCard(id: Int, date: LocalDate, slot: String, index: Int) {
        val p = planDao.byId(id) ?: return
        val d = date.toString()
        val from = planDao.slotList(p.date, p.slot).filter { it.id != id }
        val to = if (p.date == d && p.slot == slot) from.toMutableList() else planDao.slotList(d, slot).toMutableList()
        to.add(index.coerceIn(0, to.size), p)
        val t = now()
        val changed = mutableListOf<Plan>()
        from.forEachIndexed { i, x -> if (x.ord != i) changed += x.copy(ord = i, syncStatus = SyncStatus.PENDING, localUpdatedAt = t) }
        to.forEachIndexed { i, x -> changed += x.copy(date = d, slot = slot, ord = i, syncStatus = SyncStatus.PENDING, localUpdatedAt = t) }
        planDao.updateAll(changed)
    }

    suspend fun editCard(id: Int, name: String, isOut: Boolean, memo: String? = null) {
        val p = planDao.byId(id) ?: return
        val menu = upsertMenu(name, isOut)
        val m = memo?.trim()?.ifEmpty { null }
        if (menu.id != p.menuId || m != p.memo) planDao.update(p.copy(menuId = menu.id, memo = m, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
    }

    suspend fun deleteCard(id: Int) {
        val p = planDao.byId(id) ?: return
        planDao.update(p.copy(isDeleted = true, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
        // 뒤 카드 ord 당기기
        planDao.slotList(p.date, p.slot).forEachIndexed { i, x -> if (x.ord != i) planDao.update(x.copy(ord = i)) }
    }

    /** 되돌리기용 스냅샷: 카드 하나의 위치 */
    suspend fun snapshot(id: Int): Plan? = planDao.byId(id)
    suspend fun restore(p: Plan) = moveCard(p.id, LocalDate.parse(p.date), p.slot, p.ord)

    private fun now() = System.currentTimeMillis()
}
