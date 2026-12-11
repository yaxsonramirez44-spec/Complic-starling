package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CompiledBuildDao {
    @Query("SELECT * FROM compiled_builds ORDER BY timestampMillis DESC")
    fun getAllBuilds(): Flow<List<CompiledBuildEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBuild(build: CompiledBuildEntity)

    @Query("DELETE FROM compiled_builds WHERE id = :id")
    suspend fun deleteBuildById(id: String)
}
