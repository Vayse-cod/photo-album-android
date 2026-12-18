@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.evil.photoalbum.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.evil.photoalbum.BuildConfig
import com.evil.photoalbum.ui.theme.GlassHeader
import com.evil.photoalbum.ui.theme.GlassStroke
import com.evil.photoalbum.AppUiState
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.util.SimilarityAnalyzer
import com.evil.photoalbum.util.formatDate
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(state: AppUiState, viewModel: AppViewModel) {
    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refresh() }
    var showAddExcluded by remember { mutableStateOf(false) }
    var threshold by remember { mutableStateOf(state.similarityThreshold) }
    LaunchedEffect(state.similarityThreshold) { threshold = state.similarityThreshold }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refresh()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        stickyHeader {
            TopAppBar(
                title = { Text("Настройки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GlassHeader,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsCard(title = "Фоновая служба") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Следить за новыми фото", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "Уведомление, когда в галерее появляется новый снимок или скриншот",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = state.backgroundWatchEnabled,
                            onCheckedChange = { viewModel.setBackgroundWatchEnabled(it) }
                        )
                    }
                    if (state.backgroundWatchEnabled && !state.notificationsGranted) {
                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Column(Modifier.padding(10.dp)) {
                                Text(
                                    "Уведомления запрещены — напоминания о новых фото не будут видны.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                TextButton(
                                    onClick = { requestNotifications() },
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) {
                                    Text("Разрешить уведомления")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.openBatteryOptimizationSettings() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Отключить оптимизацию батареи")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Чтобы система не останавливала службу в фоне. На некоторых прошивках также поможет разрешить автозапуск.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SettingsCard(title = "Умное распознавание") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Распознавать фильмы, сериалы и похожие фото", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "Офлайн: OCR читает названия на скриншотах (в заголовке и комментариях) и предлагает «Посмотреть → Фильмы/Сериалы»; визуальный поиск сравнивает новые фото с уже разложенными по альбомам и предлагает подходящий альбом. Всё работает на устройстве, без интернета.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = state.smartRecognitionEnabled,
                            onCheckedChange = { viewModel.setSmartRecognitionEnabled(it) }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Порог схожести для подсказок альбомов",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${(threshold * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = threshold,
                        onValueChange = { threshold = it },
                        onValueChangeFinished = { viewModel.setSimilarityThreshold(threshold) },
                        valueRange = SimilarityAnalyzer.MIN_THRESHOLD..SimilarityAnalyzer.MAX_THRESHOLD,
                        enabled = state.smartRecognitionEnabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "50% — больше подсказок",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "95% — строже",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Насколько новое фото должно быть похоже на фото из альбома, чтобы появилась подсказка «Похоже на …». По умолчанию 72%. Изменение сразу пересчитывает подсказки в очереди; при сомнении (небольшой отрыв от второго альбома) подсказка не показывается.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SettingsCard(title = "Обновления") {
                    Text(
                        "Установлена версия ${BuildConfig.VERSION_NAME}. Приложение проверит новые релизы на GitHub и предложит скачать APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { viewModel.checkForUpdates(manual = true) },
                        enabled = !state.updateChecking && !state.updateDownloading,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (state.updateChecking) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Проверяю…")
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Проверить обновления")
                        }
                    }
                }

                SettingsCard(title = "Галерея") {
                    Text(
                        "Очередь: " + if (state.thresholdSec == 0L) {
                            "все фото из галереи"
                        } else {
                            "только новые фото с ${formatDate(state.thresholdSec * 1000L)}"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Пересканирование вернёт пропущенные фото в очередь, снимет фильтр «только новые» и заново проверит все снимки.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { viewModel.rescanGallery() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Пересканировать галерею")
                    }
                }

                SettingsCard(title = "Исключённые папки") {
                    Text(
                        "Фото из этих папок не попадают в очередь и не вызывают уведомлений. Например: DCIM/Camera или Pictures/Telegram.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    if (state.excludedFolders.isEmpty()) {
                        Text(
                            "Пока ничего не исключено",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.excludedFolders.forEach { folder ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.FolderOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(folder, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { viewModel.removeExcludedFolder(folder) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Убрать папку $folder",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showAddExcluded = true },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Добавить папку")
                    }
                }

                SettingsCard(title = "Доступы") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (state.hasAllFilesAccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (state.hasAllFilesAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Доступ ко всем файлам: " + if (state.hasAllFilesAccess) "получен" else "не предоставлен",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (!state.hasAllFilesAccess) {
                            TextButton(onClick = { viewModel.openAllFilesAccessSettings() }) { Text("Открыть") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (state.notificationsGranted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (state.notificationsGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Уведомления: " + if (state.notificationsGranted) "разрешены" else "запрещены",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (!state.notificationsGranted) {
                            TextButton(onClick = { requestNotifications() }) { Text("Разрешить") }
                        }
                    }
                }

                Text(
                    "ФотоАльбом ${BuildConfig.VERSION_NAME} · фото обрабатываются локально; интернет — только для проверки обновлений на GitHub\nАльбомы сохраняются в Pictures/ФотоАльбомы",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (showAddExcluded) {
        AddExcludedFolderDialog(
            onDismiss = { showAddExcluded = false },
            onAdd = { path, onResult ->
                viewModel.addExcludedFolder(path) { ok -> onResult(ok) }
            }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().border(1.dp, GlassStroke, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun AddExcludedFolderDialog(
    onDismiss: () -> Unit,
    onAdd: (String, (Boolean) -> Unit) -> Unit
) {
    var path by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Исключить папку") },
        text = {
            Column {
                Text(
                    "Укажите путь относительно памяти телефона. Фото из этой папки и вложенных папок не будут попадать в очередь.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    placeholder = { Text("DCIM/Camera") },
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
                    onAdd(path) { ok ->
                        busy = false
                        if (ok) onDismiss()
                    }
                },
                enabled = path.isNotBlank() && !busy,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") }
        }
    )
}
