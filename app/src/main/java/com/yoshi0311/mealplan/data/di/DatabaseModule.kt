package com.yoshi0311.mealplan.data.di

import android.content.Context
import androidx.room.Room
import com.yoshi0311.mealplan.data.AppDatabase
import com.yoshi0311.mealplan.data.MIGRATION_1_2
import com.yoshi0311.mealplan.data.MIGRATION_2_3
import com.yoshi0311.mealplan.data.MenuDao
import com.yoshi0311.mealplan.data.PlanDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class DatabaseModule {
    @Provides fun menuDao(db: AppDatabase): MenuDao = db.menuDao()
    @Provides fun planDao(db: AppDatabase): PlanDao = db.planDao()

    @Provides
    @Singleton
    fun db(@ApplicationContext ctx: Context): AppDatabase =
        Room.databaseBuilder(ctx, AppDatabase::class.java, "meal_plan.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
}
