@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.evil.photoalbum.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.evil.photoalbum.AppUiState
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.data.MediaItem
import com.evil.photoalbum.util.formatDate
import com.evil.photoalbum.util.formatSize

@Composable
fun QueueScreen(state: AppUiState, viewModel: AppViewModel) {
    val queue = state.queue
    var filterSource by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var pickerItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var pendingDelete by remember { mutableStateOf<List<MediaItem>?>(null) }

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

    // Держим новые фото вверху: LazyColumn с ключами при вставке сверху удерживает старую
    // первую карточку, из-за чего новое фото оказывалось бы выше видимой области.
    val listState = rememberLazyListState()
    val topId = filtered.firstOrNull()?.id
    var lastTopId by remember { mutableStateOf(topId) }
    val openQueueRequests by viewModel.openQueueRequests.collectAsStateWithLifecycle()
    var handledOpenRequest by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(effectiveFilter) {
        if (filtered.isNotEmpty()) listState.scrollToItem(0)
    }
    LaunchedEffect(topId) {
        if (topId != lastTopId) {
            if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
            lastTopId = topId
        }
    }
    LaunchedEffect(openQueueRequests) {
        if (openQueueRequests != handledOpenRequest) {
            handledOpenRequest = openQueueRequests
            if (filtered.isNotEmpty()) listState.scrollToItem(0)
        }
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
                        TextButton(onClick = { selectionMode = true }) { Text("Выбрать") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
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
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        QueueCard(
                            item = item,
                            selectionMode = selectionMode,
                            selected = item.id in selectedIds,
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                                } else {
                                    pickerItems = listOf(item)
                                }
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedIds = selectedIds + item.id
                            },
                            onSkip = { viewModel.skipPhotos(listOf(item)) },
                            onDelete = { pendingDelete = listOf(item) }
                        )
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
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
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
                        .size(92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                if (selectionMode) {
                    Box(
                        Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent
                            )
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(14.dp)
                            )
                    )
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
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
                if (!selectionMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = onClick,
                            modifier = Modifier.height(34.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            shape = RoundedCornerShape(11.dp)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("В альбом", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onSkip, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.VisibilityOff,
                                contentDescription = "Оставить как есть",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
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
