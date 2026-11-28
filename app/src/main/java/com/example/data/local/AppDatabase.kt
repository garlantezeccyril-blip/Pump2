package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "alert_rules")
data class AlertRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val baseAssetFilter: String = "",
    val minScore: Double = 65.0,
    val targetPhase: String = "ALL",
    val minRvol: Double = 1.2,
    val onlyPreCoinbase: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val isActive: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "detection_history")
data class DetectionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val baseAsset: String,
    val displayPair: String,
    val priceUsd: Double,
    val change24hPct: Double,
    val scoreTotal: Double,
    val phase: String,
    val isOnCoinbase: Boolean,
    val availableExchangesCsv: String,
    val matchedRuleName: String,
    val reasonsSummary: String,
    val falseRisksSummary: String,
    val detectedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "backtest_records")
data class BacktestRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val baseAsset: String,
    val timeframeLabel: String,
    val candleCount: Int,
    val feePct: Double,
    val spreadPct: Double,
    val slippagePct: Double,
    val oosNetReturnPct: Double,
    val oosWinRatePct: Double,
    val oosMaxDrawdownPct: Double,
    val tradeCount: Int,
    val executedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface AlertRuleDao {
    @Query("SELECT * FROM alert_rules ORDER BY createdAtMs DESC")
    fun observeAllRules(): Flow<List<AlertRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: AlertRuleEntity)

    @Query("UPDATE alert_rules SET isActive = :active WHERE id = :id")
    suspend fun setRuleActive(id: Int, active: Boolean)

    @Query("DELETE FROM alert_rules WHERE id = :id")
    suspend fun deleteRule(id: Int)

    @Query("SELECT COUNT(*) FROM alert_rules")
    suspend fun countRules(): Int
}

@Dao
interface DetectionHistoryDao {
    @Query("SELECT * FROM detection_history ORDER BY detectedAtMs DESC LIMIT 120")
    fun observeHistory(): Flow<List<DetectionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDetections(items: List<DetectionHistoryEntity>)

    @Query("DELETE FROM detection_history")
    suspend fun clearHistory()
}

@Dao
interface BacktestRecordDao {
    @Query("SELECT * FROM backtest_records ORDER BY executedAtMs DESC LIMIT 30")
    fun observeBacktests(): Flow<List<BacktestRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBacktest(record: BacktestRecordEntity)

    @Query("DELETE FROM backtest_records WHERE id = :id")
    suspend fun deleteBacktest(id: Int)
}

@Database(
    entities = [
        AlertRuleEntity::class,
        DetectionHistoryEntity::class,
        BacktestRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alertRuleDao(): AlertRuleDao
    abstract fun detectionHistoryDao(): DetectionHistoryDao
    abstract fun backtestRecordDao(): BacktestRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "isabelle_pulse.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
