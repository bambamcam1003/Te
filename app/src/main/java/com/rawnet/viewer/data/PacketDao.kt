package com.rawnet.viewer.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PacketDao {

    @Insert
    suspend fun insertAll(packets: List<PacketEntity>)

    @Query("SELECT * FROM packets ORDER BY id DESC LIMIT :limit")
    fun observeLatestDesc(limit: Int): Flow<List<PacketEntity>>

    @Query("SELECT * FROM packets WHERE id = :id")
    suspend fun getById(id: Long): PacketEntity?

    @Query("SELECT * FROM packets ORDER BY id ASC")
    suspend fun getAllForExport(): List<PacketEntity>

    @Query("DELETE FROM packets")
    suspend fun clearAll()

    @Query("DELETE FROM packets WHERE id NOT IN (SELECT id FROM packets ORDER BY id DESC LIMIT :keep)")
    suspend fun trimToLast(keep: Int)

    @Query("SELECT COUNT(*) FROM packets")
    fun observeCount(): Flow<Int>
}
