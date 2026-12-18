@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.evil.photoalbum.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.evil.photoalbum.AppUiState
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.data.GalleryAlbum
import com.evil.photoalbum.data.MediaItem
import com.evil.photoalbum.ui.theme.GlassStroke
import com.evil.photoalbum.util.GalleryFolders

/**
 * Существующий альбом галереи (папка на устройстве): просмотр фото, выбор нескольких фото,
 * перенос в альбом приложения, перенос в другой альбом галереи, удаление фото,
 * переименование и удаление всего альбома.
 */
@Composable
fun GalleryAlbumScreen(
    relativePath: String,
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    val norm = remember(relativePath) { GalleryFolders.normalize(relativePath) }
    val album = state.galleryAlbums.firstOrNull { it.relativePath.equals(norm, ignoreCase = true) }
    if (album == null) {
        LaunchedEffect(relativePath, state.galleryAlbums) { onBack() }
        return
    }
    val photos = album.photos
    var selectedIds by remember(album.relativePath) { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(photos) {
        if (selectedIds.isNotEmpty()) {
            val existing = photos.map { it.id }.toSet()
            val pruned = selectedIds.intersect(existing)
            if (pruned.size != selectedIds.size) selectedIds = pruned
        }
    }
    val selectedPhotos = photos.filter { it.id in selectedIds }
    val selectionMode = selectedIds.isNotEmpty()
    val otherGallery = state.galleryAlbums.filter { !it.relativePath.equals(album.relativePath, ignoreCase = true) }

    var showRename by remember { mutableStateOf(false) }
    var showDeleteAlbum by remember { mutableStateOf(false) }
    var showDeletePhotos by remember { mutableStateOf(false) }
    var showMoveGallery by remember { mutableStateOf(false) }
    var pickerItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (selectionMode) {
                    Column {
                        Text(
                            "Выбрано: ${selectedPhotos.size}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            album.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Column {
                        Text(
                            album.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${album.photoCount} фото · ${album.relativePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = {
                    if (selectionMode) selectedIds = emptySet() else onBack()
                }) {
                    Icon(
                        Icons.Rounded.ArrowBack,
                        contentDescription = if (selectionMode) "Отменить выбор" else "Назад"
                    )
                }
            },
            actions = {
                if (selectionMode) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Снять выделение")
                    }
                } else {
                    IconButton(onClick = { showRename = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Переименовать альбом")
                    }
                    IconButton(onClick = { showDeleteAlbum = true }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Удалить альбом",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        if (selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { pickerItems = selectedPhotos },
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("В альбом", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showMoveGallery = true },
                    enabled = !busy && otherGallery.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Переместить", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showDeletePhotos = true },
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Удалить", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }

        if (photos.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "В этом альбоме нет фото",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!selectionMode) {
                    item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Нажмите и удерживайте фото, чтобы выбрать несколько. Обычное нажатие открывает фото в галерее.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }
                items(photos, key = { it.id }) { photo ->
                    val isSelected = photo.id in selectedIds
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                    } else {
                                        viewModel.openInGallery(photo)
                                    }
                                },
                                onLongClick = {
                                    selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                }
                            )
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else GlassStroke,
                                shape = shape
                            )
                    ) {
                        AsyncImage(
                            model = photo.uri,
                            contentDescription = photo.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Выбрано",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pickerItems?.let { items ->
        AlbumPickerSheet(
            items = items,
            albums = state.albums,
            suggestion = null,
            viewModel = viewModel,
            onDismiss = {
                pickerItems = null
                selectedIds = emptySet()
            }
        )
    }

    if (showRename) {
        RenameGalleryAlbumDialog(
            initialName = album.name,
            busy = busy,
            onDismiss = { if (!busy) showRename = false },
            onConfirm = { newName ->
                busy = true
                viewModel.renameGalleryAlbum(album.relativePath, newName) { ok ->
                    busy = false
                    if (ok) {
                        showRename = false
                        onBack()
                    }
                }
            }
        )
    }

    if (showDeleteAlbum) {
        AlertDialog(
            onDismissRequest = { if (!busy) showDeleteAlbum = false },
            title = { Text("Удалить альбом «${album.name}»?") },
            text = {
                Text(
                    "Все фото из папки ${album.relativePath} (${album.photoCount} шт.) будут удалены с устройства безвозвратно."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        busy = true
                        viewModel.deleteGalleryAlbum(album.relativePath) { ok ->
                            busy = false
                            showDeleteAlbum = false
                            if (ok) onBack()
                        }
                    },
                    enabled = !busy
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAlbum = false }, enabled = !busy) { Text("Отмена") }
            }
        )
    }

    if (showDeletePhotos) {
        AlertDialog(
            onDismissRequest = { showDeletePhotos = false },
            title = { Text("Удалить выбранные фото?") },
            text = {
                Text(
                    "Будет удалено фото: ${selectedPhotos.size}. Файлы будут удалены с устройства безвозвратно."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeletePhotos = false
                    val items = selectedPhotos
                    selectedIds = emptySet()
                    viewModel.deletePhotos(items)
                }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePhotos = false }) { Text("Отмена") }
            }
        )
    }

    if (showMoveGallery) {
        AlertDialog(
            onDismissRequest = { showMoveGallery = false },
            title = { Text("Переместить в альбом галереи") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listItems(otherGallery, key = { it.relativePath }) { target ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = {
                                        showMoveGallery = false
                                        val items = selectedPhotos
                                        viewModel.moveToGalleryFolder(items, target.relativePath) { ok ->
                                            if (ok) selectedIds = emptySet()
                                        }
                                    },
                                    onLongClick = {}
                                )
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                target.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${target.photoCount} фото · ${target.relativePath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveGallery = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun RenameGalleryAlbumDialog(
    initialName: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать альбом") },
        text = {
            Column {
                Text(
                    "Папка на устройстве будет переименована, все фото останутся в ней.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Новое название") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = !busy && name.isNotBlank()
            ) { Text(if (busy) "Переименовываю…" else "Переименовать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") }
        }
    )
}
