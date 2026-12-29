package com.ns1.signalfx.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SignalDao {

    @Query("SELECT * FROM signals ORDER BY id DESC")
    fun getAllItems(): Flow<List<Signal>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(signal: Signal)

    @Query("UPDATE signals SET result = :result, profitPips = :profitPips, profitUsd = :profitUsd, closeTimestamp = :closeTimestamp WHERE signalId = :signalId")
    suspend fun updateSignalResult(signalId: String, result: String?, profitPips: String?, profitUsd: String?, closeTimestamp: String?)

    @Query("DELETE FROM signals WHERE id NOT IN (SELECT id FROM signals ORDER BY id DESC LIMIT 500)")
    suspend fun trimItems()

    @Transaction
    suspend fun insertAndTrim(signal: Signal) {
        insertItem(signal)
        trimItems()
    }

    @Query("DELETE FROM signals")
    suspend fun clearAll()
}
