package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ConversionJobEntity
import com.example.data.model.ConversionResult
import com.example.data.model.DocumentFormat
import com.example.data.model.DocumentFormatters
import com.example.data.model.ExportPageSize
import com.example.data.model.ExportTypography
import com.example.ui.components.FormatStamp
import com.example.ui.components.SectionOverline
import com.example.ui.viewmodel.ConversionUiStatus
import com.example.ui.viewmodel.ConverterUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvertScreen(
    state: ConverterUiState,
    onSelectDocument: (Long) -> Unit,
    onSelectTargetFormat: (DocumentFormat) -> Unit,
    onSelectPageSize: (ExportPageSize) -> Unit,
    onSelectTypography: (ExportTypography) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onIncludeHeaderChange: (Boolean) -> Unit,
    onIncludePageNumbersChange: (Boolean) -> Unit,
    onSaveToLibraryChange: (Boolean) -> Unit,
    onConvertNow: () -> Unit,
    onImportFiles: () -> Unit,
    onOpenDocumentId: (Long) -> Unit,
    onSaveCopy: (fileName: String, mimeType: String, sourcePath: String) -> Unit,
    onShareResult: (ConversionResult) -> Unit,
    onShareJob: (ConversionJobEntity) -> Unit,
    onDeleteJob: (Long) -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.convert_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.convert_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (state.documents.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(64.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.SwapHoriz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.convert_no_docs_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.convert_no_docs_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onImportFiles,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("convert_empty_import_button"),
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_import_files))
                    }
                }
            }
            return@Column
        }

        val selected = state.selectedDocument ?: state.documents.first()
        val opts = state.options

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SectionOverline(stringResource(R.string.convert_source_label))
                        Spacer(modifier = Modifier.height(8.dp))
                        Box {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { pickerOpen = true }
                                    .testTag("convert_source_picker"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FormatStamp(format = selected.docFormat, compact = true)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selected.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${selected.wordCount} words · ${DocumentFormatters.formatBytes(selected.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Choose document")
                                }
                            }
                            DropdownMenu(
                                expanded = pickerOpen,
                                onDismissRequest = { pickerOpen = false },
                            ) {
                                state.documents.forEach { doc ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                FormatStamp(format = doc.docFormat, compact = true)
                                                Text(doc.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        },
                                        onClick = {
                                            pickerOpen = false
                                            onSelectDocument(doc.id)
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FormatStamp(format = selected.docFormat)
                            Spacer(modifier = Modifier.width(14.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "to",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            FormatStamp(format = opts.targetFormat)
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        SectionOverline(stringResource(R.string.convert_target_label))
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DocumentFormat.exportTargets.forEach { target ->
                                val isSelected = opts.targetFormat == target
                                val isSameAsSource = selected.docFormat == target
                                FilterChip(
                                    selected = isSelected,
                                    enabled = !isSameAsSource || DocumentFormat.exportTargets.size == 1,
                                    onClick = { onSelectTargetFormat(target) },
                                    label = {
                                        Text(
                                            text = "${target.shortBadge} (.${target.extension})",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("convert_target_${target.extension}"),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SectionOverline(stringResource(R.string.convert_options_label))

                        if (opts.targetFormat == DocumentFormat.PDF) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.convert_page_size), style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExportPageSize.entries.forEach { size ->
                                        FilterChip(
                                            selected = opts.pageSize == size,
                                            onClick = { onSelectPageSize(size) },
                                            label = { Text(size.label) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        )
                                    }
                                }
                            }
                            Column {
                                Text(stringResource(R.string.convert_typography), style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExportTypography.entries.forEach { typo ->
                                        FilterChip(
                                            selected = opts.typography == typo,
                                            onClick = { onSelectTypography(typo) },
                                            label = { Text(typo.label) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        )
                                    }
                                }
                            }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Text scale", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${(opts.fontScale * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = opts.fontScale,
                                    onValueChange = onFontScaleChange,
                                    valueRange = 0.85f..1.3f,
                                )
                            }
                            OptionToggleRow(
                                label = stringResource(R.string.convert_include_numbers),
                                checked = opts.includePageNumbers,
                                onCheckedChange = onIncludePageNumbersChange,
                            )
                        }

                        if (opts.targetFormat != DocumentFormat.CSV) {
                            OptionToggleRow(
                                label = stringResource(R.string.convert_include_header),
                                checked = opts.includeHeader,
                                onCheckedChange = onIncludeHeaderChange,
                            )
                        }

                        OptionToggleRow(
                            label = stringResource(R.string.convert_save_library),
                            checked = opts.saveToLibrary,
                            onCheckedChange = onSaveToLibraryChange,
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = onConvertNow,
                    enabled = state.status !is ConversionUiStatus.Converting,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("convert_now_button"),
                ) {
                    if (state.status is ConversionUiStatus.Converting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Converting on device…")
                    } else {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Convert to ${opts.targetFormat.shortBadge}")
                    }
                }
            }

            item {
                AnimatedVisibility(visible = state.status is ConversionUiStatus.Completed || state.status is ConversionUiStatus.Failed) {
                    when (val status = state.status) {
                        is ConversionUiStatus.Completed -> {
                            val res = status.result
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            stringResource(R.string.convert_complete_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${res.fileName} · ${DocumentFormatters.formatBytes(res.sizeBytes)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (res.savedDocumentId != null) {
                                            Button(
                                                onClick = { onOpenDocumentId(res.savedDocumentId) },
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Open")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onSaveCopy(res.fileName, res.targetFormat.mimeType, res.outputPath)
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Save")
                                        }
                                        OutlinedButton(onClick = { onShareResult(res) }) {
                                            Icon(Icons.Outlined.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                        is ConversionUiStatus.Failed -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = status.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(onClick = onDismissStatus) { Text("Dismiss") }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            if (state.recentJobs.isNotEmpty()) {
                item {
                    SectionOverline(
                        stringResource(R.string.convert_history_title),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(items = state.recentJobs, key = { it.id }) { job ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                job.savedDocumentId?.let(onOpenDocumentId)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FormatStamp(format = DocumentFormat.fromStorage(job.sourceFormat), compact = true)
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "to",
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FormatStamp(format = DocumentFormat.fromStorage(job.targetFormat), compact = true)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = job.sourceTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${DocumentFormatters.formatBytes(job.outputSizeBytes)} · ${DocumentFormatters.formatRelativeShort(job.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onShareJob(job) }) {
                                Icon(Icons.Outlined.Share, contentDescription = "Share converted file")
                            }
                            IconButton(onClick = { onDeleteJob(job.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove history entry")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun OptionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
