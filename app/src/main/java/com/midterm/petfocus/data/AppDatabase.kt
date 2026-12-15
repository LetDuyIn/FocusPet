package com.midterm.petfocus.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        User::class,
        PetState::class,
        Task::class,
        FocusSession::class,
        OwnedItem::class,
        BadgeClaim::class,
        DailyClaim::class
    ],
    version = AppDatabase.VERSION,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun petDao(): PetDao
    abstract fun taskDao(): TaskDao
    abstract fun focusDao(): FocusDao
    abstract fun ownedItemDao(): OwnedItemDao
    abstract fun badgeDao(): BadgeDao
    abstract fun dailyDao(): DailyDao
    abstract fun userDao(): UserDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** v1 → v2: thêm bảng vật phẩm đã mua. Giữ nguyên dữ liệu cũ của người dùng. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `owned_items` (`itemId` TEXT NOT NULL, " +
                        "`equipped` INTEGER NOT NULL, PRIMARY KEY(`itemId`))"
                )
            }
        }

        /** v2 → v3: việc lặp lại (repeat, parentId) và bảng thưởng huy hiệu. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeat` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `parentId` INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `badge_claims` (`badgeId` TEXT NOT NULL, " +
                        "`claimedAt` INTEGER NOT NULL, PRIMARY KEY(`badgeId`))"
                )
            }
        }

        /** v3 → v4: bảng thưởng hằng ngày (nhiệm vụ, điểm danh). */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `daily_claims` (`dayStart` INTEGER NOT NULL, `questId` TEXT NOT NULL, " +
                        "`coins` INTEGER NOT NULL, `claimedAt` INTEGER NOT NULL, PRIMARY KEY(`dayStart`, `questId`))"
                )
            }
        }

        const val NAME = "petfocus.db"
        const val VERSION = 7

        /** Đóng database (trước khi ghi đè file khi khôi phục bản sao lưu). */
        fun closeInstance() = synchronized(this) {
            instance?.close()
            instance = null
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `users` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `username` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_username` ON `users` (`username`)")
                db.execSQL("INSERT OR IGNORE INTO `users` (`id`, `username`, `createdAt`) SELECT 1, 'Người dùng 1', 0 WHERE EXISTS (SELECT 1 FROM `pet`)")

                db.execSQL(
                    "CREATE TABLE `pet_new` (`userId` INTEGER NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `level` INTEGER NOT NULL, " +
                            "`exp` INTEGER NOT NULL, `coins` INTEGER NOT NULL, `hunger` REAL NOT NULL, `happiness` REAL NOT NULL, " +
                            "`energy` REAL NOT NULL, `cleanliness` REAL NOT NULL, `lastUpdated` INTEGER NOT NULL, `lastFeedAt` INTEGER NOT NULL, " +
                            "`lastCuddleAt` INTEGER NOT NULL, `lastCleanAt` INTEGER NOT NULL, `lastSleepAt` INTEGER NOT NULL, " +
                            "FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO `pet_new` SELECT 1, `name`, `level`, `exp`, `coins`, `hunger`, `happiness`, `energy`, " +
                            "`cleanliness`, `lastUpdated`, `lastFeedAt`, `lastCuddleAt`, `lastCleanAt`, `lastSleepAt` FROM `pet`"
                )
                db.execSQL("DROP TABLE `pet`")
                db.execSQL("ALTER TABLE `pet_new` RENAME TO `pet`")

                db.execSQL(
                    "CREATE TABLE `tasks_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                            "`difficulty` TEXT NOT NULL, `dueDate` INTEGER, `isDone` INTEGER NOT NULL, `completedAt` INTEGER, " +
                            "`coinsEarned` INTEGER NOT NULL, `expEarned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                            "`repeat` TEXT NOT NULL DEFAULT 'NONE', `parentId` INTEGER, " +
                            "FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO `tasks_new` SELECT `id`, 1, `title`, `difficulty`, `dueDate`, `isDone`, `completedAt`, " +
                            "`coinsEarned`, `expEarned`, `createdAt`, `repeat`, `parentId` FROM `tasks`"
                )
                db.execSQL("DROP TABLE `tasks`")
                db.execSQL("ALTER TABLE `tasks_new` RENAME TO `tasks`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_userId` ON `tasks` (`userId`)")

                db.execSQL(
                    "CREATE TABLE `focus_sessions_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` INTEGER NOT NULL, " +
                            "`startTime` INTEGER NOT NULL, `endTime` INTEGER NOT NULL, `plannedMinutes` INTEGER NOT NULL, " +
                            "`actualMinutes` INTEGER NOT NULL, `status` TEXT NOT NULL, `coinsEarned` INTEGER NOT NULL, `expEarned` INTEGER NOT NULL, " +
                            "FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO `focus_sessions_new` SELECT `id`, 1, `startTime`, `endTime`, `plannedMinutes`, `actualMinutes`, " +
                            "`status`, `coinsEarned`, `expEarned` FROM `focus_sessions`"
                )
                db.execSQL("DROP TABLE `focus_sessions`")
                db.execSQL("ALTER TABLE `focus_sessions_new` RENAME TO `focus_sessions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_userId` ON `focus_sessions` (`userId`)")

                db.execSQL(
                    "CREATE TABLE `owned_items_new` (`userId` INTEGER NOT NULL, `itemId` TEXT NOT NULL, `equipped` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`userId`, `itemId`), FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("INSERT INTO `owned_items_new` SELECT 1, `itemId`, `equipped` FROM `owned_items`")
                db.execSQL("DROP TABLE `owned_items`")
                db.execSQL("ALTER TABLE `owned_items_new` RENAME TO `owned_items`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_owned_items_userId` ON `owned_items` (`userId`)")

                db.execSQL(
                    "CREATE TABLE `badge_claims_new` (`userId` INTEGER NOT NULL, `badgeId` TEXT NOT NULL, `claimedAt` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`userId`, `badgeId`), FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("INSERT INTO `badge_claims_new` SELECT 1, `badgeId`, `claimedAt` FROM `badge_claims`")
                db.execSQL("DROP TABLE `badge_claims`")
                db.execSQL("ALTER TABLE `badge_claims_new` RENAME TO `badge_claims`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_badge_claims_userId` ON `badge_claims` (`userId`)")

                db.execSQL(
                    "CREATE TABLE `daily_claims_new` (`userId` INTEGER NOT NULL, `dayStart` INTEGER NOT NULL, `questId` TEXT NOT NULL, " +
                            "`coins` INTEGER NOT NULL, `claimedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `dayStart`, `questId`), " +
                            "FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("INSERT INTO `daily_claims_new` SELECT 1, `dayStart`, `questId`, `coins`, `claimedAt` FROM `daily_claims`")
                db.execSQL("DROP TABLE `daily_claims`")
                db.execSQL("ALTER TABLE `daily_claims_new` RENAME TO `daily_claims`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_claims_userId` ON `daily_claims` (`userId`)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `password` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `firebaseUid` TEXT")
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "petfocus.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
                .also { instance = it }
        }
    }
}
