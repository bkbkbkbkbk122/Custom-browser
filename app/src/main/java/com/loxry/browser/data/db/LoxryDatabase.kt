package com.loxry.browser.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        HistoryEntry::class, Bookmark::class, BookmarkFolder::class, DownloadEntry::class,
        SavedTab::class, ClosedTab::class, Shortcut::class, SiteSetting::class, ShieldDaily::class,
    ],
    version = 1,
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
        fun create(context: Context): LoxryDatabase =
            Room.databaseBuilder(context, LoxryDatabase::class.java, "loxry.db")
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
