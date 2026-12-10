package com.yoshi0311.mealplan.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 옛 판 DB 가 지금 판까지 올라가도 자료가 남는지. app/schemas 의 옛 모양에서 시작한다.
 * DB 판을 올릴 때마다 Migration 을 쓰고 여기 끝 판 번호와 Migration 목록을 함께 늘린다.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun from1ToLatestKeepsData() {
        helper.createDatabase(DB, 1).use {
            it.execSQL("INSERT INTO menus (id, name, isOut, serverId, syncStatus, localUpdatedAt, isDeleted) VALUES (1, '김치찌개', 1, 's1', 'SYNCED', 5, 0)")
            it.execSQL("INSERT INTO plans (id, date, slot, menuId, ord, serverId, syncStatus, localUpdatedAt, isDeleted) VALUES (1, '2026-12-10', 'DINNER', 1, 0, 'p1', 'SYNCED', 5, 0)")
        }
        // 3→4 는 AutoMigration 이라 helper 가 알아서 붙인다
        helper.runMigrationsAndValidate(DB, 4, true, MIGRATION_1_2, MIGRATION_2_3).use { db ->
            db.query("SELECT name, serverId FROM menus").use { c ->
                assertTrue(c.moveToFirst()); assertEquals("김치찌개", c.getString(0)); assertEquals("s1", c.getString(1))
            }
            db.query("SELECT menuId, isOut, memo, serverId FROM plans").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
                assertEquals(1, c.getInt(1))   // 2→3: 카드가 메뉴의 외식 값을 물려받는다
                assertTrue(c.isNull(2))
                assertEquals("p1", c.getString(3))
            }
        }
    }

    private companion object { const val DB = "migration-test.db" }
}
