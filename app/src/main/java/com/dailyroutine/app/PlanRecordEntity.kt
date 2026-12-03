package com.dailyroutine.app

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/** One dated plan item, template, or applied-template marker stored as an independent Room row. */
@Entity(
    tableName = "plan_records",
    indices = [Index(value = ["recordType", "recordDate"]), Index(value = ["recordType", "sortOrder"])]
)
data class PlanRecordEntity(
    @PrimaryKey val recordKey: String,
    val recordType: String,
    val recordDate: String?,
    val sortOrder: Int,
    val payloadJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface PlanRecordDao {
    @Query("SELECT * FROM plan_records ORDER BY recordType, recordDate, sortOrder, recordKey")
    suspend fun getAll(): List<PlanRecordEntity>

    @Query("SELECT * FROM plan_records WHERE recordType = :type ORDER BY recordDate, sortOrder, recordKey")
    suspend fun getByType(type: String): List<PlanRecordEntity>

    @Query("SELECT * FROM plan_records WHERE recordType = :type AND recordDate = :date ORDER BY sortOrder, recordKey")
    suspend fun getByTypeAndDate(type: String, date: String): List<PlanRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<PlanRecordEntity>)

    @Query("DELETE FROM plan_records WHERE recordType = :type")
    suspend fun deleteByType(type: String)

    @Query("DELETE FROM plan_records")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceType(type: String, records: List<PlanRecordEntity>) {
        deleteByType(type)
        if (records.isNotEmpty()) upsertAll(records)
    }

    @Transaction
    suspend fun replaceAll(records: List<PlanRecordEntity>) {
        deleteAll()
        if (records.isNotEmpty()) upsertAll(records)
    }
}
