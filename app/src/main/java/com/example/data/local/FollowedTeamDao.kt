package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FollowedTeamDao {
  @Query("SELECT * FROM followed_teams ORDER BY addedAtMillis ASC")
  fun observeAll(): Flow<List<FollowedTeamEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(team: FollowedTeamEntity)

  @Query("DELETE FROM followed_teams WHERE id = :teamId")
  suspend fun deleteById(teamId: String)
}
