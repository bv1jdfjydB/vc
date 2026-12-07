package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.*
import com.example.data.local.entities.*

@Database(
    entities = [
        UserProfileEntity::class,
        EphemeralMessageEntity::class,
        VoiceRoomEntity::class,
        SocialPostEntity::class,
        StoryEntity::class,
        KycSubmissionEntity::class,
        WholesaleProductEntity::class,
        SavedPostEntity::class,
        PendingOperationEntity::class
    ],
    version = 15,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun messageDao(): MessageDao
    abstract fun voiceRoomDao(): VoiceRoomDao
    abstract fun socialFeedDao(): SocialFeedDao
    abstract fun kycDao(): KycDao
    abstract fun wholesaleProductDao(): WholesaleProductDao
    abstract fun savedPostDao(): SavedPostDao
    abstract fun pendingOperationDao(): PendingOperationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE stories ADD COLUMN showMusicSticker INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE stories ADD COLUMN showMusicLyrics INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE stories ADD COLUMN musicLyrics TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE stories ADD COLUMN musicPosX REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE stories ADD COLUMN musicPosY REAL NOT NULL DEFAULT 0.78")
                db.execSQL("ALTER TABLE stories ADD COLUMN fontStyleId TEXT NOT NULL DEFAULT 'CLASSIC'")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_posts` (`userId` TEXT NOT NULL, `postId` TEXT NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `postId`))"
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ephemeral_messages ADD COLUMN isSaved INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ephemeral_messages ADD COLUMN reactionsJson TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN premiumTier TEXT NOT NULL DEFAULT 'FREE'")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ephemeral_messages ADD COLUMN audioUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ephemeral_messages ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ephemeral_messages ADD COLUMN waveform TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_operations` (`id` TEXT NOT NULL, `operationType` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `attempts` INTEGER NOT NULL DEFAULT 0, `lastError` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))"
                )
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15
        )

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bizconnect_database"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
