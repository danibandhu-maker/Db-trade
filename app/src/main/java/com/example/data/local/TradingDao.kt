package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TradingDao {

    // Orders
    @Query("SELECT * FROM trade_orders ORDER BY createdAt DESC")
    fun observeAllOrders(): Flow<List<TradeOrderEntity>>

    @Query("SELECT * FROM trade_orders WHERE status = 'OPEN' ORDER BY createdAt DESC")
    fun observeOpenOrders(): Flow<List<TradeOrderEntity>>

    @Query("SELECT * FROM trade_orders WHERE dateKey = :dateKey ORDER BY createdAt DESC")
    fun observeOrdersForDate(dateKey: String): Flow<List<TradeOrderEntity>>

    @Query("SELECT * FROM trade_orders WHERE dateKey = :dateKey ORDER BY createdAt DESC")
    suspend fun getOrdersForDateOnce(dateKey: String): List<TradeOrderEntity>

    @Query("SELECT * FROM trade_orders WHERE status = 'OPEN'")
    suspend fun getOpenOrdersOnce(): List<TradeOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: TradeOrderEntity): Long

    @Update
    suspend fun updateOrder(order: TradeOrderEntity)

    @Query("DELETE FROM trade_orders WHERE mode = 'PAPER'")
    suspend fun clearPaperOrders()

    // AI Signals
    @Query("SELECT * FROM alchemist_signals ORDER BY createdAt DESC LIMIT 30")
    fun observeSignals(): Flow<List<AlchemistSignalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSignal(signal: AlchemistSignalEntity): Long

    @Query("UPDATE alchemist_signals SET isExecuted = 1 WHERE id = :signalId")
    suspend fun markSignalExecuted(signalId: Long)

    // WhatsApp Logs
    @Query("SELECT * FROM whatsapp_logs ORDER BY createdAt DESC LIMIT 80")
    fun observeWhatsAppLogs(): Flow<List<WhatsAppLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWhatsAppLog(log: WhatsAppLogEntity): Long

    @Query("DELETE FROM whatsapp_logs")
    suspend fun clearWhatsAppLogs()

    // EOD Reports
    @Query("SELECT * FROM eod_reports ORDER BY generatedAt DESC LIMIT 30")
    fun observeEodReports(): Flow<List<EodReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEodReport(report: EodReportEntity): Long

    @Query("UPDATE eod_reports SET whatsappSent = 1 WHERE id = :reportId")
    suspend fun markReportWhatsAppSent(reportId: Long)

    // Broker Configs
    @Query("SELECT * FROM broker_configs ORDER BY displayName ASC")
    fun observeBrokerConfigs(): Flow<List<BrokerConfigEntity>>

    @Query("SELECT * FROM broker_configs WHERE brokerType = :brokerType LIMIT 1")
    suspend fun getBrokerConfig(brokerType: String): BrokerConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBrokerConfig(config: BrokerConfigEntity)

    // Backtest Runs
    @Query("SELECT * FROM backtest_runs ORDER BY createdAt DESC LIMIT 25")
    fun observeBacktestRuns(): Flow<List<BacktestRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBacktestRun(run: BacktestRunEntity): Long

    @Query("DELETE FROM backtest_runs WHERE id = :id")
    suspend fun deleteBacktestRun(id: Long)
}
