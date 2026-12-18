package com.evil.photoalbum.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import com.evil.photoalbum.BuildConfig
import com.evil.photoalbum.ui.theme.GlassBar
import com.evil.photoalbum.ui.theme.GlassStroke
import com.evil.photoalbum.AppUiState
import com.evil.photoalbum.AppViewModel
import com.evil.photoalbum.ui.theme.CachyCyan
import com.evil.photoalbum.ui.theme.CachyInk
import com.evil.photoalbum.ui.theme.CachyTeal

@Composable
fun AppRoot(viewModel: AppViewModel) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message = message, withDismissAction = true)
        }
    }

    when {
        !state.loaded -> {
            GlassBackground {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        !state.onboardingDone || !state.hasAllFilesAccess -> {
            OnboardingScreen(state = state, viewModel = viewModel, snackbarHostState = snackbarHostState)
        }
        else -> {
            MainScaffold(state = state, viewModel = viewModel, snackbarHostState = snackbarHostState)
        }
    }

    if (state.availableUpdate != null) {
        UpdateDialog(state = state, viewModel = viewModel)
    }
}

@Composable
private fun OnboardingScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    snackbarHostState: SnackbarHostState
) {
    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refresh() }
    val firstRun = !state.onboardingDone

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(
                        brush = Brush.linearGradient(
                            listOf(CachyTeal.copy(alpha = 0.88f), CachyCyan.copy(alpha = 0.92f))
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .border(1.5.dp, GlassStroke, RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = CachyInk,
                    modifier = Modifier.size(52.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text("ФотоАльбом", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Разложите фото и скриншоты по альбомам. Каждый альбом появится в галерее как отдельная папка.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            PermissionCard(
                step = 1,
                title = "Доступ ко всем файлам",
                description = "Нужен, чтобы видеть все фото в галерее и переносить их в папки альбомов без лишних подтверждений.",
                granted = state.hasAllFilesAccess,
                grantedText = "Доступ получен",
                buttonText = "Открыть настройки доступа",
                onRequest = { viewModel.openAllFilesAccessSettings() }
            )
            Spacer(Modifier.height(12.dp))
            PermissionCard(
                step = 2,
                title = "Уведомления",
                description = "Сообщим, когда в галерее появится новый снимок или скриншот.",
                granted = state.notificationsGranted,
                grantedText = "Уведомления разрешены",
                buttonText = "Разрешить уведомления",
                onRequest = {
                    if (Build.VERSION.SDK_INT >= 33) {
                        notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.refresh()
                    }
                }
            )
            Spacer(Modifier.height(24.dp))

            if (firstRun && state.hasAllFilesAccess) {
                Text(
                    "С чего начать?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.completeOnboarding(includeExisting = true) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Разобрать существующие (${state.existingCount})", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { viewModel.completeOnboarding(includeExisting = false) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Только новые фото", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "«Существующие» — все фото, уже лежащие в галерее. «Только новые» — начнём с тех, что появятся после запуска; позже галерею можно пересканировать в настройках.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else if (firstRun) {
                Text(
                    "Выберите вариант разбора после предоставления доступа к файлам.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    "Доступ к файлам отозван. Вернитесь в настройки и разрешите «Доступ ко всем файлам», чтобы продолжить.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PermissionCard(
    step: Int,
    title: String,
    description: String,
    granted: Boolean,
    grantedText: String,
    buttonText: String,
    onRequest: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().border(1.dp, GlassStroke, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(
                            if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                            RoundedCornerShape(9.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (granted) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            step.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (granted) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            if (granted) {
                Text(grantedText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            } else {
                FilledTonalButton(onClick = onRequest, shape = RoundedCornerShape(12.dp)) {
                    Text(buttonText)
                }
            }
        }
    }
}

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

@Composable
private fun MainScaffold(
    state: AppUiState,
    viewModel: AppViewModel,
    snackbarHostState: SnackbarHostState
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val tabs = listOf(
        BottomTab("queue", "Разобрать", Icons.Rounded.PhotoLibrary),
        BottomTab("albums", "Альбомы", Icons.Rounded.Folder),
        BottomTab("settings", "Настройки", Icons.Rounded.Settings)
    )
    val showBottomBar = currentRoute == "queue" || currentRoute == "albums" || currentRoute == "settings"

    val openQueueRequests by viewModel.openQueueRequests.collectAsStateWithLifecycle()
    LaunchedEffect(openQueueRequests) {
        if (openQueueRequests > 0) {
            navController.navigate("queue") {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp)
                            .padding(top = 4.dp, bottom = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = GlassBar,
                            border = BorderStroke(1.dp, GlassStroke),
                            tonalElevation = 0.dp,
                            shadowElevation = 10.dp
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0)
                            ) {
                                tabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentRoute == tab.route,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "queue",
            modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable("queue") {
                QueueScreen(state = state, viewModel = viewModel)
            }
            composable("albums") {
                AlbumsScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenAlbum = { id -> navController.navigate("album/$id") },
                    onOpenGalleryAlbum = { path ->
                        navController.navigate("gallery/${Uri.encode(path)}")
                    }
                )
            }
            composable("settings") {
                SettingsScreen(state = state, viewModel = viewModel)
            }
            composable(
                route = "album/{albumId}",
                arguments = listOf(navArgument("albumId") { type = NavType.LongType })
            ) { entry ->
                val albumId = entry.arguments?.getLong("albumId") ?: -1L
                AlbumDetailScreen(
                    albumId = albumId,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = "gallery/{path}",
                arguments = listOf(navArgument("path") { type = NavType.StringType })
            ) { entry ->
                val rawPath = entry.arguments?.getString("path").orEmpty()
                GalleryAlbumScreen(
                    relativePath = Uri.decode(rawPath),
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
        }
    }
}

@Composable
private fun UpdateDialog(state: AppUiState, viewModel: AppViewModel) {
    val update = state.availableUpdate ?: return
    AlertDialog(
        onDismissRequest = { if (!state.updateDownloading) viewModel.dismissUpdateDialog() },
        title = { Text("Доступно обновление ${update.versionName}") },
        text = {
            Column {
                Text(
                    "Установлена версия ${BuildConfig.VERSION_NAME}. Новый APK: ${com.evil.photoalbum.util.formatSize(update.apkSize)}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (update.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Что нового:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Column(
                        modifier = Modifier
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            update.notes.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (state.updateDownloading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.updateProgress ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Скачивание… ${(((state.updateProgress ?: 0f) * 100f).toInt()).coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.downloadAndInstallUpdate() },
                enabled = !state.updateDownloading && !state.updateChecking,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (state.updateDownloading) "Скачиваю…" else "Скачать и установить")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { viewModel.dismissUpdateDialog() },
                enabled = !state.updateDownloading
            ) { Text("Позже") }
        }
    )
}
