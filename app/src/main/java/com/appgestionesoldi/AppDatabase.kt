package com.appgestionesoldi.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.appgestionesoldi.Account
import com.appgestionesoldi.AccountDao
import com.appgestionesoldi.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.appgestionesoldi.utils.Categories

@Database(entities = [Transaction::class, Category::class, CategoryRule::class, PendingPayment::class, SavingsGoal::class, MerchantAlias::class, Account::class], version = 8, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun pendingPaymentDao(): PendingPaymentDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun merchantAliasDao(): MerchantAliasDao
    abstract fun accountDao(): AccountDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "finance_database"
                )
                .addCallback(AppDatabaseCallback())
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
                INSTANCE = instance
                instance
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `categories` ADD COLUMN `budget` REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `category_rules` (`merchantKey` TEXT NOT NULL, `category` TEXT NOT NULL, PRIMARY KEY(`merchantKey`))")
                insertMissingDefaults(db)
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'import'")
                db.execSQL("CREATE TABLE IF NOT EXISTS `pending_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` REAL NOT NULL, `merchant` TEXT NOT NULL, `suggestedCategory` TEXT NOT NULL, `sourceApp` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `savings_goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `target` REAL NOT NULL, `saved` REAL NOT NULL, `dueDate` TEXT, `repeatsYearly` INTEGER NOT NULL, `createdAt` TEXT NOT NULL)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `sharedAmount` REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `sharedWith` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `sharedSettled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `merchant_aliases` (`rawName` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`rawName`))")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` TEXT NOT NULL, `alias` TEXT NOT NULL, `type` TEXT NOT NULL, `cards` TEXT NOT NULL, `annualRatePercent` REAL NOT NULL, `startBalance` REAL NOT NULL, `startBalanceDate` TEXT)")
                insertMainAccount(db)
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `accountId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `pending_payments` ADD COLUMN `accountId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `pending_payments` ADD COLUMN `cardDigits` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `isCardPayment` INTEGER NOT NULL DEFAULT 0")
                // i movimenti già registrati dalle notifiche non si collegano mai come giroconti
                db.execSQL("UPDATE `transactions` SET `isCardPayment` = 1 WHERE `source` = '${Transaction.SOURCE_WALLET}'")
                insertMissingDefaults(db)
            }
        }

        /** Il conto principale esiste sempre: ogni movimento ne fa parte finché non è assegnato altrove. */
        private fun insertMainAccount(db: SupportSQLiteDatabase) {
            db.execSQL("INSERT INTO `accounts` (`id`,`number`,`alias`,`type`,`cards`,`annualRatePercent`,`startBalance`,`startBalanceDate`) VALUES (1,'','Conto principale','MAIN','',0,0,NULL)")
        }

        /** Aggiunge le categorie predefinite che mancano (senza duplicare quelle esistenti). */
        private fun insertMissingDefaults(db: SupportSQLiteDatabase) {
            Categories.DEFAULTS.forEach { name ->
                db.execSQL(
                    "INSERT INTO `categories` (`name`, `budget`) SELECT ?, 0.0 WHERE NOT EXISTS (SELECT 1 FROM `categories` WHERE `name` = ?)",
                    arrayOf(name, name)
                )
            }
        }

        private class AppDatabaseCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                insertMainAccount(db)
                insertMissingDefaults(db)
            }
        }
    }
}