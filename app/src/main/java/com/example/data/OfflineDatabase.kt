package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "favorite_tools")
data class FavoriteToolEntity(
    @PrimaryKey val toolId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_tools")
data class RecentToolEntity(
    @PrimaryKey val toolId: String,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val openCount: Int = 1
)

@Entity(tableName = "saved_snippets")
data class SavedSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolId: String,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "download_records")
data class DownloadRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val fileName: String? = null,
    val mediaStoreUri: String? = null,
    val sizeBytes: Long = 0L,
    val audioOnly: Boolean = false,
    val quality: String = "best",
    val h264Compatible: Boolean = false,
    val isPlaylist: Boolean = false,
    val clipStart: String = "",
    val clipEnd: String = "",
    val embedSubs: Boolean = false,
    val skipSponsors: Boolean = false,
    val status: String = "QUEUED",
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val jobKey: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_records ORDER BY createdAt DESC LIMIT 100")
    fun observeAll(): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM download_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadRecordEntity?

    @Query("SELECT * FROM download_records WHERE url = :url AND status = 'COMPLETED' ORDER BY completedAt DESC LIMIT 1")
    suspend fun findCompletedByUrl(url: String): DownloadRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadRecordEntity): Long

    @Query("UPDATE download_records SET status = :status, progress = :progress, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateProgress(id: Long, status: String, progress: Float, errorMessage: String? = null)

    @Query("UPDATE download_records SET title = :title, fileName = :fileName, mediaStoreUri = :uri, sizeBytes = :sizeBytes, status = :status, progress = :progress, errorMessage = :errorMessage, completedAt = :completedAt WHERE id = :id")
    suspend fun markFinished(
        id: Long,
        title: String,
        fileName: String?,
        uri: String?,
        sizeBytes: Long,
        status: String,
        progress: Float,
        errorMessage: String?,
        completedAt: Long?
    )

    @Query("DELETE FROM download_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM download_records WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()

    @Query("UPDATE download_records SET status = 'PAUSED', errorMessage = 'Interrupted — tap Resume to continue' WHERE status IN ('DOWNLOADING', 'QUEUED')")
    suspend fun markOrphanedAsPaused()
}

@Dao
interface ToolDao {
    @Query("SELECT toolId FROM favorite_tools ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteToolEntity)

    @Query("DELETE FROM favorite_tools WHERE toolId = :toolId")
    suspend fun removeFavorite(toolId: String)

    @Query("SELECT * FROM recent_tools ORDER BY lastOpenedAt DESC LIMIT 20")
    fun observeRecentTools(): Flow<List<RecentToolEntity>>

    @Query("SELECT * FROM recent_tools WHERE toolId = :toolId LIMIT 1")
    suspend fun getRecent(toolId: String): RecentToolEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecent(entity: RecentToolEntity)

    @Query("DELETE FROM recent_tools")
    suspend fun clearRecents()

    @Query("SELECT * FROM saved_snippets ORDER BY createdAt DESC LIMIT 50")
    fun observeSnippets(): Flow<List<SavedSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnippet(snippet: SavedSnippetEntity)

    @Query("DELETE FROM saved_snippets WHERE id = :id")
    suspend fun deleteSnippet(id: Long)

    @Query("DELETE FROM saved_snippets")
    suspend fun clearSnippets()
}

@Database(
    entities = [
        FavoriteToolEntity::class,
        RecentToolEntity::class,
        SavedSnippetEntity::class,
        DownloadRecordEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun toolDao(): ToolDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS download_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        url TEXT NOT NULL,
                        title TEXT NOT NULL,
                        thumbnailUrl TEXT,
                        fileName TEXT,
                        mediaStoreUri TEXT,
                        sizeBytes INTEGER NOT NULL DEFAULT 0,
                        audioOnly INTEGER NOT NULL DEFAULT 0,
                        quality TEXT NOT NULL DEFAULT 'best',
                        h264Compatible INTEGER NOT NULL DEFAULT 0,
                        isPlaylist INTEGER NOT NULL DEFAULT 0,
                        clipStart TEXT NOT NULL DEFAULT '',
                        clipEnd TEXT NOT NULL DEFAULT '',
                        embedSubs INTEGER NOT NULL DEFAULT 0,
                        skipSponsors INTEGER NOT NULL DEFAULT 0,
                        status TEXT NOT NULL DEFAULT 'QUEUED',
                        progress REAL NOT NULL DEFAULT 0,
                        errorMessage TEXT,
                        jobKey TEXT NOT NULL DEFAULT '',
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        completedAt INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "it_tools_offline.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

enum class ThemeMode { SYSTEM, DARK, OLED, LIGHT }

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "it_tools_prefs")

class UserPreferencesStore(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val accentThemeKey = stringPreferencesKey("accent_theme")
    private val tilt3dKey = booleanPreferencesKey("tilt_3d_enabled")
    private val gridCompactKey = booleanPreferencesKey("grid_compact")

    val themeMode: Flow<ThemeMode> = context.userPrefsDataStore.data.map { prefs ->
        runCatching { ThemeMode.valueOf(prefs[themeModeKey] ?: ThemeMode.LIGHT.name) }
            .getOrDefault(ThemeMode.LIGHT)
    }

    val accentTheme: Flow<String> = context.userPrefsDataStore.data.map { prefs ->
        prefs[accentThemeKey] ?: "TERRACOTTA"
    }

    val tilt3dEnabled: Flow<Boolean> = context.userPrefsDataStore.data.map { prefs ->
        prefs[tilt3dKey] ?: true
    }

    val compactGrid: Flow<Boolean> = context.userPrefsDataStore.data.map { prefs ->
        prefs[gridCompactKey] ?: false
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.userPrefsDataStore.edit { it[themeModeKey] = mode.name }
    }

    suspend fun setAccentTheme(name: String) {
        context.userPrefsDataStore.edit { it[accentThemeKey] = name }
    }

    suspend fun setTilt3dEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[tilt3dKey] = enabled }
    }

    suspend fun setCompactGrid(compact: Boolean) {
        context.userPrefsDataStore.edit { it[gridCompactKey] = compact }
    }
}

class ToolRepository(
    private val dao: ToolDao,
    val prefs: UserPreferencesStore
) {
    val favoriteIds: Flow<List<String>> = dao.observeFavoriteIds()
    val recentTools: Flow<List<RecentToolEntity>> = dao.observeRecentTools()
    val savedSnippets: Flow<List<SavedSnippetEntity>> = dao.observeSnippets()

    suspend fun toggleFavorite(toolId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            dao.removeFavorite(toolId)
        } else {
            dao.addFavorite(FavoriteToolEntity(toolId))
        }
    }

    suspend fun recordToolOpened(toolId: String) {
        val existing = dao.getRecent(toolId)
        dao.upsertRecent(
            RecentToolEntity(
                toolId = toolId,
                lastOpenedAt = System.currentTimeMillis(),
                openCount = (existing?.openCount ?: 0) + 1
            )
        )
    }

    suspend fun clearRecents() = dao.clearRecents()

    suspend fun saveSnippet(toolId: String, title: String, content: String) {
        if (content.isNotBlank()) {
            dao.insertSnippet(
                SavedSnippetEntity(
                    toolId = toolId,
                    title = title,
                    content = content.take(20000)
                )
            )
        }
    }

    suspend fun deleteSnippet(id: Long) = dao.deleteSnippet(id)
    suspend fun clearSnippets() = dao.clearSnippets()
}
