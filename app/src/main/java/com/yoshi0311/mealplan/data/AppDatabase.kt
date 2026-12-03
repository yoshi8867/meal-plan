package com.yoshi0311.mealplan.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Menu::class, Plan::class], version = 4, autoMigrations = [AutoMigration(from = 3, to = 4)]) // 4: plans.menuId nullable(메모만 카드)
abstract class AppDatabase : RoomDatabase() {
    abstract fun menuDao(): MenuDao
    abstract fun planDao(): PlanDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE plans ADD COLUMN memo TEXT") }
}

/** 외식/집밥을 카드로 내림. 기존 카드는 그때의 메뉴 값을 물려받는다 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE plans ADD COLUMN isOut INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE plans SET isOut = (SELECT isOut FROM menus WHERE menus.id = plans.menuId)")
    }
}
