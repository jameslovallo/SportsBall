package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [FollowedTeamEntity::class], version = 1, exportSchema = false)
abstract class SportsBallDatabase : RoomDatabase() {
  abstract fun followedTeamDao(): FollowedTeamDao

  companion object {
    @Volatile private var instance: SportsBallDatabase? = null

    fun getInstance(context: Context): SportsBallDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                SportsBallDatabase::class.java,
                "sportsball.db",
              )
              .build()
              .also { instance = it }
        }
  }
}
