package com.example.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.tools.*
import com.example.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class HubTab(val label: String) {
    BING("Bing Daily"),
    WALLHAVEN("Wallhaven"),
    FAVORITES("Favorites")
}

@Composable
fun WallpaperHubScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(HubTab.BING) }
    var searchQuery by remember { mutableStateOf("") }
    var whCategory by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<RemoteWallpaper>>(emptyList()) }
    var favorites by remember { mutableStateOf(WallpaperHubClient.loadFavorites(context)) }
    var loading by remember { mutableStateOf(false) }
    var feedError by remember { mutableStateOf<String?>(null) }

    // Selected wallpaper filter editor state
    var selectedItem by remember { mutableStateOf<RemoteWallpaper?>(null) }
    var loadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var filteredBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var filters by remember { mutableStateOf(WallpaperFilterParams()) }
    var downloadingFull by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun refreshFeed() {
        if (activeTab == HubTab.FAVORITES) {
            items = favorites
            feedError = null
            loading = false
            return
        }
        loading = true
        feedError = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                when (activeTab) {
                    HubTab.BING -> WallpaperHubClient.fetchBingDaily()
                    HubTab.WALLHAVEN -> WallpaperHubClient.fetchWallhaven(searchQuery.ifBlank { whCategory })
                    HubTab.FAVORITES -> Result.success(favorites)
                }
            }
            loading = false
            res.fold(
                onSuccess = { items = it },
                onFailure = {
                    items = emptyList()
                    feedError = it.localizedMessage ?: "Could not load wallpaper feed right now."
                }
            )
        }
    }

    LaunchedEffect(activeTab, whCategory) {
        refreshFeed()
    }

    LaunchedEffect(selectedItem) {
        val target = selectedItem ?: run {
            loadedBitmap = null
            filteredBitmap = null
            return@LaunchedEffect
        }
        downloadingFull = true
        statusMsg = null
        isError = false
        filters = WallpaperFilterParams()
        val res = withContext(Dispatchers.IO) {
            WallpaperHubClient.downloadBitmap(target.fullUrl, maxDimension = 1600)
        }
        downloadingFull = false
        res.fold(
            onSuccess = {
                loadedBitmap = it
                filteredBitmap = it
            },
            onFailure = {
                loadedBitmap = null
                filteredBitmap = null
                isError = true
                statusMsg = "Failed to load full image: ${it.localizedMessage}"
            }
        )
    }

    LaunchedEffect(loadedBitmap, filters) {
        val src = loadedBitmap ?: return@LaunchedEffect
        filteredBitmap = withContext(Dispatchers.Default) {
            WallpaperEngine.applyWallpaperFilters(src, filters)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Zero-API-key source banner
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Public, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                Text(
                    "Browse free public portrait wallpapers with zero API keys (Bing Daily & Wallhaven). Tap any photo to apply Blur, Brightness, Saturation or AMOLED Dim before setting.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Source Tabs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HubTab.entries.forEach { tab ->
                val label = if (tab == HubTab.FAVORITES) "${tab.label} (${favorites.size})" else tab.label
                FilterChip(
                    selected = activeTab == tab,
                    onClick = {
                        selectedItem = null
                        activeTab = tab
                    },
                    label = { Text(label) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }

        // In-place Editor / Filter Studio when a wallpaper is tapped
        val active = selectedItem
        if (active != null) {
            val isFav = favorites.any { it.id == active.id }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(active.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${active.source} · ${active.resolution}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { favorites = WallpaperHubClient.toggleFavorite(context, active) }) {
                            Icon(
                                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Toggle favorite",
                                tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { selectedItem = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF141210)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            downloadingFull -> CircularProgressIndicator()
                            filteredBitmap != null -> Image(
                                bitmap = filteredBitmap!!.asImageBitmap(),
                                contentDescription = active.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> AsyncImage(
                                model = active.thumbUrl,
                                contentDescription = active.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    WallpaperExportBar(
                        busy = busyAction || downloadingFull || filteredBitmap == null,
                        statusMsg = statusMsg,
                        isError = isError,
                        onApply = { target ->
                            val bmp = filteredBitmap ?: return@WallpaperExportBar
                            busyAction = true
                            scope.launch {
                                val res = withContext(Dispatchers.Default) {
                                    WallpaperEngine.applyWallpaper(context, bmp, target)
                                }
                                busyAction = false
                                isError = res.isFailure
                                statusMsg = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Apply failed." })
                            }
                        },
                        onDownload = {
                            val bmp = filteredBitmap ?: return@WallpaperExportBar
                            busyAction = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    CreatorAndPrivacyEngines.saveBitmapToGallery(
                                        context, bmp, "Caliber_${active.id}", Bitmap.CompressFormat.PNG, 100
                                    ).map { "Saved to $it" }
                                }
                                busyAction = false
                                isError = res.isFailure
                                statusMsg = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Save failed." })
                            }
                        },
                        onShare = {
                            val bmp = filteredBitmap ?: return@WallpaperExportBar
                            busyAction = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    CreatorAndPrivacyEngines.shareBitmapToApps(
                                        context, bmp, "Caliber_Hub_Wall", "Share Wallpaper"
                                    ).map { "Ready to share!" }
                                }
                                busyAction = false
                                isError = res.isFailure
                                statusMsg = res.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Share failed." })
                            }
                        }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = { filters = WallpaperFilterParams(blurStrength = 0f, brightness = -0.10f, saturation = 1.18f, amoledDim = 0.25f) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("AMOLED Crisp") }
                        OutlinedButton(
                            onClick = { filters = WallpaperFilterParams(blurStrength = 0.45f, brightness = -0.08f, saturation = 1.05f, amoledDim = 0.20f) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Soft Blur") }
                        OutlinedButton(
                            onClick = { filters = WallpaperFilterParams() },
                            modifier = Modifier.weight(0.8f).height(48.dp)
                        ) { Text("Reset") }
                    }

                    Text("Blur: ${(filters.blurStrength * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = filters.blurStrength, onValueChange = { filters = filters.copy(blurStrength = it) }, valueRange = 0f..1f)
                    Text("Brightness: ${(filters.brightness * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = filters.brightness, onValueChange = { filters = filters.copy(brightness = it) }, valueRange = -0.45f..0.45f)
                    Text("Saturation: ${(filters.saturation * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = filters.saturation, onValueChange = { filters = filters.copy(saturation = it) }, valueRange = 0f..2f)
                    Text("AMOLED Dark Overlay: ${(filters.amoledDim * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = filters.amoledDim, onValueChange = { filters = filters.copy(amoledDim = it) }, valueRange = 0f..0.85f)
                }
            }
        }

        // Wallhaven Search & Category Chips
        if (activeTab == HubTab.WALLHAVEN) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Wallhaven (e.g. mountains)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("wallhaven_search_input")
                )
                FilledTonalIconButton(
                    onClick = { refreshFeed() },
                    modifier = Modifier.size(48.dp).testTag("wallhaven_search_btn")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search wallpapers")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WallpaperHubClient.wallhavenCategories.forEach { (label, query) ->
                    FilterChip(
                        selected = whCategory == query && searchQuery.isBlank(),
                        onClick = {
                            searchQuery = ""
                            whCategory = query
                        },
                        label = { Text(label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(
                when (activeTab) {
                    HubTab.BING -> "Bing Daily Editorial"
                    HubTab.WALLHAVEN -> "Wallhaven Portrait Feed"
                    HubTab.FAVORITES -> "Saved Favorites"
                }
            )
            if (activeTab != HubTab.FAVORITES) {
                IconButton(onClick = { refreshFeed() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh feed")
                }
            }
        }

        when {
            loading -> {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            feedError != null -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(feedError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Text(
                            "Offline or blocked? Try our 100% offline Wallpaper Factory, Mesh Gradient Lab, or Pattern Wallpapers tools.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = { refreshFeed() }, modifier = Modifier.height(48.dp)) {
                            Text("Retry Feed")
                        }
                    }
                }
            }
            items.isEmpty() -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            if (activeTab == HubTab.FAVORITES) Icons.Rounded.FavoriteBorder else Icons.Rounded.Wallpaper,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            if (activeTab == HubTab.FAVORITES) "No favorites saved yet." else "No wallpapers found.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { w ->
                                val fav = favorites.any { it.id == w.id }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.66f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { selectedItem = w }
                                ) {
                                    Box {
                                        AsyncImage(
                                            model = w.thumbUrl,
                                            contentDescription = w.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        IconButton(
                                            onClick = {
                                                favorites = WallpaperHubClient.toggleFavorite(context, w)
                                                if (activeTab == HubTab.FAVORITES) items = favorites
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                                        ) {
                                            Icon(
                                                if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "Favorite",
                                                tint = if (fav) Color(0xFFFF6B6B) else Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Column {
                                                Text(
                                                    w.title,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    w.resolution,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.78f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
