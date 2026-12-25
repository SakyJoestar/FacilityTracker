package com.example.accessoriesmanager.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.accessoriesmanager.local.entity.CutoffEntity

@Dao
interface CutoffDao {

    @Query("SELECT * FROM cutoffs")
    suspend fun getAll(): List<CutoffEntity>

    @Upsert
    suspend fun upsert(item: CutoffEntity)

    @Upsert
    suspend fun upsertAll(items: List<CutoffEntity>)

    @Query("DELETE FROM cutoffs WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM cutoffs")
    suspend fun clear()

    @Transaction
    suspend fun replaceAll(items: List<CutoffEntity>) {
        clear()
        upsertAll(items)
    }
}
