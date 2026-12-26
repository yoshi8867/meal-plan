package com.yoshi0311.mealplan.data

import com.yoshi0311.mealplan.data.sync.SyncManager
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** 카드·메뉴 쓰기는 전부 여기로. 쓰기마다 PENDING 표시 + sync.requestSync() → 잠시 뒤 동기화가 가져감 */
@Singleton
class MealRepository @Inject constructor(
    private val menuDao: MenuDao,
    private val planDao: PlanDao,
    private val sync: SyncManager,
) {
    fun cards(from: LocalDate, to: LocalDate): Flow<List<PlanCard>> = planDao.observeCards(from.toString(), to.toString())
    /** 위시리스트 목록 */
    fun wishes(): Flow<List<PlanCard>> = planDao.observeDay(WISH_DATE)
    fun menus(): Flow<List<Menu>> = menuDao.observeAll()
    fun stats(): Flow<List<MenuStat>> = planDao.observeStats(LocalDate.now().toString())
    /** 부분 일치 + 초성 검색. 메뉴 수가 적어 전부 읽어 걸러낸다 */
    suspend fun search(q: String): List<Menu> = menuDao.all().filter { hangulMatch(it.name, q) }.take(8)
    suspend fun statsNow(): List<MenuStat> = planDao.stats(LocalDate.now().toString())

    suspend fun findMenu(name: String): Menu? = menuDao.byName(name.trim())

    /**
     * 이름으로 메뉴 찾거나 만들기. 새로 만들 때 isOut이 그 메뉴의 기본값이 된다.
     * 이미 있으면 기본값은 그대로 둔다(카드에서 고른 외식/집밥은 그 카드만의 것). 메뉴 탭에서 등록할 때만 setDefault로 덮어쓴다.
     */
    suspend fun upsertMenu(name: String, isOut: Boolean, setDefault: Boolean = false): Menu {
        val n = name.trim()
        val found = menuDao.byName(n)
        if (found != null) {
            if (!setDefault || found.isOut == isOut) return found
            menuDao.update(found.copy(isOut = isOut, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
            sync.requestSync()
            return found.copy(isOut = isOut)
        }
        val m = Menu(name = n, isOut = isOut)
        return m.copy(id = menuDao.insert(m).toInt()).also { sync.requestSync() }
    }

    /** isOut = 메뉴 기본값도 같이 바꿀 때만(메뉴 탭). null이면 기본값은 건드리지 않는다 */
    suspend fun renameMenu(id: Int, name: String, isOut: Boolean? = null) {
        val m = menuDao.byId(id) ?: return
        val n = name.trim()
        // 이미 있는 다른 메뉴 이름으로 바꾸면 둘을 합친다: 카드를 그쪽으로 옮기고 이쪽은 지움
        val same = menuDao.byName(n)
        if (same != null && same.id != id) {
            planDao.updateAll(planDao.byMenu(id).map { it.copy(menuId = same.id, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()) })
            if (isOut != null && isOut != same.isOut) menuDao.update(same.copy(isOut = isOut, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
            menuDao.update(m.copy(isDeleted = true, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
            sync.requestSync()
            return
        }
        menuDao.update(m.copy(name = n, isOut = isOut ?: m.isOut, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
        sync.requestSync()
    }

    suspend fun deleteMenu(id: Int) {
        val m = menuDao.byId(id) ?: return
        menuDao.update(m.copy(isDeleted = true, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
        sync.requestSync()
    }

    /** 카드 추가. fillEmptyFirst면 점심 비었을 때 점심, 아니면 저녁 끝 */
    suspend fun addCard(date: LocalDate, name: String, isOut: Boolean, fillEmptyFirst: Boolean, slotOverride: String? = null, memo: String? = null): Plan {
        val menu = if (name.isBlank()) null else upsertMenu(name, isOut) // 이름 없으면 메모만 있는 카드
        val d = date.toString()
        val slot = slotOverride ?: if (fillEmptyFirst && planDao.slotList(d, Slot.LUNCH).isEmpty()) Slot.LUNCH else Slot.DINNER
        val ord = planDao.slotList(d, slot).size
        val p = Plan(date = d, slot = slot, menuId = menu?.id, ord = ord, memo = memo?.trim()?.ifEmpty { null }, isOut = menu != null && isOut)
        return p.copy(id = planDao.insert(p).toInt()).also { sync.requestSync() }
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
        sync.requestSync()
    }

    suspend fun editCard(id: Int, name: String, isOut: Boolean, memo: String? = null) {
        val p = planDao.byId(id) ?: return
        val n = name.trim()
        // 카드에서 이름을 바꾸면: 이미 있는 메뉴면 그 메뉴로 옮기고, 처음 보는 이름이면 새 메뉴로 따로 등록.
        // 다만 이 카드가 원래 메뉴의 유일한 카드면 메뉴 자체를 고친 것으로 본다(메뉴 탭에서 고치는 것과 같음):
        // 새 이름이면 메뉴 이름이 바뀌고, 이미 있는 메뉴 이름이면 그쪽으로 합쳐지며 원래 메뉴는 지워진다.
        val old = p.menuId?.let { menuDao.byId(it) }
        val menu = if (n.isEmpty()) null // 이름을 지우면 메모만 있는 카드가 된다
            else if (old != null && !old.name.equals(n, ignoreCase = true) && planDao.countByMenu(old.id) == 1) { renameMenu(old.id, n); menuDao.byName(n)!! }
            else upsertMenu(n, isOut)
        val m = memo?.trim()?.ifEmpty { null }
        if (menu?.id != p.menuId || m != p.memo || isOut != p.isOut) planDao.update(p.copy(menuId = menu?.id, memo = m, isOut = menu != null && isOut, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
        sync.requestSync()
    }

    suspend fun deleteCard(id: Int) {
        val p = planDao.byId(id) ?: return
        planDao.update(p.copy(isDeleted = true, syncStatus = SyncStatus.PENDING, localUpdatedAt = now()))
        // 뒤 카드 ord 당기기
        val t = now()
        planDao.slotList(p.date, p.slot).forEachIndexed { i, x -> if (x.ord != i) planDao.update(x.copy(ord = i, syncStatus = SyncStatus.PENDING, localUpdatedAt = t)) }
        sync.requestSync()
    }

    /** 되돌리기용 스냅샷: 카드 하나의 위치 */
    suspend fun snapshot(id: Int): Plan? = planDao.byId(id)
    suspend fun restore(p: Plan) {
        // 지운 카드를 되돌리는 것이면 먼저 살린 뒤 제자리로 끼운다
        planDao.byId(p.id)?.takeIf { it.isDeleted }?.let { planDao.update(it.copy(isDeleted = false, syncStatus = SyncStatus.PENDING, localUpdatedAt = now())) }
        moveCard(p.id, LocalDate.parse(p.date), p.slot, p.ord)
    }

    private fun now() = System.currentTimeMillis()
}
