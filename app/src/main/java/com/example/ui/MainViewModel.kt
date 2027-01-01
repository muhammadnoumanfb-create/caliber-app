package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.RecentToolEntity
import com.example.data.SavedSnippetEntity
import com.example.data.ThemeMode
import com.example.data.ToolRepository
import com.example.data.UserPreferencesStore
import com.example.tools.ToolCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab { EXPLORE, FAVORITES, VAULT, SETTINGS }

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val prefs = UserPreferencesStore(application)
    private val repo = ToolRepository(db.toolDao(), prefs)

    val favoriteIds: StateFlow<List<String>> = repo.favoriteIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTools: StateFlow<List<RecentToolEntity>> = repo.recentTools
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSnippets: StateFlow<List<SavedSnippetEntity>> = repo.savedSnippets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val themeMode: StateFlow<ThemeMode> = prefs.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.LIGHT)

    val accentTheme: StateFlow<String> = prefs.accentTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "TERRACOTTA")

    val tilt3dEnabled: StateFlow<Boolean> = prefs.tilt3dEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val compactGrid: StateFlow<Boolean> = prefs.compactGrid
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _activeTab = MutableStateFlow(AppTab.EXPLORE)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ToolCategory?>(null)
    val selectedCategory: StateFlow<ToolCategory?> = _selectedCategory.asStateFlow()

    private val _openToolId = MutableStateFlow<String?>(null)
    val openToolId: StateFlow<String?> = _openToolId.asStateFlow()

    private val _sharedMediaUrl = MutableStateFlow<String?>(null)
    val sharedMediaUrl: StateFlow<String?> = _sharedMediaUrl.asStateFlow()

    private val _pendingFrameVideoUri = MutableStateFlow<String?>(null)
    val pendingFrameVideoUri: StateFlow<String?> = _pendingFrameVideoUri.asStateFlow()

    fun setTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun selectCategory(category: ToolCategory?) {
        _selectedCategory.value = if (_selectedCategory.value == category) null else category
    }

    fun openTool(toolId: String) {
        _openToolId.value = toolId
        viewModelScope.launch { repo.recordToolOpened(toolId) }
    }

    fun closeTool() {
        _openToolId.value = null
    }

    fun onSharedMediaLink(rawText: String) {
        if (rawText.isBlank()) return
        _sharedMediaUrl.value = rawText
        openTool("media_link_studio")
    }

    fun consumeSharedMediaUrl() {
        _sharedMediaUrl.value = null
    }

    fun openFrameGrabberWithUri(uriString: String) {
        _pendingFrameVideoUri.value = uriString
        openTool("video_frame_grabber")
    }

    fun consumePendingFrameVideoUri() {
        _pendingFrameVideoUri.value = null
    }

    fun toggleFavorite(toolId: String) {
        val currentlyFav = favoriteIds.value.contains(toolId)
        viewModelScope.launch { repo.toggleFavorite(toolId, currentlyFav) }
    }

    fun saveSnippet(toolId: String, title: String, content: String) {
        viewModelScope.launch { repo.saveSnippet(toolId, title, content) }
    }

    fun deleteSnippet(id: Long) {
        viewModelScope.launch { repo.deleteSnippet(id) }
    }

    fun clearRecents() {
        viewModelScope.launch { repo.clearRecents() }
    }

    fun clearSnippets() {
        viewModelScope.launch { repo.clearSnippets() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setAccentTheme(name: String) {
        viewModelScope.launch { prefs.setAccentTheme(name) }
    }

    fun setTilt3dEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setTilt3dEnabled(enabled) }
    }

    fun setCompactGrid(compact: Boolean) {
        viewModelScope.launch { prefs.setCompactGrid(compact) }
    }
}
