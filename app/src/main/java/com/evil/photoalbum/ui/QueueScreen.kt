@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.evil.photoalbum.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.evil.photoalbum.AppUiState
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.data.MediaItem
import com.evil.photoalbum.ui.theme.GlassStroke
import com.evil.photoalbum.util.MediaKind
import com.evil.photoalbum.util.MoveSuggestion
import com.evil.photoalbum.util.QueueViewMode
import com.evil.photoalbum.util.ScreenSuggestion
import com.evil.photoalbum.util.SimilarSuggestion
import com.evil.photoalbum.util.formatDate
import com.evil.photoalbum.util.formatShortDate
import com.evil.photoalbum.util.formatSize
import kotlin.math.roundToInt

private fun viewModeIcon(mode: QueueViewMode): ImageVector = when (mode) {
    QueueViewMode.LIST -> Icons.Rounded.ViewList
    QueueViewMode.GRID -> Icons.Rounded.GridView
    QueueViewMode.TABLE -> Icons.Rounded.TableRows
}

@Composable
fun QueueScreen(state: AppUiState, viewModel: AppViewModel) {
    val queue = state.queue
    val viewMode = state.queueViewMode
    val suggestions = state.suggestions
    var filterSource by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var pickerItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var pendingDelete by remember { mutableStateOf<List<MediaItem>?>(null) }
    var viewMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(queue) {
        selectedIds = selectedIds.intersect(queue.map { it.id }.toSet())
    }

    val sources = remember(queue) { queue.map { it.source }.distinct().sorted() }
    val effectiveFilter = filterSource?.takeIf { it in sources }
    val filtered = remember(queue, effectiveFilter) {
        if (effectiveFilter == null) queue else queue.filter { it.source == effectiveFilter }
    }
    val selectedItems = remember(queue, selectedIds) { queue.filter { it.id in selectedIds } }
    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }

    // Держим новые фото вверху: LazyColumn/LazyVerticalGrid с ключами при вставке сверху
    // удерживают старую первую карточку, из-за чего новое фото оказывалось бы выше видимой области.
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val topId = filtered.firstOrNull()?.id
    var lastTopId by remember { mutableStateOf(topId) }
    val openQueueRequests by viewModel.openQueueRequests.collectAsStateWithLifecycle()
    var handledOpenRequest by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(effectiveFilter, viewMode) {
        if (filtered.isNotEmpty()) {
            if (viewMode == QueueViewMode.GRID) gridState.scrollToItem(0) else listState.scrollToItem(0)
        }
    }
    LaunchedEffect(topId) {
        if (topId != lastTopId) {
            val nearTop = if (viewMode == QueueViewMode.GRID) {
                gridState.firstVisibleItemIndex <= 1
            } else {
                listState.firstVisibleItemIndex <= 1
            }
            if (nearTop) {
                if (viewMode == QueueViewMode.GRID) gridState.scrollToItem(0) else listState.scrollToItem(0)
            }
            lastTopId = topId
        }
    }
    LaunchedEffect(openQueueRequests) {
        if (openQueueRequests != handledOpenRequest) {
            handledOpenRequest = openQueueRequests
            if (filtered.isNotEmpty()) {
                if (viewMode == QueueViewMode.GRID) gridState.scrollToItem(0) else listState.scrollToItem(0)
            }
        }
    }

    val itemClick: (MediaItem) -> Unit = { item ->
        if (selectionMode) {
            selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
        } else {
            pickerItems = listOf(item)
        }
    }
    val itemLongClick: (MediaItem) -> Unit = { item ->
        selectionMode = true
        selectedIds = selectedIds + item.id
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (selectionMode) "Выбрано: ${selectedIds.size}" else "Разобрать",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!selectionMode) {
                            Text(
                                if (queue.isEmpty()) "Очередь пуста" else "Осталось: ${queue.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (selectionMode) {
                        TextButton(onClick = {
                            val ids = filtered.map { it.id }.toSet()
                            selectedIds = if (allFilteredSelected) selectedIds - ids else selectedIds + ids
                        }) {
                            Text(if (allFilteredSelected) "Снять" else "Все")
                        }
                        TextButton(onClick = {
                            selectionMode = false
                            selectedIds = emptySet()
                        }) {
                            Text("Отмена")
                        }
                    } else if (queue.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { viewMenuOpen = true }) {
                                Icon(
                                    imageVector = viewModeIcon(viewMode),
                                    contentDescription = "Вид: ${viewMode.label}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = viewMenuOpen,
                                onDismissRequest = { viewMenuOpen = false }
                            ) {
                                QueueViewMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        leadingIcon = { Icon(viewModeIcon(mode), contentDescription = null) },
                                        trailingIcon = {
                                            if (mode == viewMode) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        },
                                        onClick = {
                                            viewMenuOpen = false
                                            viewModel.setQueueViewMode(mode)
                                        }
                                    )
                                }
                            }
                        }
                        TextButton(onClick = { selectionMode = true }) { Text("Выбрать") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )

            if (queue.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = effectiveFilter == null,
                            onClick = { filterSource = null },
                            label = { Text("Все (${queue.size})") }
                        )
                    }
                    items(sources, key = { it }) { src ->
                        val count = queue.count { it.source == src }
                        FilterChip(
                            selected = effectiveFilter == src,
                            onClick = { filterSource = if (effectiveFilter == src) null else src },
                            label = { Text("$src ($count)") }
                        )
                    }
                }
            }

            if (queue.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Rounded.CheckCircle,
                        title = "Всё разобрано",
                        text = "Новые фото и скриншоты будут появляться здесь. Можно пересканировать галерею — пропущенные фото вернутся в очередь.",
                        action = {
                            OutlinedButton(
                                onClick = { viewModel.rescanGallery() },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Пересканировать галерею")
                            }
                        }
                    )
                }
            } else {
                when (viewMode) {
                    QueueViewMode.LIST -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { "list-${it.id}" }) { item ->
                                QueueCard(
                                    item = item,
                                    selectionMode = selectionMode,
                                    selected = item.id in selectedIds,
                                    suggestion = suggestions[item.id],
                                    onApplySuggestion = { viewModel.applySuggestion(item, suggestions[item.id]) },
                                    onClick = { itemClick(item) },
                                    onLongClick = { itemLongClick(item) },
                                    onOpenPicker = { pickerItems = listOf(item) },
                                    onSkip = { viewModel.skipPhotos(listOf(item)) },
                                    onDelete = { pendingDelete = listOf(item) }
                                )
                            }
                        }
                    }
                    QueueViewMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            gridItems(filtered, key = { it.id }) { item ->
                                QueueGridCard(
                                    item = item,
                                    selectionMode = selectionMode,
                                    selected = item.id in selectedIds,
                                    suggestion = suggestions[item.id],
                                    onApplySuggestion = { viewModel.applySuggestion(item, suggestions[item.id]) },
                                    onClick = { itemClick(item) },
                                    onLongClick = { itemLongClick(item) },
                                    onOpenPicker = { pickerItems = listOf(item) },
                                    onSkip = { viewModel.skipPhotos(listOf(item)) },
                                    onDelete = { pendingDelete = listOf(item) }
                                )
                            }
                        }
                    }
                    QueueViewMode.TABLE -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { "table-${it.id}" }) { item ->
                                Column {
                                    val suggestion = suggestions[item.id]
                                    QueueTableRow(
                                        item = item,
                                        selectionMode = selectionMode,
                                        selected = item.id in selectedIds,
                                        onClick = { itemClick(item) },
                                        onLongClick = { itemLongClick(item) },
                                        onOpenPicker = { pickerItems = listOf(item) },
                                        onSkip = { viewModel.skipPhotos(listOf(item)) },
                                        onDelete = { pendingDelete = listOf(item) }
                                    )
                                    if (!selectionMode && suggestion != null) {
                                        SuggestionPill(
                                            suggestion = suggestion,
                                            onClick = { viewModel.applySuggestion(item, suggestion) },
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, GlassStroke),
                tonalElevation = 2.dp,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { pickerItems = selectedItems },
                        enabled = selectedItems.isNotEmpty(),
                        modifier = Modifier.weight(1.2f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("В альбом", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            viewModel.skipPhotos(selectedItems)
                            selectionMode = false
                            selectedIds = emptySet()
                        },
                        enabled = selectedItems.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Оставить", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { pendingDelete = selectedItems },
                        enabled = selectedItems.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Удалить", maxLines = 1, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    pendingDelete?.let { items ->
        DeletePhotosDialog(
            items = items,
            onConfirm = {
                viewModel.deletePhotos(items)
                pendingDelete = null
                selectionMode = false
                selectedIds = emptySet()
            },
            onDismiss = { pendingDelete = null }
        )
    }

    pickerItems?.let { items ->
        AlbumPickerSheet(
            items = items,
            albums = state.albums,
            suggestion = if (items.size == 1) state.suggestions[items[0].id] else null,
            viewModel = viewModel,
            onDismiss = {
                pickerItems = null
                selectionMode = false
                selectedIds = emptySet()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueCard(
    item: MediaItem,
    selectionMode: Boolean,
    selected: Boolean,
    suggestion: MoveSuggestion?,
    onApplySuggestion: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenPicker: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val thumbSize = 120.dp
    val thumbShape = RoundedCornerShape(18.dp)
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, GlassStroke, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Box {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(thumbSize)
                        .clip(thumbShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                if (selectionMode) {
                    Box(
                        Modifier
                            .size(thumbSize)
                            .clip(thumbShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent
                            )
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = thumbShape
                            )
                    )
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(7.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, GlassStroke)
                        ) {
                        Text(
                            item.source,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatSize(item.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    formatDate(item.dateAddedMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (!selectionMode && suggestion != null) {
                    Spacer(Modifier.height(6.dp))
                    SuggestionPill(
                        suggestion = suggestion,
                        onClick = onApplySuggestion
                    )
                }
                if (!selectionMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = onOpenPicker,
                            modifier = Modifier.height(34.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(11.dp)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("В альбом", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onSkip, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Rounded.VisibilityOff,
                                contentDescription = "Оставить как есть",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueGridCard(
    item: MediaItem,
    selectionMode: Boolean,
    selected: Boolean,
    suggestion: MoveSuggestion?,
    onApplySuggestion: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenPicker: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, GlassStroke, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, GlassStroke)
                ) {
                    Text(
                        item.source,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                if (selectionMode) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent
                            )
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(10.dp)) {
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${formatShortDate(item.dateAddedMs)} · ${formatSize(item.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!selectionMode && suggestion != null) {
                    Spacer(Modifier.height(6.dp))
                    SuggestionPill(
                        suggestion = suggestion,
                        onClick = onApplySuggestion
                    )
                }
                if (!selectionMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = onOpenPicker,
                            modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "В альбом",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onSkip, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Rounded.VisibilityOff,
                                contentDescription = "Оставить как есть",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueTableRow(
    item: MediaItem,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenPicker: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val thumbShape = RoundedCornerShape(10.dp)
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, GlassStroke, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(58.dp)) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(thumbShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                if (selectionMode) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(thumbShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent
                            )
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = thumbShape
                            )
                    )
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${item.source} · ${formatShortDate(item.dateAddedMs)} · ${formatSize(item.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selectionMode) {
                IconButton(onClick = onOpenPicker, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.CreateNewFolder,
                        contentDescription = "В альбом",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onSkip, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.VisibilityOff,
                        contentDescription = "Оставить как есть",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Удалить",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionPill(
    suggestion: MoveSuggestion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector
    val line1: String
    val line2: String
    when (suggestion) {
        is ScreenSuggestion -> {
            icon = if (suggestion.kind == MediaKind.MOVIE) Icons.Rounded.Movie else Icons.Rounded.Tv
            line1 = "${suggestion.kind.label} · «${suggestion.title}»"
            line2 = "→ ${suggestion.targetLabel}"
        }
        is SimilarSuggestion -> {
            icon = Icons.Rounded.PhotoAlbum
            line1 = "Похоже на «${suggestion.targetLabel}»"
            line2 = "→ Перенести · ${(suggestion.similarity * 100f).roundToInt()}%"
        }
    }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, GlassStroke)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    line1,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    line2,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Перенести по подсказке",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun DeletePhotosDialog(
    items: List<MediaItem>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = if (items.size == 1) "Удалить фото?" else "Удалить фото: ${items.size}?"
    val text = if (items.size == 1) {
        "Файл «${items[0].displayName}» будет удалён из памяти телефона без возможности восстановления."
    } else {
        "Выбранные фото (${items.size}) будут удалены из памяти телефона без возможности восстановления."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Удалить", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
