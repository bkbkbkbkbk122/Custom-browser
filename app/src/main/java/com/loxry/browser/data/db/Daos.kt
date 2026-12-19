package com.loxry.browser.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY lastVisited DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history WHERE url LIKE '%' || :q || '%' OR title LIKE '%' || :q || '%' ORDER BY visitCount DESC, lastVisited DESC LIMIT :limit")
    suspend fun search(q: String, limit: Int): List<HistoryEntry>

    @Query("SELECT * FROM history WHERE url NOT LIKE '%?q=%' AND url NOT LIKE '%&q=%' ORDER BY visitCount DESC, lastVisited DESC LIMIT :limit")
    fun top(limit: Int): Flow<List<HistoryEntry>>

    @Query("SELECT url FROM history WHERE url IN (:urls)")
    suspend fun existing(urls: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entry: HistoryEntry): Long

    @Query("UPDATE history SET visitCount = visitCount + 1, lastVisited = :time, title = CASE WHEN :title = '' THEN title ELSE :title END WHERE url = :url")
    suspend fun bump(url: String, title: String, time: Long): Int

    @Query("UPDATE history SET title = :title WHERE url = :url")
    suspend fun updateTitle(url: String, title: String)

    @Transaction
    suspend fun recordVisit(url: String, title: String, time: Long) {
        if (bump(url, title, time) == 0) insert(HistoryEntry(url = url, title = title, visitCount = 1, lastVisited = time))
    }

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM history WHERE lastVisited >= :since")
    suspend fun clearSince(since: Long)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark_folders ORDER BY name COLLATE NOCASE")
    fun folders(): Flow<List<BookmarkFolder>>

    @Query("SELECT * FROM bookmarks WHERE (:folderId IS NULL AND folderId IS NULL) OR folderId = :folderId ORDER BY createdAt DESC")
    fun inFolder(folderId: Long?): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun all(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE url LIKE '%' || :q || '%' OR title LIKE '%' || :q || '%' LIMIT :limit")
    suspend fun search(q: String, limit: Int): List<Bookmark>

    @Query("SELECT COUNT(*) FROM bookmarks WHERE url = :url")
    fun countFor(url: String): Flow<Int>

    @Insert
    suspend fun insert(b: Bookmark): Long

    @Insert
    suspend fun insertFolder(f: BookmarkFolder): Long

    @Query("UPDATE bookmarks SET title = :title, url = :url, folderId = :folderId WHERE id = :id")
    suspend fun update(id: Long, title: String, url: String, folderId: Long?)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE bookmarks SET folderId = NULL WHERE folderId = :folderId")
    suspend fun detachFolder(folderId: Long)

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId")
    suspend fun deleteFolderRow(folderId: Long)

    @Transaction
    suspend fun deleteFolder(folderId: Long) {
        detachFolder(folderId)
        deleteFolderRow(folderId)
    }
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun all(): Flow<List<DownloadEntry>>

    @Insert
    suspend fun insert(d: DownloadEntry): Long

    @Query("UPDATE downloads SET downloadedBytes = :bytes, totalBytes = :total WHERE id = :id")
    suspend fun progress(id: Long, bytes: Long, total: Long)

    @Query("UPDATE downloads SET status = :status, contentUri = :uri WHERE id = :id")
    suspend fun finish(id: Long, status: Int, uri: String?)

    @Query("UPDATE downloads SET status = 2 WHERE status = 0")
    suspend fun markInterrupted()

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun clear()
}

@Dao
interface TabDao {
    @Query("SELECT * FROM tabs ORDER BY position")
    suspend fun all(): List<SavedTab>

    @Query("DELETE FROM tabs")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tabs: List<SavedTab>)

    @Transaction
    suspend fun replaceAll(tabs: List<SavedTab>) {
        clear()
        insertAll(tabs)
    }

    @Query("SELECT * FROM closed_tabs ORDER BY closedAt DESC LIMIT 25")
    fun recentlyClosed(): Flow<List<ClosedTab>>

    @Insert
    suspend fun insertClosed(t: ClosedTab): Long

    @Query("DELETE FROM closed_tabs WHERE id = :id")
    suspend fun deleteClosed(id: Long)

    @Query("DELETE FROM closed_tabs WHERE id NOT IN (SELECT id FROM closed_tabs ORDER BY closedAt DESC LIMIT 25)")
    suspend fun trimClosed()

    @Query("DELETE FROM closed_tabs")
    suspend fun clearClosed()
}

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM shortcuts ORDER BY position, id")
    fun all(): Flow<List<Shortcut>>

    @Insert
    suspend fun insert(s: Shortcut): Long

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM shortcuts")
    suspend fun count(): Int
}

@Dao
interface SiteSettingDao {
    @Query("SELECT * FROM site_settings WHERE host = :host")
    suspend fun get(host: String): SiteSetting?

    @Query("SELECT * FROM site_settings ORDER BY host")
    fun all(): Flow<List<SiteSetting>>

    @Query("SELECT host FROM site_settings WHERE shieldDisabled = 1")
    fun shieldExceptions(): Flow<List<String>>

    @Upsert
    suspend fun upsert(s: SiteSetting)

    @Query("DELETE FROM site_settings WHERE host = :host")
    suspend fun delete(host: String)

    @Query("DELETE FROM site_settings")
    suspend fun clear()
}

@Dao
interface ShieldDao {
    @Query("UPDATE shield_daily SET count = count + :n WHERE day = :day AND category = :category")
    suspend fun bump(day: String, category: String, n: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(row: ShieldDaily): Long

    @Transaction
    suspend fun add(day: String, category: String, n: Long) {
        if (bump(day, category, n) == 0) insert(ShieldDaily(day, category, n))
    }

    @Query("SELECT category, SUM(count) AS total FROM shield_daily GROUP BY category")
    fun totals(): Flow<List<CategoryTotal>>

    @Query("SELECT day, SUM(count) AS total FROM shield_daily WHERE day >= :from GROUP BY day ORDER BY day")
    fun daily(from: String): Flow<List<DayTotal>>

    @Query("DELETE FROM shield_daily")
    suspend fun clear()
}
