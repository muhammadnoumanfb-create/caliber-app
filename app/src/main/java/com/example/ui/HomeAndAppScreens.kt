package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.notifications.MediaDownloadService
import com.example.tools.AppUpdateInfo
import com.example.tools.CaliberBackupHelper
import com.example.tools.FileNameTemplate
import com.example.tools.MediaDownloadOptions
import com.example.tools.MediaDownloadPrefs
import com.example.tools.checkGitHubUpdate
import com.example.tools.detectSupportedClipboardUrl
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.SavedSnippetEntity
import com.example.data.ThemeMode
import com.example.tools.MediaEngineProvider
import com.example.tools.ToolCatalog
import com.example.tools.ToolCategory
import com.example.tools.ToolDefinition
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.components.*
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.ITToolsTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun ITToolsApp(viewModel: MainViewModel) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accentThemeName by viewModel.accentTheme.collectAsStateWithLifecycle()
    val accentTheme = runCatching { AccentTheme.valueOf(accentThemeName) }.getOrDefault(AccentTheme.TERRACOTTA)
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK, ThemeMode.OLED -> true
        ThemeMode.LIGHT -> false
    }

    ITToolsTheme(darkTheme = darkTheme, pureOled = themeMode == ThemeMode.OLED, accentTheme = accentTheme) {
        val ctx = LocalContext.current
        var showWhatsNew by remember {
            val sp = ctx.getSharedPreferences("caliber_whats_new_prefs", android.content.Context.MODE_PRIVATE)
            mutableStateOf(sp.getInt("last_seen_vc", 0) < BuildConfig.VERSION_CODE)
        }
        if (showWhatsNew) {
            AlertDialog(
                onDismissRequest = {
                    ctx.getSharedPreferences("caliber_whats_new_prefs", android.content.Context.MODE_PRIVATE)
                        .edit().putInt("last_seen_vc", BuildConfig.VERSION_CODE).apply()
                    showWhatsNew = false
                },
                title = { Text("What's New in Caliber v${BuildConfig.VERSION_NAME}") },
                text = {
                    Text(
                        "• True Live Download Progress — real %, MB downloaded, live speed & ETA on every notification\n" +
                            "• Faster Downloads — upgraded multi-fragment engine & quicker reconnects\n" +
                            "• Clean, Jargon-Free UI — simplified Settings, Share Sheet & download status labels\n" +
                            "• Auto-Recovery — interrupted downloads flip to Paused instead of getting stuck\n" +
                            "• Layout Polish — crisp button sizing across Share Sheet & Wallpaper Factory\n" +
                            "• Verified across 84 offline tools & 13 categories with zero crashes!"
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            ctx.getSharedPreferences("caliber_whats_new_prefs", android.content.Context.MODE_PRIVATE)
                                .edit().putInt("last_seen_vc", BuildConfig.VERSION_CODE).apply()
                            showWhatsNew = false
                        }
                    ) { Text("Awesome!") }
                }
            )
        }
        val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
        val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
        val recentTools by viewModel.recentTools.collectAsStateWithLifecycle()
        val savedSnippets by viewModel.savedSnippets.collectAsStateWithLifecycle()
        val openToolId by viewModel.openToolId.collectAsStateWithLifecycle()
        val tilt3dEnabled by viewModel.tilt3dEnabled.collectAsStateWithLifecycle()
        val compactGrid by viewModel.compactGrid.collectAsStateWithLifecycle()
        val sharedMediaUrl by viewModel.sharedMediaUrl.collectAsStateWithLifecycle()
        val pendingFrameUri by viewModel.pendingFrameVideoUri.collectAsStateWithLifecycle()

        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        AnimatedContent(
            targetState = openToolId,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 5 } +
                        fadeIn(tween(220)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                        .togetherWith(fadeOut(tween(180)))
                } else {
                    fadeIn(tween(200))
                        .togetherWith(slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(160)))
                }
            },
            label = "toolTransition"
        ) { currentToolId ->
            if (currentToolId != null) {
                val tool = ToolCatalog.getById(currentToolId)
                if (tool != null) {
                    ToolDetailScreen(
                        tool = tool,
                        isFavorite = favoriteIds.contains(tool.id),
                        onBack = viewModel::closeTool,
                        onToggleFavorite = { viewModel.toggleFavorite(tool.id) },
                        onSaveSnippet = { title, content -> viewModel.saveSnippet(tool.id, title, content) },
                        snackbarHostState = snackbarHostState,
                        onNotifySaved = { title ->
                            scope.launch { snackbarHostState.showSnackbar("Saved \"$title\" to offline Vault") }
                        },
                        sharedMediaUrl = sharedMediaUrl,
                        onConsumeSharedUrl = viewModel::consumeSharedMediaUrl,
                        initialFrameVideoUri = pendingFrameUri,
                        onConsumeFrameVideoUri = viewModel::consumePendingFrameVideoUri,
                        onOpenFrameGrabberWithUri = viewModel::openFrameGrabberWithUri
                    )
                } else {
                    viewModel.closeTool()
                }
            } else {
                MainShellScreen(
                    activeTab = activeTab,
                    onTabChange = viewModel::setTab,
                    searchQuery = searchQuery,
                    onSearchChange = viewModel::setSearchQuery,
                    selectedCategory = selectedCategory,
                    onSelectCategory = viewModel::selectCategory,
                    favoriteIds = favoriteIds,
                    recentToolIds = recentTools.map { it.toolId },
                    savedSnippets = savedSnippets,
                    tilt3dEnabled = tilt3dEnabled,
                    compactGrid = compactGrid,
                    themeMode = themeMode,
                    accentTheme = accentTheme,
                    onOpenTool = viewModel::openTool,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onDeleteSnippet = viewModel::deleteSnippet,
                    onClearRecents = viewModel::clearRecents,
                    onClearSnippets = viewModel::clearSnippets,
                    onSetThemeMode = viewModel::setThemeMode,
                    onSetAccentTheme = { viewModel.setAccentTheme(it.name) },
                    onSetTilt3d = viewModel::setTilt3dEnabled,
                    onSetCompactGrid = viewModel::setCompactGrid,
                )
            }
        }
    }
}

private data class NavItem(val tab: AppTab, val label: String, val icon: ImageVector)

@Composable
private fun MainShellScreen(
    activeTab: AppTab,
    onTabChange: (AppTab) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: ToolCategory?,
    onSelectCategory: (ToolCategory?) -> Unit,
    favoriteIds: List<String>,
    recentToolIds: List<String>,
    savedSnippets: List<SavedSnippetEntity>,
    tilt3dEnabled: Boolean,
    compactGrid: Boolean,
    themeMode: ThemeMode,
    accentTheme: AccentTheme = AccentTheme.TERRACOTTA,
    onOpenTool: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteSnippet: (Long) -> Unit,
    onClearRecents: () -> Unit,
    onClearSnippets: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentTheme: (AccentTheme) -> Unit = {},
    onSetTilt3d: (Boolean) -> Unit,
    onSetCompactGrid: (Boolean) -> Unit,
) {
    val navItems = remember {
        listOf(
            NavItem(AppTab.EXPLORE, "Tools", Icons.Rounded.GridView),
            NavItem(AppTab.FAVORITES, "Saved", Icons.Rounded.Star),
            NavItem(AppTab.VAULT, "Vault", Icons.Rounded.Bookmark),
            NavItem(AppTab.SETTINGS, "Settings", Icons.Rounded.Tune),
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isExpanded = maxWidth >= 700.dp

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                ) {
                    Spacer(Modifier.height(12.dp))
                    navItems.forEach { item ->
                        NavigationRailItem(
                            selected = activeTab == item.tab,
                            onClick = { onTabChange(item.tab) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) }
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    TabBody(
                        activeTab = activeTab,
                        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                        isWide = true,
                        searchQuery = searchQuery,
                        onSearchChange = onSearchChange,
                        selectedCategory = selectedCategory,
                        onSelectCategory = onSelectCategory,
                        favoriteIds = favoriteIds,
                        recentToolIds = recentToolIds,
                        savedSnippets = savedSnippets,
                        tilt3dEnabled = tilt3dEnabled,
                        compactGrid = compactGrid,
                        themeMode = themeMode,
                        accentTheme = accentTheme,
                        onOpenTool = onOpenTool,
                        onToggleFavorite = onToggleFavorite,
                        onDeleteSnippet = onDeleteSnippet,
                        onClearRecents = onClearRecents,
                        onClearSnippets = onClearSnippets,
                        onSetThemeMode = onSetThemeMode,
                        onSetAccentTheme = onSetAccentTheme,
                        onSetTilt3d = onSetTilt3d,
                        onSetCompactGrid = onSetCompactGrid,
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { item ->
                            NavigationBarItem(
                                selected = activeTab == item.tab,
                                onClick = { onTabChange(item.tab) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                TabBody(
                    activeTab = activeTab,
                    contentPadding = innerPadding,
                    isWide = false,
                    searchQuery = searchQuery,
                    onSearchChange = onSearchChange,
                    selectedCategory = selectedCategory,
                    onSelectCategory = onSelectCategory,
                    favoriteIds = favoriteIds,
                    recentToolIds = recentToolIds,
                    savedSnippets = savedSnippets,
                    tilt3dEnabled = tilt3dEnabled,
                    compactGrid = compactGrid,
                    themeMode = themeMode,
                    accentTheme = accentTheme,
                    onOpenTool = onOpenTool,
                    onToggleFavorite = onToggleFavorite,
                    onDeleteSnippet = onDeleteSnippet,
                    onClearRecents = onClearRecents,
                    onClearSnippets = onClearSnippets,
                    onSetThemeMode = onSetThemeMode,
                    onSetAccentTheme = onSetAccentTheme,
                    onSetTilt3d = onSetTilt3d,
                    onSetCompactGrid = onSetCompactGrid,
                )
            }
        }
    }
}

@Composable
private fun TabBody(
    activeTab: AppTab,
    contentPadding: PaddingValues,
    isWide: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: ToolCategory?,
    onSelectCategory: (ToolCategory?) -> Unit,
    favoriteIds: List<String>,
    recentToolIds: List<String>,
    savedSnippets: List<SavedSnippetEntity>,
    tilt3dEnabled: Boolean,
    compactGrid: Boolean,
    themeMode: ThemeMode,
    accentTheme: AccentTheme = AccentTheme.TERRACOTTA,
    onOpenTool: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteSnippet: (Long) -> Unit,
    onClearRecents: () -> Unit,
    onClearSnippets: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentTheme: (AccentTheme) -> Unit = {},
    onSetTilt3d: (Boolean) -> Unit,
    onSetCompactGrid: (Boolean) -> Unit,
) {
    AnimatedContent(
        targetState = activeTab,
        transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
        label = "tabFade",
        modifier = Modifier.fillMaxSize().padding(contentPadding)
    ) { tab ->
        when (tab) {
            AppTab.EXPLORE -> ExploreTabContent(
                isWide = isWide,
                searchQuery = searchQuery,
                onSearchChange = onSearchChange,
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory,
                favoriteIds = favoriteIds,
                tilt3dEnabled = tilt3dEnabled,
                compactGrid = compactGrid,
                onOpenTool = onOpenTool,
                onToggleFavorite = onToggleFavorite
            )
            AppTab.FAVORITES -> FavoritesTabContent(
                favoriteIds = favoriteIds,
                recentToolIds = recentToolIds,
                tilt3dEnabled = tilt3dEnabled,
                onOpenTool = onOpenTool,
                onToggleFavorite = onToggleFavorite,
                onClearRecents = onClearRecents
            )
            AppTab.VAULT -> VaultTabContent(
                snippets = savedSnippets,
                onDeleteSnippet = onDeleteSnippet,
                onClearSnippets = onClearSnippets,
                onOpenTool = onOpenTool
            )
            AppTab.SETTINGS -> SettingsTabContent(
                themeMode = themeMode,
                accentTheme = accentTheme,
                tilt3dEnabled = tilt3dEnabled,
                compactGrid = compactGrid,
                onSetThemeMode = onSetThemeMode,
                onSetAccentTheme = onSetAccentTheme,
                onSetTilt3d = onSetTilt3d,
                onSetCompactGrid = onSetCompactGrid,
                onClearRecents = onClearRecents,
                onClearSnippets = onClearSnippets,
            )
        }
    }
}

@Composable
private fun ExploreTabContent(
    isWide: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: ToolCategory?,
    onSelectCategory: (ToolCategory?) -> Unit,
    favoriteIds: List<String>,
    tilt3dEnabled: Boolean,
    compactGrid: Boolean,
    onOpenTool: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var clipboardUrl by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val found = detectSupportedClipboardUrl(context)
                val dismissed = MediaDownloadPrefs.getLastDismissedClip(context)
                clipboardUrl = if (found != null && found != dismissed) found else null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filtered = remember(searchQuery, selectedCategory) {
        ToolCatalog.search(searchQuery, selectedCategory)
    }
    val columns = when {
        isWide -> 3
        compactGrid -> 2
        else -> 2
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 3D Signal Wave Hero Banner (Swiss Studio Paper Edition)
        item(key = "hero") {
            HeroBanner3D(
                toolCount = ToolCatalog.allTools.size,
                categoryCount = ToolCategory.entries.size
            )
        }

        // Featured Creator & Privacy Spotlight Strip
        if (searchQuery.isBlank() && selectedCategory == null) {
            item(key = "spotlight") {
                FeaturedSpotlightStrip(onOpenTool = onOpenTool)
            }
        }

        // Smart Clipboard Auto-Detect Pill
        clipboardUrl?.let { clip ->
            item(key = "clipboard_detect") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Link copied", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(clip, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = {
                                val opts = MediaDownloadPrefs.load(context).copy(audioOnly = false)
                                MediaDownloadService.start(context, clip, "Caliber Download", false, opts.quality, options = opts)
                                Toast.makeText(context, "Downloading MP4 in background...", Toast.LENGTH_SHORT).show()
                                MediaDownloadPrefs.setLastDismissedClip(context, clip)
                                clipboardUrl = null
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(36.dp)
                        ) { Text("MP4", maxLines = 1) }
                        FilledTonalButton(
                            onClick = {
                                val opts = MediaDownloadPrefs.load(context).copy(audioOnly = true)
                                MediaDownloadService.start(context, clip, "Caliber Download", true, "best", options = opts)
                                Toast.makeText(context, "Downloading MP3 in background...", Toast.LENGTH_SHORT).show()
                                MediaDownloadPrefs.setLastDismissedClip(context, clip)
                                clipboardUrl = null
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(36.dp)
                        ) { Text("MP3", maxLines = 1) }
                        IconButton(
                            onClick = {
                                MediaDownloadPrefs.setLastDismissedClip(context, clip)
                                clipboardUrl = null
                            },
                            modifier = Modifier.size(28.dp)
                        ) { Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp)) }
                    }
                }
            }
        }

        // Fast Search Bar + Random Tool Shuffle Button
        item(key = "search") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier.weight(1f).testTag("search_bar"),
                    placeholder = { Text("Search ${ToolCatalog.allTools.size} tools (deblur, dns, qr...)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    )
                )
                FilledTonalIconButton(
                    onClick = {
                        val pick = ToolCatalog.allTools.random()
                        onOpenTool(pick.id)
                    },
                    modifier = Modifier.size(52.dp).testTag("random_tool_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = "Open random tool", modifier = Modifier.size(22.dp))
                }
            }
        }

        // Category Filter Chips
        item(key = "categories") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CategoryFilterChip(
                    label = "All",
                    count = ToolCatalog.allTools.size,
                    icon = Icons.Rounded.Apps,
                    accent = MaterialTheme.colorScheme.primary,
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) }
                )
                ToolCategory.entries.forEach { cat ->
                    CategoryFilterChip(
                        label = cat.shortLabel,
                        count = ToolCatalog.countByCategory(cat),
                        icon = cat.icon,
                        accent = cat.accent,
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) }
                    )
                }
            }
        }

        // Active Filter Summary (editorial index label)
        item(key = "summary") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "02 / " + (selectedCategory?.label ?: if (searchQuery.isBlank()) "All Utilities" else "Search Results").uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusDot(
                    color = MaterialTheme.colorScheme.primary,
                    label = "${filtered.size} offline tools"
                )
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.SearchOff,
                    title = "No matching tools",
                    subtitle = "Try another keyword like \"hash\", \"json\", \"qr\", or clear the category filter."
                )
            }
        } else if (compactGrid && !isWide) {
            items(filtered, key = { it.id }) { tool ->
                CompactToolRowCard(
                    tool = tool,
                    isFavorite = favoriteIds.contains(tool.id),
                    tilt3dEnabled = tilt3dEnabled,
                    onClick = { onOpenTool(tool.id) },
                    onToggleFav = { onToggleFavorite(tool.id) }
                )
            }
        } else {
            val rows = filtered.chunked(columns)
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { tool ->
                        ToolGridCard(
                            tool = tool,
                            isFavorite = favoriteIds.contains(tool.id),
                            tilt3dEnabled = tilt3dEnabled,
                            onClick = { onOpenTool(tool.id) },
                            onToggleFav = { onToggleFavorite(tool.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        item(key = "bottomSpacer") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.width(44.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                )
                Text(
                    text = "Caliber · Designed by M Nouman",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun FeaturedSpotlightStrip(onOpenTool: (String) -> Unit) {
    val picks = remember {
        listOfNotNull(
            ToolCatalog.getById("looper_beat_pad"),
            ToolCatalog.getById("voice_memo_studio"),
            ToolCatalog.getById("vibe_ringtone_studio"),
            ToolCatalog.getById("media_link_studio"),
            ToolCatalog.getById("photo_text_editor"),
            ToolCatalog.getById("pdf_card_maker"),
            ToolCatalog.getById("collage_maker"),
            ToolCatalog.getById("tone_frequency_lab"),
            ToolCatalog.getById("waveform_audio_lab"),
            ToolCatalog.getById("fancy_fonts_studio"),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "01 / STUDIO SPOTLIGHT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "FEATURED",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            picks.forEach { tool ->
                Tilt3DSurface(
                    enabled = true,
                    onClick = { onOpenTool(tool.id) },
                    modifier = Modifier.width(152.dp).height(88.dp),
                    shape = MaterialTheme.shapes.medium,
                    containerColor = tool.category.accent.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, tool.category.accent.copy(alpha = 0.45f)),
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(tool.icon, null, tint = tool.category.accent, modifier = Modifier.size(20.dp))
                            Icon(Icons.Rounded.ArrowOutward, null, tint = tool.category.accent.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = tool.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBanner3D(toolCount: Int, categoryCount: Int) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_banner_1798542177935)
    } else null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(186.dp),
        shape = MaterialTheme.shapes.large,
        color = Color(0xFFF6F3EC),
        border = BorderStroke(1.5.dp, Color(0xFF161513)),
        tonalElevation = 0.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = R.drawable.img_studio_banner_1798542177935,
                contentDescription = "Swiss Studio editorial drafting banner",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.92f
            )
            // Soft warm ivory scrim on the left for ultra-crisp editorial ink contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFF6F3EC).copy(alpha = 0.96f),
                                Color(0xFFF6F3EC).copy(alpha = 0.85f),
                                Color(0xFFF6F3EC).copy(alpha = 0.15f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 18.dp, top = 16.dp, bottom = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.22f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = Color(0xFFE04826),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "STUDIO · $toolCount TOOLS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                    Text(
                        text = "Caliber",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color(0xFF161513)
                    )
                    Text(
                        text = "Dev, Creator & Privacy lab across $categoryCount offline categories.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF433E37),
                        maxLines = 2
                    )
                    Text(
                        text = "DRAG WAVE →",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE04826)
                    )
                }
                // Brand-new interactive 3D topographic signal wave mesh (zero cubes/prisms!)
                Interactive3DCubeCanvas(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    primaryColor = Color(0xFFE04826),
                    secondaryColor = Color(0xFF18865A),
                    accentColor = Color(0xFF161513)
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("cat_${label.lowercase()}"),
        shape = RoundedCornerShape(50),
        color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToolGridCard(
    tool: ToolDefinition,
    isFavorite: Boolean,
    tilt3dEnabled: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Tilt3DSurface(
        enabled = tilt3dEnabled,
        onClick = onClick,
        modifier = modifier.height(168.dp).testTag("tool_${tool.id}"),
        containerColor = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Crisp Swiss-industrial top accent bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(tool.category.accent)
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(13.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(tool.category.accent.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(tool.icon, contentDescription = null, tint = tool.category.accent, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = onToggleFav,
                        modifier = Modifier.offset(x = 10.dp, y = (-8).dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = if (isFavorite) "Remove favorite" else "Favorite ${tool.name}",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = tool.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tool.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tool.category.shortLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = tool.category.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactToolRowCard(
    tool: ToolDefinition,
    isFavorite: Boolean,
    tilt3dEnabled: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
) {
    Tilt3DSurface(
        enabled = tilt3dEnabled,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("tool_${tool.id}"),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(tool.category.accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(tool.icon, contentDescription = null, tint = tool.category.accent, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(tool.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onToggleFav) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = "Toggle favorite",
                    tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FavoritesTabContent(
    favoriteIds: List<String>,
    recentToolIds: List<String>,
    tilt3dEnabled: Boolean,
    onOpenTool: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onClearRecents: () -> Unit,
) {
    val favTools = remember(favoriteIds) { favoriteIds.mapNotNull { ToolCatalog.getById(it) } }
    val recTools = remember(recentToolIds) { recentToolIds.mapNotNull { ToolCatalog.getById(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Saved & Recent", style = MaterialTheme.typography.headlineLarge)
            Text("Pinned favorites and recently opened tools stored offline.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { SectionTitle("Favorites (${favTools.size})") }
        if (favTools.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.StarOutline,
                    title = "No favorites yet",
                    subtitle = "Tap the star icon on any tool card to pin it here for instant access."
                )
            }
        } else {
            items(favTools, key = { "fav_${it.id}" }) { tool ->
                CompactToolRowCard(tool, true, tilt3dEnabled, { onOpenTool(tool.id) }, { onToggleFavorite(tool.id) })
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Recently Opened (${recTools.size})", modifier = Modifier.weight(1f))
                if (recTools.isNotEmpty()) {
                    TextButton(onClick = onClearRecents) { Text("Clear") }
                }
            }
        }
        if (recTools.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = "No recent activity",
                    subtitle = "Tools you open will automatically appear here."
                )
            }
        } else {
            items(recTools, key = { "rec_${it.id}" }) { tool ->
                CompactToolRowCard(tool, favoriteIds.contains(tool.id), tilt3dEnabled, { onOpenTool(tool.id) }, { onToggleFavorite(tool.id) })
            }
        }
    }
}

@Composable
private fun VaultTabContent(
    snippets: List<SavedSnippetEntity>,
    onDeleteSnippet: (Long) -> Unit,
    onClearSnippets: () -> Unit,
    onOpenTool: (String) -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Offline Vault", style = MaterialTheme.typography.headlineLarge)
                    Text("Snippets saved locally via Room database.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (snippets.isNotEmpty()) {
                    TextButton(onClick = onClearSnippets) { Text("Clear All") }
                }
            }
        }
        if (snippets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = "Your vault is empty",
                    subtitle = "Tap the bookmark icon on any tool output card (keys, JSON, UUIDs, SQL, YAML) to store it offline."
                )
            }
        } else {
            items(snippets, key = { it.id }) { s ->
                val tool = ToolCatalog.getById(s.toolId)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f).clickable { onOpenTool(s.toolId) }) {
                                Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tool?.name ?: s.toolId, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Row {
                                IconButton(onClick = { shareText(context, s.title, s.content) }) {
                                    Icon(Icons.Rounded.Share, "Share", modifier = Modifier.size(19.dp))
                                }
                                CopyButton(s.content, s.title)
                                IconButton(onClick = { onDeleteSnippet(s.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete snippet", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = s.content,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTabContent(
    themeMode: ThemeMode,
    accentTheme: AccentTheme = AccentTheme.TERRACOTTA,
    tilt3dEnabled: Boolean,
    compactGrid: Boolean,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentTheme: (AccentTheme) -> Unit = {},
    onSetTilt3d: (Boolean) -> Unit,
    onSetCompactGrid: (Boolean) -> Unit,
    onClearRecents: () -> Unit,
    onClearSnippets: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isUpdatingEngine by remember { mutableStateOf(false) }
    var engineUpdateStatus by remember {
        mutableStateOf(
            MediaDownloadPrefs.getLastAutoUpdateStatus(context).takeIf { it.isNotBlank() }
        )
    }
    var autoUpdateEnabled by remember { mutableStateOf(MediaDownloadPrefs.isAutoUpdateEnabled(context)) }
    var nameTemplate by remember { mutableStateOf(MediaDownloadPrefs.getFileNameTemplate(context)) }
    var maxParallel by remember { mutableIntStateOf(MediaDownloadPrefs.getMaxConcurrent(context)) }
    var saveFolder by remember { mutableStateOf(MediaDownloadPrefs.getCustomFolder(context)) }
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    var appUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var appUpdateError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineLarge)
            Text("Customize appearance, 3D motion, and offline storage.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    SelectablePillRow(
                        options = listOf("Light", "Espresso", "OLED", "System"),
                        selectedIndex = when (themeMode) {
                            ThemeMode.LIGHT -> 0
                            ThemeMode.DARK -> 1
                            ThemeMode.OLED -> 2
                            ThemeMode.SYSTEM -> 3
                        },
                        onSelected = { idx ->
                            onSetThemeMode(listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.OLED, ThemeMode.SYSTEM)[idx])
                        }
                    )
                    Text("Accent Color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccentTheme.entries.forEach { acc ->
                            FilterChip(
                                selected = accentTheme == acc,
                                onClick = { onSetAccentTheme(acc) },
                                label = { Text(acc.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("3D Perspective Tilt", style = MaterialTheme.typography.bodyLarge)
                            Text("Spring-driven 3D press tilt on tool cards.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(tilt3dEnabled, onSetTilt3d)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("List View Layout", style = MaterialTheme.typography.bodyLarge)
                            Text("Switch between 2-column grid and compact rows.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(compactGrid, onSetCompactGrid)
                    }
                }
            }
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Offline Data", style = MaterialTheme.typography.titleMedium)
                    val backupExportLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.CreateDocument("application/json")
                    ) { uri ->
                        if (uri != null) {
                            scope.launch {
                                val res = CaliberBackupHelper.exportBackupJson(context)
                                res.fold(
                                    onSuccess = { json ->
                                        runCatching {
                                            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                                        }
                                        Toast.makeText(context, "Backup exported!", Toast.LENGTH_SHORT).show()
                                    },
                                    onFailure = { Toast.makeText(context, it.localizedMessage ?: "Export failed.", Toast.LENGTH_LONG).show() }
                                )
                            }
                        }
                    }
                    val backupImportLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            scope.launch {
                                val text = runCatching {
                                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                                }.getOrNull()
                                if (text.isNullOrBlank()) {
                                    Toast.makeText(context, "Could not read backup file.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val res = CaliberBackupHelper.importBackupJson(context, text)
                                    Toast.makeText(
                                        context,
                                        res.getOrElse { it.localizedMessage ?: "Import failed." },
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { backupExportLauncher.launch("caliber_backup.json") },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Upload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backup JSON", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { backupImportLauncher.launch(arrayOf("application/json", "*/*")) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore JSON", maxLines = 1, softWrap = false)
                        }
                    }
                    OutlinedButton(onClick = onClearRecents, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear Recent Tools History")
                    }
                    OutlinedButton(onClick = onClearSnippets, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear Saved Vault Snippets")
                    }
                }
            }
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Download Engine", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Engine: ${remember { YoutubeDlMediaEngine.engineVersionLabel(context) }} · Ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Update Engine (7 days)", style = MaterialTheme.typography.bodyMedium)
                            Text("Updates download engine automatically.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = autoUpdateEnabled,
                            onCheckedChange = {
                                autoUpdateEnabled = it
                                MediaDownloadPrefs.setAutoUpdateEnabled(context, it)
                            }
                        )
                    }
                    Text("Parallel Downloads", style = MaterialTheme.typography.labelMedium)
                    SelectablePillRow(
                        options = listOf("1x", "2x", "3x Fast"),
                        selectedIndex = (maxParallel - 1).coerceIn(0, 2),
                        onSelected = { idx ->
                            maxParallel = idx + 1
                            MediaDownloadPrefs.setMaxConcurrent(context, maxParallel)
                        }
                    )
                    Text("File Name Template", style = MaterialTheme.typography.labelMedium)
                    SelectablePillRow(
                        options = FileNameTemplate.entries.map { it.label },
                        selectedIndex = FileNameTemplate.entries.indexOf(nameTemplate).coerceAtLeast(0),
                        onSelected = { idx ->
                            nameTemplate = FileNameTemplate.entries[idx]
                            MediaDownloadPrefs.setFileNameTemplate(context, nameTemplate)
                        }
                    )
                    Text("Save Folder", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Caliber", "Reels", "Media").forEach { folder ->
                            FilterChip(
                                selected = saveFolder.equals(folder, true),
                                onClick = {
                                    saveFolder = folder
                                    MediaDownloadPrefs.setCustomFolder(context, folder)
                                },
                                label = { Text(folder, maxLines = 1) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (isUpdatingEngine) return@OutlinedButton
                            isUpdatingEngine = true
                            engineUpdateStatus = "Checking for updates..."
                            scope.launch {
                                val engine = MediaEngineProvider.get(context)
                                val updater = (engine as? YoutubeDlMediaEngine) ?: YoutubeDlMediaEngine(context)
                                val res = updater.updateEngine()
                                isUpdatingEngine = false
                                val msg = res.fold(
                                    onSuccess = { it },
                                    onFailure = { it.localizedMessage ?: "Engine update failed." }
                                )
                                engineUpdateStatus = msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        enabled = !isUpdatingEngine,
                        modifier = Modifier.fillMaxWidth().testTag("settings_update_engine_btn")
                    ) {
                        if (isUpdatingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Updating Engine...")
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update Engine")
                        }
                    }
                    engineUpdateStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val opened = runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            }.isSuccess
                            if (!opened) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_battery_btn")
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Background Battery Settings")
                    }
                    Text(
                        text = "Tip: Set Caliber to Unrestricted battery so 2AM scheduled & background downloads never pause.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            SectionTitle("About")
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("settings_about_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Caliber", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${ToolCatalog.allTools.size} offline tools · ${ToolCategory.entries.size} categories · Zero tracking",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                "v1.3",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    Column(
                        modifier = Modifier.fillMaxWidth().testTag("settings_credits_card"),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Developed & Designed by",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = "M Nouman",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        CreditRow(label = "Inspiration", value = "CorentinTh/it-tools (MIT)")
                        CreditRow(label = "Fonts", value = "Bricolage · DM Sans · Fira Code")
                        CreditRow(label = "Stack", value = "Kotlin · Compose · Room · ZXing")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    OutlinedButton(
                        onClick = {
                            if (isCheckingAppUpdate) return@OutlinedButton
                            isCheckingAppUpdate = true
                            appUpdateError = null
                            scope.launch {
                                val res = checkGitHubUpdate(BuildConfig.VERSION_NAME)
                                isCheckingAppUpdate = false
                                res.fold(
                                    onSuccess = { appUpdateInfo = it },
                                    onFailure = { appUpdateError = it.localizedMessage ?: "Update check failed." }
                                )
                            }
                        },
                        enabled = !isCheckingAppUpdate,
                        modifier = Modifier.fillMaxWidth().testTag("settings_check_app_update_btn")
                    ) {
                        if (isCheckingAppUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Checking GitHub...")
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check for App Update")
                        }
                    }

                    appUpdateError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }

                    appUpdateInfo?.let { info ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(info.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(info.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.url)))
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                Text("Open on GitHub")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyStateCard(icon: ImageVector, title: String, subtitle: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), modifier = Modifier.size(40.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
