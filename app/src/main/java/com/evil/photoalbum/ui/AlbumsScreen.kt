@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.evil.photoalbum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.evil.photoalbum.AlbumUi
import com.evil.photoalbum.AppUiState
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.data.GalleryAlbum
import com.evil.photoalbum.data.ObjectEntity
import com.evil.photoalbum.ui.theme.GlassStroke
import com.evil.photoalbum.util.FolderNames

private const val FILTER_ALL = "*"
private const val FILTER_UNASSIGNED = ""

@Composable
fun AlbumsScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onOpenAlbum: (Long) -> Unit,
    onOpenGalleryAlbum: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text("Альбомы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                state.albums.isEmpty() && state.galleryAlbums.isEmpty() -> "Пока пусто"
                                state.galleryAlbums.isEmpty() ->
                                    "Альбомов: ${state.albums.size} · ${photosLabel(state.albumPhotos.size)}"
                                else ->
                                    "Мои: ${state.albums.size} · Галерея: ${state.galleryAlbums.size} · ${photosLabel(state.albumPhotos.size)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
            if (state.albums.isEmpty() && state.galleryAlbums.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Пока нет альбомов",
                        text = "Создайте первый альбом — фото будут раскладываться по папкам, которые появятся в галерее."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listItems(state.albums, key = { it.album.id }) { album ->
                        AlbumCard(album = album, onClick = { onOpenAlbum(album.album.id) })
                    }
                    if (state.galleryAlbums.isNotEmpty()) {
                        item(key = "gallery-header") {
                            Column(Modifier.padding(top = if (state.albums.isNotEmpty()) 8.dp else 0.dp)) {
                                Text(
                                    "Альбомы галереи",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Существующие папки с фото на устройстве — откройте, чтобы переименовать, удалить фото или перенести их в альбомы приложения",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        listItems(state.galleryAlbums, key = { "gallery-${it.relativePath}" }) { album ->
                            GalleryAlbumCard(album = album, onClick = { onOpenGalleryAlbum(album.relativePath) })
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { showCreate = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Новый альбом", fontWeight = FontWeight.SemiBold)
        }
    }

    if (showCreate) {
        CreateAlbumDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, onResult ->
                viewModel.createAlbum(name) { created -> onResult(created != null) }
            }
        )
    }
}

@Composable
private fun AlbumCard(album: AlbumUi, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().border(1.dp, GlassStroke, shape),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (album.coverUri != null) {
                    AsyncImage(
                        model = album.coverUri,
                        contentDescription = album.album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        album.album.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    CountBadge(text = album.totalCount.toString())
                }
                Spacer(Modifier.height(4.dp))
                val counts = album.objectCounts
                val objectsLine = when {
                    album.objects.isEmpty() -> ""
                    counts.isNotEmpty() -> album.objects.mapNotNull { obj ->
                        counts[obj.name]?.let { "${obj.name}: $it" }
                    }.joinToString(" · ")
                    else -> "Шаблоны: " + album.objects.joinToString(", ") { it.name }
                }
                Text(
                    photosLabel(album.totalCount) +
                        if (album.unassignedCount > 0) " · без уточнения: ${album.unassignedCount}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (objectsLine.isNotEmpty()) {
                    Text(
                        objectsLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GalleryAlbumCard(album: GalleryAlbum, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().border(1.dp, GlassStroke, shape),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (album.coverUri != null) {
                    AsyncImage(
                        model = album.coverUri,
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    CountBadge(text = album.photoCount.toString())
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    photosLabel(album.photoCount) + " · альбом галереи",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    album.relativePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CreateAlbumDialog(
    onDismiss: () -> Unit,
    onCreate: (String, (Boolean) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Новый альбом") },
        text = {
            Column {
                Text(
                    "Название станет именем папки в галерее. Объекты и места можно добавить потом.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Например: Работа") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    enabled = !busy
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    onCreate(name) { ok ->
                        busy = false
                        if (ok) onDismiss()
                    }
                },
                enabled = name.isNotBlank() && !busy,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (busy) "Создаю…" else "Создать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") }
        }
    )
}

@Composable
fun AlbumDetailScreen(
    albumId: Long,
    state: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    val albumUi = state.albums.firstOrNull { it.album.id == albumId }
    if (albumUi == null) {
        LaunchedEffect(albumId, state.albums) { onBack() }
        return
    }

    val albumName = albumUi.album.name
    val objects = albumUi.objects
    val folderMap = remember(albumName, objects) {
        buildMap {
            put(FolderNames.folderName(albumName, null), null as String?)
            objects.forEach { obj -> put(FolderNames.folderName(albumName, obj.name), obj.name) }
        }
    }
    val photos = remember(state.albumPhotos, folderMap) {
        state.albumPhotos.filter { folderMap.containsKey(it.relativePath.substringAfterLast('/')) }
    }
    fun objectOf(photo: com.evil.photoalbum.data.MediaItem): String? =
        folderMap[photo.relativePath.substringAfterLast('/')]

    val unassignedCount = photos.count { objectOf(it) == null }
    fun countFor(obj: String): Int = photos.count { objectOf(it) == obj }

    var selectedFilter by remember(albumId) { mutableStateOf(FILTER_ALL) }
    val effectiveFilter = when (selectedFilter) {
        FILTER_ALL -> FILTER_ALL
        FILTER_UNASSIGNED -> if (unassignedCount > 0) FILTER_UNASSIGNED else FILTER_ALL
        else -> if (objects.any { it.name == selectedFilter }) selectedFilter else FILTER_ALL
    }
    val filteredPhotos = when (effectiveFilter) {
        FILTER_ALL -> photos
        FILTER_UNASSIGNED -> photos.filter { objectOf(it) == null }
        else -> photos.filter { objectOf(it) == effectiveFilter }
    }

    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showObjects by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад")
                }
            },
            title = {
                Column {
                    Text(
                        albumName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        photosLabel(photos.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(onClick = { showRename = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Переименовать")
                }
                IconButton(onClick = { showDelete = true }) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Удалить альбом",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = effectiveFilter == FILTER_ALL,
                onClick = { selectedFilter = FILTER_ALL },
                label = { Text("Все (${photos.size})") }
            )
            if (unassignedCount > 0) {
                FilterChip(
                    selected = effectiveFilter == FILTER_UNASSIGNED,
                    onClick = { selectedFilter = FILTER_UNASSIGNED },
                    label = { Text("Без уточнения ($unassignedCount)") }
                )
            }
            objects.forEach { obj ->
                val count = countFor(obj.name)
                FilterChip(
                    selected = effectiveFilter == obj.name,
                    onClick = { selectedFilter = obj.name },
                    label = { Text(if (count > 0) "${obj.name} ($count)" else obj.name) }
                )
            }
            AssistChip(
                onClick = { showObjects = true },
                label = { Text("Объекты") },
                leadingIcon = {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            )
        }
        Spacer(Modifier.height(6.dp))

        if (filteredPhotos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = if (photos.isEmpty()) "Здесь пока нет фото" else "В этом объекте пока нет фото",
                    text = "Откройте раздел «Разобрать», выберите фото и укажите альбом «$albumName»."
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredPhotos, key = { it.id }) { photo ->
                    AsyncImage(
                        model = photo.uri,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { viewModel.openInGallery(photo) }
                    )
                }
            }
        }
    }

    if (showRename) {
        RenameAlbumDialog(
            initialName = albumName,
            onDismiss = { showRename = false },
            onRename = { newName, onResult ->
                viewModel.renameAlbum(albumId, newName) { ok -> onResult(ok) }
            }
        )
    }

    if (showObjects) {
        ObjectsDialog(
            albumId = albumId,
            albumName = albumName,
            objects = objects,
            viewModel = viewModel,
            onDismiss = { showObjects = false }
        )
    }

    if (showDelete) {
        DeleteAlbumDialog(
            albumName = albumName,
            photosCount = photos.size,
            busy = deleting,
            onDismiss = { if (!deleting) showDelete = false },
            onReturnToQueue = {
                deleting = true
                viewModel.deleteAlbum(albumId, deleteFiles = false) { ok ->
                    deleting = false
                    if (ok) {
                        showDelete = false
                        onBack()
                    }
                }
            },
            onDeleteFiles = {
                deleting = true
                viewModel.deleteAlbum(albumId, deleteFiles = true) { ok ->
                    deleting = false
                    if (ok) {
                        showDelete = false
                        onBack()
                    }
                }
            }
        )
    }
}

@Composable
private fun RenameAlbumDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onRename: (String, (Boolean) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Переименовать альбом") },
        text = {
            Column {
                Text(
                    "Папки альбома и его объектов в галерее тоже переименуются, фото останутся на месте.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    enabled = !busy,
                    placeholder = { Text("Название альбома") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    onRename(name) { ok ->
                        busy = false
                        if (ok) onDismiss()
                    }
                },
                enabled = name.isNotBlank() && name != initialName && !busy,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (busy) "Переименовываю…" else "Переименовать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") }
        }
    )
}

@Composable
private fun ObjectsDialog(
    albumId: Long,
    albumName: String,
    objects: List<ObjectEntity>,
    viewModel: AppViewModel,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Объекты и места") },
        text = {
            Column {
                Text(
                    "Подсказки для альбома «$albumName». Своё название при переносе тоже сохраняется сюда. Удалить можно только объект без фото.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (objects.isEmpty()) {
                    Text(
                        "Пока нет объектов. Добавьте, например, «Офис» или «Объект 7».",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listItems(objects, key = { it.id }) { obj ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    obj.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { viewModel.deleteObject(albumId, obj.name) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Удалить объект ${obj.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Новый объект") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    enabled = !busy
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    viewModel.addObject(albumId, newName) { ok ->
                        busy = false
                        if (ok) newName = ""
                    }
                },
                enabled = newName.isNotBlank() && !busy,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Готово") }
        }
    )
}

@Composable
private fun DeleteAlbumDialog(
    albumName: String,
    photosCount: Int,
    busy: Boolean,
    onDismiss: () -> Unit,
    onReturnToQueue: () -> Unit,
    onDeleteFiles: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Удалить альбом «$albumName»?") },
        text = {
            Column {
                if (photosCount == 0) {
                    Text("Альбом и его шаблоны объектов будут удалены. Фото в нём нет.")
                } else {
                    Text("В альбоме ${photosLabel(photosCount)}. Что с ними сделать?")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "«Вернуть в очередь» — файлы переместятся в Pictures/ВозвратИзАльбомов и снова появятся в разделе «Разобрать».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (photosCount == 0) {
                    Button(onClick = onDeleteFiles, enabled = !busy, shape = RoundedCornerShape(12.dp)) {
                        Text(if (busy) "Удаляю…" else "Удалить альбом")
                    }
                } else {
                    Button(onClick = onReturnToQueue, enabled = !busy, shape = RoundedCornerShape(12.dp)) {
                        Text(if (busy) "Обрабатываю…" else "Вернуть фото в очередь")
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onDeleteFiles, enabled = !busy) {
                        Text("Удалить фото навсегда", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") }
        }
    )
}
