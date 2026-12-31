package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.DocumentFormat
import com.example.data.model.ExportPageSize
import com.example.data.model.ExportTypography
import com.example.ui.components.FormatStamp
import com.example.ui.components.SectionOverline
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    preferences: UserPreferences,
    onImportFiles: () -> Unit,
    onScanWithCamera: () -> Unit,
    onScanFromGallery: () -> Unit,
    onNewDocument: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectPageSize: (ExportPageSize) -> Unit,
    onSelectTypography: (ExportTypography) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.tools_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.tools_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionOverline(stringResource(R.string.tools_quick_actions))
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column {
                        ToolActionRow(
                            icon = Icons.Outlined.FolderOpen,
                            title = stringResource(R.string.action_import_files),
                            subtitle = "PDF, DOCX, PPTX, XLSX, TXT, MD, CSV, HTML, RTF, ODT, EPUB",
                            onClick = onImportFiles,
                            testTag = "tools_import_row",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ToolActionRow(
                            icon = Icons.Outlined.CameraAlt,
                            title = stringResource(R.string.tools_scan_camera),
                            subtitle = "Photograph a page and extract searchable text offline",
                            onClick = onScanWithCamera,
                            testTag = "tools_camera_row",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ToolActionRow(
                            icon = Icons.Outlined.AddPhotoAlternate,
                            title = stringResource(R.string.tools_scan_gallery),
                            subtitle = "Run on-device OCR on any saved document photo",
                            onClick = onScanFromGallery,
                            testTag = "tools_gallery_ocr_row",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ToolActionRow(
                            icon = Icons.Outlined.EditNote,
                            title = stringResource(R.string.action_new_document),
                            subtitle = "Start a rich-text note, Markdown draft, or CSV table",
                            onClick = onNewDocument,
                            testTag = "tools_new_doc_row",
                        )
                    }
                }
            }

            item {
                SectionOverline(stringResource(R.string.tools_preferences))
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column {
                            Text("Theme", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    ThemeMode.SYSTEM to R.string.theme_system,
                                    ThemeMode.LIGHT to R.string.theme_light,
                                    ThemeMode.DARK to R.string.theme_dark,
                                ).forEach { (mode, labelRes) ->
                                    FilterChip(
                                        selected = preferences.themeMode == mode,
                                        onClick = { onSelectTheme(mode) },
                                        label = { Text(stringResource(labelRes)) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("theme_chip_${mode.name.lowercase()}"),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column {
                            Text("Default export page size", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExportPageSize.entries.forEach { size ->
                                    FilterChip(
                                        selected = preferences.defaultPageSize == size,
                                        onClick = { onSelectPageSize(size) },
                                        label = { Text(size.label) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column {
                            Text("Default export typography", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExportTypography.entries.forEach { typo ->
                                    FilterChip(
                                        selected = preferences.defaultTypography == typo,
                                        onClick = { onSelectTypography(typo) },
                                        label = { Text(typo.label) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionOverline(stringResource(R.string.tools_supported_formats))
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Read, search & extract text from",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DocumentFormat.entries.forEach { format ->
                                FormatStamp(format = format, compact = true)
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Export directly to",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DocumentFormat.exportTargets.forEach { format ->
                                FormatStamp(format = format, compact = true)
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.tools_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ToolActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.size(40.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
