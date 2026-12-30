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
    entities = [FavoriteToolEntity::class, RecentToolEntity::class, SavedSnippetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun toolDao(): ToolDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "it_tools_offline.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

enum class ThemeMode { SYSTEM, DARK, LIGHT }

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "it_tools_prefs")

class UserPreferencesStore(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val tilt3dKey = booleanPreferencesKey("tilt_3d_enabled")
    private val gridCompactKey = booleanPreferencesKey("grid_compact")

    val themeMode: Flow<ThemeMode> = context.userPrefsDataStore.data.map { prefs ->
        runCatching { ThemeMode.valueOf(prefs[themeModeKey] ?: ThemeMode.LIGHT.name) }
            .getOrDefault(ThemeMode.LIGHT)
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
