package com.evil.photoalbum.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evil.photoalbum.AlbumUi
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.data.AlbumEntity
import com.evil.photoalbum.data.MediaItem
import com.evil.photoalbum.ui.theme.GlassSheet
import com.evil.photoalbum.ui.theme.GlassStroke
import com.evil.photoalbum.util.FolderNames
import com.evil.photoalbum.util.MoveSuggestion
import com.evil.photoalbum.util.ScreenSuggestion
import com.evil.photoalbum.util.SimilarSuggestion
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerSheet(
    items: List<MediaItem>,
    albums: List<AlbumUi>,
    suggestion: MoveSuggestion? = null,
    viewModel: AppViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val suggestedAlbum = remember(suggestion, albums) {
        suggestion?.let { s -> albums.firstOrNull { it.album.name.equals(s.albumName, ignoreCase = true) } }
    }
    var selectedAlbumId by remember { mutableStateOf(suggestedAlbum?.album?.id) }
    var pendingAlbum by remember { mutableStateOf<AlbumEntity?>(null) }
    var transferring by remember { mutableStateOf(false) }

    val resolvedAlbum: AlbumUi? = albums.firstOrNull { it.album.id == selectedAlbumId }
        ?: pendingAlbum?.takeIf { it.id == selectedAlbumId }
            ?.let { entity -> AlbumUi(entity, emptyList(), 0, null, emptyMap(), 0) }

    BackHandler(enabled = selectedAlbumId != null && !transferring) {
        selectedAlbumId = null
    }

    ModalBottomSheet(
        onDismissRequest = { if (!transferring) onDismiss() },
        sheetState = sheetState,
        containerColor = GlassSheet,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            if (resolvedAlbum == null) {
                AlbumListStage(
                    itemsCount = items.size,
                    albums = albums,
                    onSelect = { album ->
                        pendingAlbum = null
                        selectedAlbumId = album.album.id
                    },
                    onCreate = { name, onCreated ->
                        viewModel.createAlbum(name) { created ->
                            if (created != null) {
                                pendingAlbum = created
                                selectedAlbumId = created.id
                                onCreated(true)
                            } else {
                                onCreated(false)
                            }
                        }
                    }
                )
            } else {
                ObjectStage(
                    items = items,
                    albumUi = resolvedAlbum,
                    suggestion = suggestion,
                    transferring = transferring,
                    onBack = { selectedAlbumId = null },
                    onTransfer = { objectRaw ->
                        transferring = true
                        viewModel.moveToAlbum(items, resolvedAlbum.album.id, objectRaw) { ok ->
                            transferring = false
                            if (ok) onDismiss()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AlbumListStage(
    itemsCount: Int,
    albums: List<AlbumUi>,
    onSelect: (AlbumUi) -> Unit,
    onCreate: (String, (Boolean) -> Unit) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var newAlbumName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    Text("Куда положить?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Text(
        photosLabel(itemsCount),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Поиск альбома") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp)
    )
    val filtered = albums.filter { it.album.name.contains(query.trim(), ignoreCase = true) }
    Spacer(Modifier.height(8.dp))
    if (filtered.isEmpty()) {
        Text(
            if (albums.isEmpty()) "Альбомов пока нет — создайте первый ниже." else "Ничего не найдено. Можно создать новый альбом ниже.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp)
        )
    } else {
        LazyColumn(
            modifier = Modifier.heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered, key = { it.album.id }) { album ->
                Surface(
                    onClick = { onSelect(album) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(1.dp, GlassStroke)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                album.album.name.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                album.album.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = buildString {
                                append(photosLabel(album.totalCount))
                                if (album.objects.isNotEmpty()) append(" · объектов: ${album.objects.size}")
                            }
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Text("Новый альбом", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = newAlbumName,
            onValueChange = { newAlbumName = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Например: Работа") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = {
                if (!creating) {
                    creating = true
                    onCreate(newAlbumName) { ok ->
                        creating = false
                        if (ok) newAlbumName = ""
                    }
                }
            },
            enabled = newAlbumName.isNotBlank() && !creating,
            modifier = Modifier.height(56.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            if (creating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Создать")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObjectStage(
    items: List<MediaItem>,
    albumUi: AlbumUi,
    suggestion: MoveSuggestion?,
    transferring: Boolean,
    onBack: () -> Unit,
    onTransfer: (String?) -> Unit
) {
    val albumId = albumUi.album.id
    val suggestedForAlbum = suggestion?.takeIf { it.albumName.equals(albumUi.album.name, ignoreCase = true) }
    val suggestedObjectName = suggestedForAlbum?.objectName?.let { objName ->
        albumUi.objects.firstOrNull { it.name.equals(objName, ignoreCase = true) }?.name
    }
    var customMode by remember(albumId) { mutableStateOf(false) }
    var selectedObject by remember(albumId) { mutableStateOf<String?>(suggestedObjectName) }
    var customText by remember(albumId) { mutableStateOf("") }
    val objects = albumUi.objects

    LaunchedEffect(objects, customMode, selectedObject) {
        if (!customMode && selectedObject != null && objects.none { it.name == selectedObject }) {
            selectedObject = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        TextButton(
            onClick = onBack,
            enabled = !transferring,
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Альбом: ${albumUi.album.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("К какому объекту или месту относится?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (items.size == 1) items[0].displayName else photosLabel(items.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (suggestedForAlbum != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, GlassStroke)
            ) {
                val bannerIcon = when (suggestedForAlbum) {
                    is ScreenSuggestion ->
                        if (suggestedForAlbum.kind == com.evil.photoalbum.util.MediaKind.MOVIE) Icons.Rounded.Movie else Icons.Rounded.Tv
                    is SimilarSuggestion -> Icons.Rounded.PhotoAlbum
                }
                val bannerTitle = when (suggestedForAlbum) {
                    is ScreenSuggestion -> "Распознано: ${suggestedForAlbum.kind.label} · «${suggestedForAlbum.title}»"
                    is SimilarSuggestion -> "Похоже на «${suggestedForAlbum.targetLabel}»"
                }
                val bannerSubtitle = when (suggestedForAlbum) {
                    is ScreenSuggestion -> "Предлагаем: ${suggestedForAlbum.albumName} → ${suggestedForAlbum.objectName}"
                    is SimilarSuggestion ->
                        "Совпадение ${(suggestedForAlbum.similarity * 100f).roundToInt()}% · " +
                            "предлагаем: ${suggestedForAlbum.albumName}" +
                            (suggestedForAlbum.objectName?.let { " → $it" } ?: "")
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = bannerIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            bannerTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            bannerSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !customMode && selectedObject == null,
                onClick = {
                    selectedObject = null
                    customMode = false
                },
                label = { Text("Без уточнения") }
            )
            objects.forEach { obj ->
                FilterChip(
                    selected = !customMode && selectedObject == obj.name,
                    onClick = {
                        selectedObject = obj.name
                        customMode = false
                    },
                    label = { Text(obj.name) }
                )
            }
            FilterChip(
                selected = customMode,
                onClick = {
                    customMode = true
                    selectedObject = null
                },
                label = { Text("Своё название") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        if (customMode) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = customText,
                onValueChange = { customText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Например: Объект 7 или Кафе") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                enabled = !transferring,
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Название сохранится в шаблоны альбома «${albumUi.album.name}»",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(16.dp))

        val effectiveObject: String? = when {
            customMode -> customText.trim().takeIf { it.isNotEmpty() }
            else -> selectedObject
        }
        val canTransfer = !transferring && (!customMode || customText.isNotBlank())
        val previewPath = "Pictures/ФотоАльбомы/" + FolderNames.folderName(albumUi.album.name, effectiveObject)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, GlassStroke)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Папка назначения",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        previewPath,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onBack,
                enabled = !transferring,
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Назад")
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = {
                    val objRaw = if (customMode) customText.trim() else selectedObject
                    onTransfer(objRaw)
                },
                enabled = canTransfer,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (transferring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Переношу…")
                } else {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (items.size == 1) "Перенести" else "Перенести (${items.size})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
