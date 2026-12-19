package com.loxry.browser.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HistoryEntry::class, Bookmark::class, BookmarkFolder::class, DownloadEntry::class,
        SavedTab::class, ClosedTab::class, Shortcut::class, SiteSetting::class, ShieldDaily::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class LoxryDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun downloads(): DownloadDao
    abstract fun tabs(): TabDao
    abstract fun shortcuts(): ShortcutDao
    abstract fun siteSettings(): SiteSettingDao
    abstract fun shield(): ShieldDao

    companion object {
        /** v2.0: tabs remember which engine (Gecko or Chromium) they run in. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tabs ADD COLUMN engine TEXT NOT NULL DEFAULT 'GECKO'")
            }
        }

        fun create(context: Context): LoxryDatabase =
            Room.databaseBuilder(context, LoxryDatabase::class.java, "loxry.db")
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
