package com.mexxz.tiktokdownloader.ui.components

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.mexxz.tiktokdownloader.BuildConfig
import com.mexxz.tiktokdownloader.core.AppSettings
import com.mexxz.tiktokdownloader.core.CrashReport
import com.mexxz.tiktokdownloader.core.CrashReporter
import com.mexxz.tiktokdownloader.core.DownloadContainer
import com.mexxz.tiktokdownloader.core.FileNameTemplate
import com.mexxz.tiktokdownloader.core.MediaStorageHelper
import com.mexxz.tiktokdownloader.core.QueryResult
import com.mexxz.tiktokdownloader.core.ThemeMode
import com.mexxz.tiktokdownloader.core.VideoDownloadDetails
import com.mexxz.tiktokdownloader.core.VideoDownloadOption
import com.mexxz.tiktokdownloader.core.VideoItem
import com.mexxz.tiktokdownloader.core.VideoQualityPreference
import com.mexxz.tiktokdownloader.core.formatBytes
import com.mexxz.tiktokdownloader.ui.ForceUpdateState
import com.mexxz.tiktokdownloader.ui.theme.LocalIsLiquidGlass
import com.mexxz.tiktokdownloader.ui.theme.glassCardBorder
import com.mexxz.tiktokdownloader.ui.theme.glassCardColor
import com.mexxz.tiktokdownloader.ui.theme.liquidGlassPanel
import kotlin.math.roundToInt

@Composable
fun WatermarkBadge(modifier: Modifier = Modifier) {
    val isGlass = LocalIsLiquidGlass.current
    val pillShape = RoundedCornerShape(50)
    Surface(
        modifier = modifier.then(
            if (isGlass) Modifier.liquidGlassPanel(shape = pillShape, tintAlpha = 0.16f) else Modifier
        ),
        shape = pillShape,
        color = if (isGlass) Color(0x3310223E) else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        border = if (isGlass) {
            glassCardBorder(BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = "MADE BY MEXXZ",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Heart Sticker",
                tint = Color(0xFFFF2E54),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
fun SingleDownloadDialog(
    details: VideoDownloadDetails,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onConfirm: (
        video: VideoItem,
        option: VideoDownloadOption,
        fileName: String,
        subtitles: Boolean,
        metadata: Boolean
    ) -> Unit
) {
    val video = details.video
    val options = details.options
    var selectedContainer by remember { mutableStateOf<DownloadContainer?>(null) }
    val filteredOptions = remember(selectedContainer, options) {
        val list = when (selectedContainer) {
            null -> {
                options
                    .filter { !it.container.isAudioOnly }
                    .sortedWith(
                        compareByDescending<VideoDownloadOption> { it.height }
                            .thenByDescending { it.fps }
                    )
            }
            else -> options.filter { it.container == selectedContainer }
        }
        list.ifEmpty { options }
    }
    var selectedOption by remember(filteredOptions) {
        mutableStateOf(filteredOptions.first())
    }
    var fileNameStem by remember(video.id) {
        mutableStateOf(
            FileNameTemplate.apply(
                template = settings.fileNameTemplate,
                video = video,
                extension = selectedOption.container.extension
            ).substringBeforeLast('.')
        )
    }
    var downloadSubs by remember { mutableStateOf(settings.shouldDownloadSubtitles) }
    var injectMeta by remember { mutableStateOf(settings.shouldInjectMetadata) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dlgShape = RoundedCornerShape(24.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .liquidGlassPanel(shape = dlgShape, tintAlpha = 0.15f),
            shape = dlgShape,
            color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.16f),
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
            tonalElevation = if (LocalIsLiquidGlass.current) 0.dp else 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Download Setup",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                // Video preview card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 104.dp, height = 60.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.background)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${video.author} • ${video.formattedDuration}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Container chips
                val availableContainers = remember(options) {
                    options.map { it.container }.distinct()
                }
                Text(
                    text = "Format",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedContainer == null,
                        onClick = { selectedContainer = null },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("All Video (HD / SD)") }
                    )
                    availableContainers.forEach { container ->
                        FilterChip(
                            selected = selectedContainer == container,
                            onClick = { selectedContainer = container },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (container.isAudioOnly) {
                                        Icons.Rounded.AudioFile
                                    } else {
                                        Icons.Rounded.Movie
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(container.label) }
                        )
                    }
                }

                // Stream / Quality picker
                Text(
                    text = "Quality",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    filteredOptions.forEachIndexed { idx, opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedOption = opt }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedOption.id == opt.id,
                                onClick = { selectedOption = opt }
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = opt.displayLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < filteredOptions.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                }

                OutlinedTextField(
                    value = fileNameStem,
                    onValueChange = { fileNameStem = it },
                    label = { Text("Output file name") },
                    suffix = {
                        Text(
                            if (selectedOption.photoUrls.isNotEmpty()) "_XX.jpg"
                            else ".${selectedOption.container.extension}"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (details.subtitles.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Download captions", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${details.subtitles.size} track(s) available",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = downloadSubs, onCheckedChange = { downloadSubs = it })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Attach media tags", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = injectMeta, onCheckedChange = { injectMeta = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onConfirm(video, selectedOption, fileNameStem, downloadSubs, injectMeta)
                        },
                        modifier = Modifier.weight(1.4f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download")
                    }
                }
            }
        }
    }
}

@Composable
fun MultipleDownloadDialog(
    result: QueryResult,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onConfirm: (
        videos: List<VideoItem>,
        container: DownloadContainer,
        qualityPref: VideoQualityPreference,
        subtitles: Boolean
    ) -> Unit
) {
    val selectedIds = remember(result) {
        mutableStateListOf<String>().apply { addAll(result.videos.map { it.id }) }
    }
    var selectedContainer by remember { mutableStateOf(settings.lastContainer) }
    var selectedQuality by remember { mutableStateOf(settings.lastQualityPreference) }
    var downloadSubs by remember { mutableStateOf(settings.shouldDownloadSubtitles) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val multiShape = RoundedCornerShape(24.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp)
                .liquidGlassPanel(shape = multiShape, tintAlpha = 0.15f),
            shape = multiShape,
            color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.16f),
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
            tonalElevation = if (LocalIsLiquidGlass.current) 0.dp else 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${result.kind.label} • ${result.videos.size} clips",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = result.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedIds.size} of ${result.videos.size} selected",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(onClick = {
                        if (selectedIds.size == result.videos.size) {
                            selectedIds.clear()
                        } else {
                            selectedIds.clear()
                            selectedIds.addAll(result.videos.map { it.id })
                        }
                    }) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedIds.size == result.videos.size) "Clear all" else "Select all")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 280.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    items(result.videos, key = { it.id }) { video ->
                        val isChecked = selectedIds.contains(video.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isChecked) selectedIds.remove(video.id) else selectedIds.add(video.id)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        if (!selectedIds.contains(video.id)) selectedIds.add(video.id)
                                    } else {
                                        selectedIds.remove(video.id)
                                    }
                                }
                            )
                            AsyncImage(
                                model = video.thumbnailUrl,
                                contentDescription = video.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 68.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${video.author} • ${video.formattedDuration}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                }

                Text(
                    "Preferred Format",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DownloadContainer.entries.forEach { c ->
                        FilterChip(
                            selected = selectedContainer == c,
                            onClick = { selectedContainer = c },
                            label = { Text(c.label) }
                        )
                    }
                }

                if (!selectedContainer.isAudioOnly) {
                    Text(
                        "Max Quality",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoQualityPreference.entries.forEach { q ->
                            FilterChip(
                                selected = selectedQuality == q,
                                onClick = { selectedQuality = q },
                                label = { Text(q.label) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Download captions when available", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = downloadSubs, onCheckedChange = { downloadSubs = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val chosen = result.videos.filter { selectedIds.contains(it.id) }
                            onConfirm(chosen, selectedContainer, selectedQuality, downloadSubs)
                        },
                        modifier = Modifier.weight(1.5f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download (${selectedIds.size})")
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onParallelChange: (Int) -> Unit,
    onTemplateChange: (String) -> Unit,
    onSkipExistingChange: (Boolean) -> Unit,
    onSubtitlesChange: (Boolean) -> Unit,
    onMetadataChange: (Boolean) -> Unit,
    onOpenAuth: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onReportBug: () -> Unit
) {
    var templateDraft by remember(settings.fileNameTemplate) {
        mutableStateOf(settings.fileNameTemplate)
    }
    var sliderValue by remember(settings.parallelLimit) {
        mutableFloatStateOf(settings.parallelLimit.toFloat())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val settingsShape = RoundedCornerShape(26.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 690.dp)
                .liquidGlassPanel(shape = settingsShape, tintAlpha = 0.16f),
            shape = settingsShape,
            color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.16f),
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline)),
            tonalElevation = if (LocalIsLiquidGlass.current) 0.dp else 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        WatermarkBadge()
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Text("Theme", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Column {
                    Text(
                        "Parallel downloads: ${sliderValue.roundToInt()}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = sliderValue,
                        onValueChange = { sliderValue = it },
                        onValueChangeFinished = { onParallelChange(sliderValue.roundToInt()) },
                        valueRange = 1f..5f,
                        steps = 3
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = templateDraft,
                        onValueChange = {
                            templateDraft = it
                            onTemplateChange(it)
                        },
                        label = { Text("File name template") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("\$title", "\$author", "\$id", "\$uploadDate", "\$numc").forEach { token ->
                            FilterChip(
                                selected = templateDraft.contains(token),
                                onClick = {
                                    templateDraft = if (templateDraft.isBlank()) token else "$templateDraft - $token"
                                    onTemplateChange(templateDraft)
                                },
                                label = { Text(token, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Skip existing files", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.shouldSkipExistingFiles, onCheckedChange = onSkipExistingChange)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-download captions", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.shouldDownloadSubtitles, onCheckedChange = onSubtitlesChange)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Attach metadata tags", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.shouldInjectMetadata, onCheckedChange = onMetadataChange)
                }

                OutlinedButton(
                    onClick = onOpenAuth,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (settings.authCookies.isNotBlank()) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.Info
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (settings.authCookies.isNotBlank()) "TikTok Auth (Connected)"
                        else "TikTok Sign-In / Cookies"
                    )
                }

                OutlinedButton(
                    onClick = onCheckForUpdates,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Check for Updates (v${BuildConfig.VERSION_NAME})")
                }

                OutlinedButton(
                    onClick = onReportBug,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Report a Bug")
                }

                Text(
                    text = "16-Thread Fast Engine • Output: 0/Download/${MediaStorageHelper.SUBFOLDER} • Report a Bug attaches device specs (${CrashReporter.DEVELOPER_EMAIL}) with blank email body.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuthSetupDialog(
    currentCookies: String,
    onDismiss: () -> Unit,
    onSaveCookies: (String) -> Unit
) {
    var capturedCookies by remember { mutableStateOf(currentCookies) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val authShape = RoundedCornerShape(24.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .liquidGlassPanel(shape = authShape, tintAlpha = 0.15f),
            shape = authShape,
            color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.16f),
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TikTok Authentication", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Sign in only if you need age-restricted or private-session TikTok downloads.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        val cookie = CookieManager.getInstance()
                                            .getCookie("https://www.tiktok.com")
                                        if (!cookie.isNullOrBlank()) {
                                            capturedCookies = cookie
                                        }
                                    }
                                }
                                loadUrl("https://www.tiktok.com/login")
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            CookieManager.getInstance().removeAllCookies(null)
                            onSaveCookies("")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Log Out")
                    }
                    Button(
                        onClick = {
                            val latest = CookieManager.getInstance()
                                .getCookie("https://www.tiktok.com")
                                ?: capturedCookies
                            onSaveCookies(latest)
                        },
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Text("Save Session")
                    }
                }
            }
        }
    }
}

@Composable
fun ForceUpdateDialog(
    state: ForceUpdateState,
    onUpdateNow: () -> Unit,
    onExitApp: () -> Unit
) {
    val info = state.updateInfo ?: return

    Dialog(
        onDismissRequest = { /* Mandatory update: cannot be dismissed */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        val updShape = RoundedCornerShape(24.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 620.dp)
                .liquidGlassPanel(shape = updShape, tintAlpha = 0.15f),
            shape = updShape,
            color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.16f),
            tonalElevation = if (LocalIsLiquidGlass.current) 0.dp else 8.dp,
            border = glassCardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)))
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Required",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} → v${info.latestVersion}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = "A newer release (${info.apkName}) is available on GitHub. Update now to continue using TikTokDownloader.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (info.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = info.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (info.apkSizeBytes > 0L) {
                    Text(
                        text = "Package size: ${formatBytes(info.apkSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.isDownloading || state.downloadedApk != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text(
                            text = "${(state.progress * 100).toInt()}% • ${state.bytesStatus}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (state.needsInstallPermission) {
                    Text(
                        text = "Allow \"Install unknown apps\" for TikTokDownloader in Settings, then tap Install Update.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF59E0B)
                    )
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFEF4444)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExitApp,
                        enabled = !state.isDownloading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Exit App")
                    }

                    Button(
                        onClick = onUpdateNow,
                        enabled = !state.isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                state.isDownloading -> "Downloading..."
                                state.needsInstallPermission -> "Install Update"
                                state.downloadedApk != null -> "Install Now"
                                else -> "Update Now"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CrashReportDialog(
    report: CrashReport,
    onSendEmail: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var copiedNotice by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val cardShape = RoundedCornerShape(26.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .liquidGlassPanel(shape = cardShape, tintAlpha = 0.18f),
            shape = cardShape,
            color = glassCardColor(MaterialTheme.colorScheme.surface, alpha = 0.18f),
            border = glassCardBorder(BorderStroke(1.5.dp, Color(0xFFEF4444).copy(alpha = 0.85f))),
            tonalElevation = if (LocalIsLiquidGlass.current) 0.dp else 10.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Crash Detected",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = report.exactTimeFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = "An unexpected crash was recorded (${report.exceptionSummary}). Send the exact crash log & device details to ${CrashReporter.DEVELOPER_EMAIL} so this bug can be fixed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 210.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = report.fullLogText.take(6_000),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (copiedNotice) {
                    Text(
                        text = "Crash log copied to clipboard.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Dismiss")
                    }
                    OutlinedButton(
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("TikTokDownloader Crash Log", report.fullLogText))
                            copiedNotice = true
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = onSendEmail,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send Log", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
