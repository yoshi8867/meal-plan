package com.yoshi0311.mealplan.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [Menu::class, Plan::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun menuDao(): MenuDao
    abstract fun planDao(): PlanDao
}
