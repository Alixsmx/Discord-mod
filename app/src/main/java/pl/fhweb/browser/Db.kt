package pl.fhweb.browser

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Immutable
@Entity(tableName = "history", indices = [Index("time")])
data class Visit(@PrimaryKey val url: String, val title: String, val time: Long, val count: Int = 1)

@Immutable
@Entity(tableName = "bookmarks")
data class Bookmark(@PrimaryKey val url: String, val title: String, val time: Long)

@Immutable
data class Page(val url: String, val title: String, val saved: Boolean = false)

@Dao
interface PageDao {
    @Query("SELECT * FROM history ORDER BY time DESC LIMIT 2000")
    fun history(): Flow<List<Visit>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVisit(visit: Visit): Long

    @Query("UPDATE history SET title = :title, time = :time, count = count + 1 WHERE url = :url")
    suspend fun repeatVisit(url: String, title: String, time: Long)

    @Transaction
    suspend fun addVisit(visit: Visit) {
        if (insertVisit(visit) == -1L) repeatVisit(visit.url, visit.title, visit.time)
    }

    @Query("SELECT * FROM history ORDER BY count DESC, time DESC LIMIT 40")
    fun mostVisited(): Flow<List<Visit>>

    @Query("UPDATE history SET title = :title WHERE url = :url")
    suspend fun setTitle(url: String, title: String)

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun deleteVisit(url: String)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("SELECT * FROM bookmarks ORDER BY time DESC")
    fun bookmarks(): Flow<List<Bookmark>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun isBookmarked(url: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteBookmark(url: String)

    @Query(
        """SELECT url, title, o = 0 AS saved FROM (
             SELECT url, title, time, 0 AS o FROM bookmarks
             UNION ALL SELECT url, title, time, 1 AS o FROM history
           ) WHERE instr(lower(url), lower(:q)) > 0 OR instr(lower(title), lower(:q)) > 0
           ORDER BY o, time DESC LIMIT 16"""
    )
    suspend fun suggest(q: String): List<Page>
}

@Database(entities = [Visit::class, Bookmark::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun pages(): PageDao
}
