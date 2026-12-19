package com.loxry.browser.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "history", indices = [Index(value = ["url"], unique = true), Index("lastVisited")])
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val visitCount: Int,
    val lastVisited: Long,
)

@Entity(tableName = "bookmark_folders")
data class BookmarkFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "bookmarks", indices = [Index("url"), Index("folderId")])
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val folderId: Long?,
    val createdAt: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val contentUri: String?,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val status: Int,
    val createdAt: Long,
) {
    companion object {
        const val STATUS_RUNNING = 0
        const val STATUS_DONE = 1
        const val STATUS_FAILED = 2
        const val STATUS_CANCELLED = 3
    }
}

@Entity(tableName = "tabs")
data class SavedTab(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val sessionState: String?,
    val position: Int,
    val selected: Boolean,
    val groupName: String?,
    val lastActive: Long,
    @ColumnInfo(defaultValue = "'GECKO'") val engine: String = "GECKO",
)

@Entity(tableName = "closed_tabs")
data class ClosedTab(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val sessionState: String?,
    val closedAt: Long,
)

@Entity(tableName = "shortcuts")
data class Shortcut(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val position: Int,
)

@Entity(tableName = "site_settings")
data class SiteSetting(
    @PrimaryKey val host: String,
    val desktopMode: Boolean = false,
    val shieldDisabled: Boolean = false,
)

@Entity(tableName = "shield_daily", primaryKeys = ["day", "category"])
data class ShieldDaily(
    val day: String,
    val category: String,
    val count: Long,
)

data class CategoryTotal(val category: String, val total: Long)
data class DayTotal(val day: String, val total: Long)
