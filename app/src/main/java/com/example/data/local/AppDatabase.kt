package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TradeOrderEntity::class,
        AlchemistSignalEntity::class,
        WhatsAppLogEntity::class,
        EodReportEntity::class,
        BrokerConfigEntity::class,
        BacktestRunEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tradingDao(): TradingDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `backtest_runs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `underlying` TEXT NOT NULL,
                        `strategyId` TEXT NOT NULL,
                        `strategyTitle` TEXT NOT NULL,
                        `periodLabel` TEXT NOT NULL,
                        `dataSource` TEXT NOT NULL,
                        `fromDate` TEXT NOT NULL,
                        `toDate` TEXT NOT NULL,
                        `startingCapital` REAL NOT NULL,
                        `endingCapital` REAL NOT NULL,
                        `netPnl` REAL NOT NULL,
                        `totalReturnPct` REAL NOT NULL,
                        `winRatePct` REAL NOT NULL,
                        `profitFactor` REAL NOT NULL,
                        `maxDrawdownPct` REAL NOT NULL,
                        `sharpeRatio` REAL NOT NULL,
                        `totalTrades` INTEGER NOT NULL,
                        `totalCharges` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `trade_orders` ADD COLUMN `initialStopLoss` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `trade_orders` ADD COLUMN `peakPrice` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `trade_orders` ADD COLUMN `trailingStage` TEXT NOT NULL DEFAULT 'WAITING'")
                db.execSQL("ALTER TABLE `trade_orders` ADD COLUMN `trailingEnabled` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE `trade_orders` SET `initialStopLoss` = `stopLoss` WHERE `initialStopLoss` = 0.0")
                db.execSQL("UPDATE `trade_orders` SET `peakPrice` = `entryPrice` WHERE `peakPrice` = 0.0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "alchemist_algo.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
