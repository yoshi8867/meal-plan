package com.yoshi0311.mealplan.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MenuDao {
    @Query("SELECT * FROM menus WHERE isDeleted = 0 ORDER BY name")
    fun observeAll(): Flow<List<Menu>>

    @Query("SELECT * FROM menus WHERE isDeleted = 0 ORDER BY name")
    suspend fun all(): List<Menu>

    @Query("SELECT * FROM menus WHERE isDeleted = 0 AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): Menu?

    @Query("SELECT * FROM menus WHERE id = :id")
    suspend fun byId(id: Int): Menu?

    @Query("SELECT * FROM menus WHERE serverId = :serverId")
    suspend fun byServerId(serverId: String): Menu?

    @Query("SELECT * FROM menus WHERE syncStatus = 'PENDING'")
    suspend fun pending(): List<Menu>

    @Insert suspend fun insert(m: Menu): Long
    @Update suspend fun update(m: Menu)
}

@Dao
interface PlanDao {
    @Query("""SELECT p.id, p.date, p.slot, p.ord, p.menuId, COALESCE(m.name, '') AS name, p.isOut, p.memo FROM plans p LEFT JOIN menus m ON m.id = p.menuId
        WHERE p.isDeleted = 0 AND p.date BETWEEN :from AND :to ORDER BY p.date, p.slot, p.ord""")
    fun observeCards(from: String, to: String): Flow<List<PlanCard>>

    /** 먹고 싶은 것 목록([WISH_DATE]) */
    @Query("""SELECT p.id, p.date, p.slot, p.ord, p.menuId, COALESCE(m.name, '') AS name, p.isOut, p.memo FROM plans p LEFT JOIN menus m ON m.id = p.menuId
        WHERE p.isDeleted = 0 AND p.date = :date ORDER BY p.slot, p.ord""")
    fun observeDay(date: String): Flow<List<PlanCard>>

    @Query("SELECT * FROM plans WHERE isDeleted = 0 AND date = :date AND slot = :slot ORDER BY ord")
    suspend fun slotList(date: String, slot: String): List<Plan>

    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun byId(id: Int): Plan?

    @Query("SELECT * FROM plans WHERE menuId = :menuId")
    suspend fun byMenu(menuId: Int): List<Plan>

    @Query("SELECT COUNT(*) FROM plans WHERE isDeleted = 0 AND menuId = :menuId")
    suspend fun countByMenu(menuId: Int): Int

    @Query("SELECT * FROM plans WHERE serverId = :serverId")
    suspend fun byServerId(serverId: String): Plan?

    @Query("SELECT * FROM plans WHERE syncStatus = 'PENDING'")
    suspend fun pending(): List<Plan>

    /** 메뉴별 먹은 횟수·마지막 날. 오늘 이전 카드 = 먹은 것 */
    @Query("SELECT menuId, COUNT(*) AS count, MAX(date) AS lastDate FROM plans WHERE isDeleted = 0 AND menuId IS NOT NULL AND date < :today GROUP BY menuId")
    fun observeStats(today: String): Flow<List<MenuStat>>

    @Query("SELECT menuId, COUNT(*) AS count, MAX(date) AS lastDate FROM plans WHERE isDeleted = 0 AND menuId IS NOT NULL AND date < :today GROUP BY menuId")
    suspend fun stats(today: String): List<MenuStat>

    @Insert suspend fun insert(p: Plan): Long
    @Update suspend fun update(p: Plan)
    @Update suspend fun updateAll(ps: List<Plan>)
}
