package com.mexxz.tiktokdownloader.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mexxz.tiktokdownloader.R
import com.mexxz.tiktokdownloader.core.AppSettings
import com.mexxz.tiktokdownloader.core.DownloadContainer
import com.mexxz.tiktokdownloader.core.DownloadStatus
import com.mexxz.tiktokdownloader.core.DownloadTask
import com.mexxz.tiktokdownloader.core.HistoryItem
import com.mexxz.tiktokdownloader.core.MediaStorageHelper
import com.mexxz.tiktokdownloader.core.ThemeMode
import com.mexxz.tiktokdownloader.core.VideoDownloadOption
import com.mexxz.tiktokdownloader.core.VideoItem
import com.mexxz.tiktokdownloader.core.VideoQualityPreference
import com.mexxz.tiktokdownloader.core.formatBytes
import com.mexxz.tiktokdownloader.ui.components.AuthSetupDialog
import com.mexxz.tiktokdownloader.ui.components.CrashReportDialog
import com.mexxz.tiktokdownloader.ui.components.ForceUpdateDialog
import com.mexxz.tiktokdownloader.ui.components.MultipleDownloadDialog
import com.mexxz.tiktokdownloader.ui.components.SettingsDialog
import com.mexxz.tiktokdownloader.ui.components.SingleDownloadDialog
import com.mexxz.tiktokdownloader.ui.components.WatermarkBadge
import com.mexxz.tiktokdownloader.ui.player.BuiltInPlayerScreen
import com.mexxz.tiktokdownloader.ui.theme.CrimsonAccent
import com.mexxz.tiktokdownloader.ui.theme.ErrorRed
import com.mexxz.tiktokdownloader.ui.theme.LiquidGlassBackdrop
import com.mexxz.tiktokdownloader.ui.theme.LocalIsLiquidGlass
import com.mexxz.tiktokdownloader.ui.theme.SkyCyan
import com.mexxz.tiktokdownloader.ui.theme.SuccessGreen
import com.mexxz.tiktokdownloader.ui.theme.WarningSky
import com.mexxz.tiktokdownloader.ui.theme.glassCardBorder
import com.mexxz.tiktokdownloader.ui.theme.glassCardColor
import com.mexxz.tiktokdownloader.ui.theme.liquidGlassPanel
import kotlinx.coroutines.delay

@Composable
fun StaticBrandIcon(size: Dp = 46.dp) {
    Image(
        painter = painterResource(id = R.drawable.app_logo_badge),
        contentDescription = "TikTokDownloader Icon",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
    )
}

@Composable
fun MainScreen(
    uiState: MainUiState,
    settings: AppSettings,
    tasks: List<DownloadTask>,
    history: List<HistoryItem>,
    permissionHealth: PermissionHealth,
    onRequestNotificationPermission: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onDismissDialog: () -> Unit,
    onClearBanner: () -> Unit,
    onStartSingle: (
        VideoItem,
        VideoDownloadOption,
        String,
        Boolean,
        Boolean
    ) -> Unit,
    onStartMultiple: (
        List<VideoItem>,
        DownloadContainer,
        VideoQualityPreference,
        Boolean
    ) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    onOpenFile: (DownloadTask) -> Unit,
    onOpenExternally: (DownloadTask) -> Unit,
    onClosePlayer: () -> Unit,
    onShareFile: (DownloadTask) -> Unit,
    onPlayHistoryItem: (HistoryItem) -> Unit,
    onShareHistoryItem: (HistoryItem) -> Unit,
    onRedownloadHistoryItem: (HistoryItem) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onParallelChange: (Int) -> Unit,
    onTemplateChange: (String) -> Unit,
    onSkipExistingChange: (Boolean) -> Unit,
    onSubtitlesChange: (Boolean) -> Unit,
    onMetadataChange: (Boolean) -> Unit,
    onSaveAuthCookies: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onReportBug: () -> Unit,
    onSendCrashReport: () -> Unit,
    onDismissCrashReport: () -> Unit,
    onForceUpdateNow: () -> Unit,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf("queue") }

    var showOpeningSplash by rememberSaveable { mutableStateOf(true) }
    val logoScale = remember { Animatable(0.76f) }
    val logoAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (showOpeningSplash) {
            logoAlpha.animateTo(1f, animationSpec = tween(280, easing = FastOutSlowInEasing))
            logoScale.animateTo(1.04f, animationSpec = tween(260, easing = FastOutSlowInEasing))
            logoScale.animateTo(1f, animationSpec = tween(160, easing = FastOutSlowInEasing))
            delay(220L)
            showOpeningSplash = false
        }
    }

    val isLiquidGlass = LocalIsLiquidGlass.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isLiquidGlass) Modifier
                else Modifier.background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
            )
    ) {
        if (isLiquidGlass) {
            LiquidGlassBackdrop()
        }

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(
                    color = if (isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    tonalElevation = if (isLiquidGlass) 0.dp else 4.dp,
                    modifier = Modifier.liquidGlassPanel(shape = RectangleShape, tintAlpha = 0.14f, rimWidth = 0.8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .displayCutoutPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StaticBrandIcon(size = 46.dp)
                            Column {
                                Text(
                                    text = "TIKTOKDOWNLOADER",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.7.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "MADE BY MEXXZ",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.0.sp
                                        ),
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = CrimsonAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = {
                                    activeTab = if (activeTab == "history") "queue" else "history"
                                },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = if (activeTab == "history") {
                                        CrimsonAccent
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = "Download History",
                                    tint = if (activeTab == "history") Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = onOpenAuth,
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = "TikTok Auth",
                                    tint = if (settings.authCookies.isNotBlank()) {
                                        SuccessGreen
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = if (isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    tonalElevation = if (isLiquidGlass) 0.dp else 4.dp,
                    modifier = Modifier.liquidGlassPanel(shape = RectangleShape, tintAlpha = 0.14f, rimWidth = 0.8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        WatermarkBadge()
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(Modifier.height(2.dp))

                if (!permissionHealth.allGranted) {
                    PermissionSetupCard(
                        health = permissionHealth,
                        onNotificationsClick = onRequestNotificationPermission,
                        onStorageClick = onRequestStoragePermission,
                        onBatteryClick = onRequestBatteryUnrestricted
                    )
                }

                val queryShape = RoundedCornerShape(22.dp)
                Card(
                    shape = queryShape,
                    colors = CardDefaults.cardColors(
                        containerColor = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.14f)
                    ),
                    border = glassCardBorder(
                        BorderStroke(
                            1.2.dp,
                            Brush.linearGradient(
                                listOf(
                                    CrimsonAccent.copy(alpha = 0.65f),
                                    SkyCyan.copy(alpha = 0.55f)
                                )
                            )
                        )
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isLiquidGlass) 0.dp else 6.dp),
                    modifier = Modifier.liquidGlassPanel(shape = queryShape, tintAlpha = 0.14f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.query,
                            onValueChange = onQueryChange,
                            placeholder = {
                                Text(
                                    "Paste TikTok URL, vt.tiktok.com, or @username...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = SkyCyan
                                )
                            },
                            trailingIcon = {
                                if (uiState.query.isNotEmpty()) {
                                    IconButton(onClick = { onQueryChange("") }) {
                                        Icon(
                                            Icons.Rounded.Clear,
                                            contentDescription = "Clear",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            },
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitQuery() }),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = SkyCyan,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                    if (!clipText.isNullOrBlank()) {
                                        onQueryChange(clipText.trim())
                                    }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                            }

                            Button(
                                onClick = onSubmitQuery,
                                enabled = !uiState.isResolving,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonAccent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                if (uiState.isResolving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Fetching...", fontWeight = FontWeight.Bold, color = Color.White)
                                } else {
                                    Text("Fetch & Download", fontWeight = FontWeight.ExtraBold, color = Color.White)
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.errorMessage != null || uiState.statusBanner != null) {
                    val isError = uiState.errorMessage != null
                    val msg = uiState.errorMessage ?: uiState.statusBanner.orEmpty()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isError) ErrorRed.copy(alpha = 0.20f) else SuccessGreen.copy(alpha = 0.20f),
                        border = BorderStroke(
                            1.dp,
                            if (isError) ErrorRed.copy(alpha = 0.65f) else SuccessGreen.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearBanner, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    Icons.Rounded.Clear,
                                    contentDescription = "Dismiss",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabPillButton(
                        icon = Icons.Rounded.Download,
                        label = "Queue (${tasks.size})",
                        selected = activeTab == "queue",
                        onClick = { activeTab = "queue" },
                        modifier = Modifier.weight(1f)
                    )
                    TabPillButton(
                        icon = Icons.Rounded.History,
                        label = "History (${history.size})",
                        selected = activeTab == "history",
                        onClick = { activeTab = "history" },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (activeTab == "queue") {
                    if (tasks.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Active & Recent (${tasks.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (tasks.any {
                                    it.status == DownloadStatus.COMPLETED ||
                                        it.status == DownloadStatus.FAILED ||
                                        it.status == DownloadStatus.CANCELED
                                }
                            ) {
                                TextButton(onClick = onClearFinished) {
                                    Icon(
                                        Icons.Rounded.DeleteSweep,
                                        contentDescription = null,
                                        tint = SkyCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear finished", color = SkyCyan)
                                }
                            }
                        }
                    }

                    if (tasks.isEmpty()) {
                        EmptyDashboardCard(modifier = Modifier.weight(1f))
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(tasks, key = { it.id }) { task ->
                                DownloadTaskCard(
                                    task = task,
                                    onCancel = { onCancelTask(task.id) },
                                    onRetry = { onRetryTask(task.id) },
                                    onRemove = { onRemoveTask(task.id) },
                                    onOpen = { onOpenFile(task) },
                                    onShare = { onShareFile(task) }
                                )
                            }
                        }
                    }
                } else {
                    if (history.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Saved History (${history.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            TextButton(onClick = onClearHistory) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = CrimsonAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Clear history", color = CrimsonAccent)
                            }
                        }
                    }

                    if (history.isEmpty()) {
                        EmptyHistoryCard(modifier = Modifier.weight(1f))
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(history, key = { it.id }) { item ->
                                HistoryItemCard(
                                    item = item,
                                    onPlay = { onPlayHistoryItem(item) },
                                    onShare = { onShareHistoryItem(item) },
                                    onRedownload = { onRedownloadHistoryItem(item) },
                                    onDelete = { onDeleteHistoryItem(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        uiState.activePlayerTask?.let { playerTask ->
            BuiltInPlayerScreen(
                task = playerTask,
                onClose = onClosePlayer,
                onOpenExternally = onOpenExternally
            )
        }

        AnimatedVisibility(
            visible = showOpeningSplash,
            exit = fadeOut(animationSpec = tween(260))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value)
                ) {
                    StaticBrandIcon(size = 112.dp)
                    Text(
                        text = "TIKTOKDOWNLOADER",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    WatermarkBadge()
                }
            }
        }
    }

    when (val dialog = uiState.activeDialog) {
        is ActiveDialog.SingleSetup -> SingleDownloadDialog(
            details = dialog.details,
            settings = settings,
            onDismiss = onDismissDialog,
            onConfirm = onStartSingle
        )
        is ActiveDialog.MultipleSetup -> MultipleDownloadDialog(
            result = dialog.result,
            settings = settings,
            onDismiss = onDismissDialog,
            onConfirm = onStartMultiple
        )
        ActiveDialog.Settings -> SettingsDialog(
            settings = settings,
            onDismiss = onDismissDialog,
            onThemeChange = onThemeChange,
            onParallelChange = onParallelChange,
            onTemplateChange = onTemplateChange,
            onSkipExistingChange = onSkipExistingChange,
            onSubtitlesChange = onSubtitlesChange,
            onMetadataChange = onMetadataChange,
            onOpenAuth = onOpenAuth,
            onCheckForUpdates = onCheckForUpdates,
            onReportBug = onReportBug
        )
        ActiveDialog.AuthSetup -> AuthSetupDialog(
            currentCookies = settings.authCookies,
            onDismiss = onDismissDialog,
            onSaveCookies = onSaveAuthCookies
        )
        null -> Unit
    }

    if (uiState.forceUpdate.updateInfo != null) {
        ForceUpdateDialog(
            state = uiState.forceUpdate,
            onUpdateNow = onForceUpdateNow,
            onExitApp = onExitApp
        )
    } else if (uiState.pendingCrashReport != null) {
        CrashReportDialog(
            report = uiState.pendingCrashReport,
            onSendEmail = onSendCrashReport,
            onDismiss = onDismissCrashReport
        )
    }
}

@Composable
private fun PermissionSetupCard(
    health: PermissionHealth,
    onNotificationsClick: () -> Unit,
    onStorageClick: () -> Unit,
    onBatteryClick: () -> Unit
) {
    val permShape = RoundedCornerShape(18.dp)
    Surface(
        shape = permShape,
        color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.14f),
        border = glassCardBorder(BorderStroke(1.dp, SkyCyan.copy(alpha = 0.55f))),
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassPanel(shape = permShape, tintAlpha = 0.13f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Background & Storage Permissions",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = SkyCyan
            )
            Text(
                text = "Enable these so downloads run nonstop in the background, appear in your notification panel, and save to 0/Download/${MediaStorageHelper.SUBFOLDER}.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PermissionChip(
                    label = "Notifications",
                    granted = health.notificationsGranted,
                    icon = Icons.Rounded.NotificationsActive,
                    onClick = onNotificationsClick
                )
                PermissionChip(
                    label = "Storage",
                    granted = health.storageGranted,
                    icon = Icons.Rounded.Folder,
                    onClick = onStorageClick
                )
                PermissionChip(
                    label = "Unrestricted Battery",
                    granted = health.batteryUnrestricted,
                    icon = Icons.Rounded.BatteryChargingFull,
                    onClick = onBatteryClick
                )
            }
        }
    }
}

@Composable
private fun PermissionChip(
    label: String,
    granted: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (granted) SuccessGreen.copy(alpha = 0.22f) else CrimsonAccent.copy(alpha = 0.24f),
        border = BorderStroke(
            1.dp,
            if (granted) SuccessGreen.copy(alpha = 0.7f) else CrimsonAccent.copy(alpha = 0.75f)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) SuccessGreen else CrimsonAccent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (granted) "$label ✓" else "Allow $label",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EmptyDashboardCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val emptyShape = RoundedCornerShape(24.dp)
        Card(
            shape = emptyShape,
            colors = CardDefaults.cardColors(
                containerColor = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.14f)
            ),
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
            elevation = CardDefaults.cardElevation(defaultElevation = if (LocalIsLiquidGlass.current) 0.dp else 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassPanel(shape = emptyShape, tintAlpha = 0.13f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StaticBrandIcon(size = 86.dp)
                Text(
                    text = "Ready to Download & Play",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Paste a TikTok video link, vm/vt.tiktok.com short URL, photo post, or @username. Supports HD No-Watermark MP4, MP3 audio, TikTok Share sheet, and built-in MX-style playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoPill("HD No Watermark")
                    InfoPill("Built-in Player")
                    InfoPill("MP3 / MP4")
                    InfoPill("Android 13+")
                }
            }
        }
    }
}

@Composable
private fun InfoPill(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> SuccessGreen
        DownloadStatus.FAILED -> ErrorRed
        DownloadStatus.CANCELED -> WarningSky
        DownloadStatus.STARTED, DownloadStatus.MUXING -> SkyCyan
        DownloadStatus.ENQUEUED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val safeProgress = if (task.progress.isNaN()) 0f else task.progress.coerceIn(0f, 1f)

    val cardShape = RoundedCornerShape(20.dp)
    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.14f)
        ),
        border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (LocalIsLiquidGlass.current) 0.dp else 2.dp),
        modifier = Modifier
            .liquidGlassPanel(shape = cardShape, tintAlpha = 0.13f)
            .clickable(
                enabled = task.status == DownloadStatus.COMPLETED && task.outputUriString != null
            ) {
                onOpen()
            }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = task.video.thumbnailUrl,
                        contentDescription = task.video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = Color(0xCC0F172A),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = task.video.formattedDuration,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = task.video.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${task.container.extension.uppercase()} • ${task.qualityLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = task.errorMessage ?: task.statusDetail,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (task.status == DownloadStatus.STARTED ||
                task.status == DownloadStatus.MUXING ||
                task.status == DownloadStatus.ENQUEUED
            ) {
                LinearProgressIndicator(
                    progress = { safeProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (task.status) {
                        DownloadStatus.ENQUEUED,
                        DownloadStatus.STARTED,
                        DownloadStatus.MUXING -> {
                            IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Cancel, contentDescription = "Cancel", tint = ErrorRed, modifier = Modifier.size(20.dp))
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            if (task.outputUriString != null) {
                                IconButton(
                                    onClick = onOpen,
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = SuccessGreen.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = SuccessGreen, modifier = Modifier.size(22.dp))
                                }
                                IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = SkyCyan, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DownloadStatus.FAILED,
                        DownloadStatus.CANCELED -> {
                            IconButton(onClick = onRetry, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = SkyCyan, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPillButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabShape = RoundedCornerShape(14.dp)
    Surface(
        shape = tabShape,
        color = when {
            selected && LocalIsLiquidGlass.current -> CrimsonAccent.copy(alpha = 0.72f)
            selected -> CrimsonAccent
            else -> glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.12f)
        },
        border = if (selected) {
            BorderStroke(1.dp, Color.White.copy(alpha = if (LocalIsLiquidGlass.current) 0.65f else 0f))
        } else {
            glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline))
        },
        modifier = modifier
            .clip(tabShape)
            .then(if (!selected) Modifier.liquidGlassPanel(shape = tabShape, tintAlpha = 0.12f) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else SkyCyan,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyHistoryCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val histEmptyShape = RoundedCornerShape(24.dp)
        Card(
            shape = histEmptyShape,
            colors = CardDefaults.cardColors(
                containerColor = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.14f)
            ),
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
            elevation = CardDefaults.cardElevation(defaultElevation = if (LocalIsLiquidGlass.current) 0.dp else 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassPanel(shape = histEmptyShape, tintAlpha = 0.13f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = SkyCyan,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "No Download History Yet",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Every completed or failed download is saved here with its quality, size, timestamp, and playback link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: HistoryItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onRedownload: () -> Unit,
    onDelete: () -> Unit
) {
    val isCompleted = item.status == DownloadStatus.COMPLETED && !item.outputUriString.isNullOrBlank()
    val statusColor = if (item.status == DownloadStatus.COMPLETED) SuccessGreen else ErrorRed

    val histCardShape = RoundedCornerShape(20.dp)
    Card(
        shape = histCardShape,
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.14f)
        ),
        border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (LocalIsLiquidGlass.current) 0.dp else 2.dp),
        modifier = Modifier
            .liquidGlassPanel(shape = histCardShape, tintAlpha = 0.13f)
            .clickable(enabled = isCompleted) { onPlay() }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = item.video.thumbnailUrl,
                        contentDescription = item.video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = Color(0xCC0F172A),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = item.video.formattedDuration,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = item.video.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.video.author} • ${item.formattedDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${item.container.extension.uppercase()} • ${item.qualityLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SkyCyan,
                            maxLines = 1
                        )
                        if (item.totalBytes > 0L) {
                            Text(
                                text = "• ${formatBytes(item.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.errorMessage ?: item.statusDetail.ifBlank { item.fileName },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isCompleted) {
                        IconButton(
                            onClick = onPlay,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = SuccessGreen.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = SuccessGreen, modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", tint = SkyCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onRedownload, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Re-download", tint = SkyCyan, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete from history",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
