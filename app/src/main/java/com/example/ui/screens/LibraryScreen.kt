package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentFormatters
import com.example.data.model.LibraryFilter
import com.example.data.model.OperationState
import com.example.data.model.SortOrder
import com.example.ui.components.ActionChipButton
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DocumentListCard
import com.example.ui.components.EditorialFilterRow
import com.example.ui.components.RenameDialog
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    selectedDocumentId: Long? = null,
    onSelectFilter: (LibraryFilter) -> Unit,
    onSelectSort: (SortOrder) -> Unit,
    onImportFiles: () -> Unit,
    onScanPage: () -> Unit,
    onNewDocument: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onConvertDocument: (DocumentEntity) -> Unit,
    onTogglePin: (DocumentEntity) -> Unit,
    onRenameDocument: (DocumentEntity, String) -> Unit,
    onShareDocument: (DocumentEntity) -> Unit,
    onDeleteDocument: (DocumentEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    var docToRename by remember { mutableStateOf<DocumentEntity?>(null) }
    var docToDelete by remember { mutableStateOf<DocumentEntity?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    val subtitle = when (state.totalCount) {
                        0 -> stringResource(R.string.library_subtitle_empty)
                        1 -> "${stringResource(R.string.library_subtitle_one, 1)} · ${DocumentFormatters.formatBytes(state.totalStorageBytes)}"
                        else -> "${stringResource(R.string.library_subtitle_many, state.totalCount)} · ${DocumentFormatters.formatBytes(state.totalStorageBytes)}"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("library_search_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.nav_search),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Box {
                    IconButton(
                        onClick = { sortMenuOpen = true },
                        modifier = Modifier.testTag("library_sort_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sort,
                            contentDescription = stringResource(R.string.action_sort),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label) },
                                trailingIcon = {
                                    if (order == state.sortOrder) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    sortMenuOpen = false
                                    onSelectSort(order)
                                },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.operationState is OperationState.Processing,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val processing = state.operationState as? OperationState.Processing
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (processing != null) {
                        Text(
                            text = processing.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (state.totalCount == 0) {
                EmptyLibraryContent(
                    onImportFiles = onImportFiles,
                    onScanPage = onScanPage,
                    onNewDocument = onNewDocument,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChipButton(
                        label = stringResource(R.string.action_import_files),
                        icon = Icons.Outlined.FolderOpen,
                        onClick = onImportFiles,
                        emphasized = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_import_button"),
                    )
                    ActionChipButton(
                        label = "Scan",
                        icon = Icons.Outlined.DocumentScanner,
                        onClick = onScanPage,
                        modifier = Modifier.testTag("quick_scan_button"),
                    )
                    ActionChipButton(
                        label = "New",
                        icon = Icons.Outlined.EditNote,
                        onClick = onNewDocument,
                        modifier = Modifier.testTag("quick_new_button"),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                EditorialFilterRow(
                    activeFilter = state.activeFilter,
                    onSelect = onSelectFilter,
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (state.filteredDocuments.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No ${state.activeFilter.label} documents yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Import a matching file or switch back to All.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedButton(onClick = { onSelectFilter(LibraryFilter.ALL) }) {
                                Text("Show all documents")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = state.filteredDocuments,
                            key = { it.id },
                        ) { doc ->
                            DocumentListCard(
                                document = doc,
                                isSelected = doc.id == selectedDocumentId,
                                onOpen = { onOpenDocument(doc) },
                                onConvert = { onConvertDocument(doc) },
                                onTogglePin = { onTogglePin(doc) },
                                onRename = { docToRename = doc },
                                onShare = { onShareDocument(doc) },
                                onDelete = { docToDelete = doc },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }

        if (state.totalCount > 0) {
            ExtendedFloatingActionButton(
                onClick = onImportFiles,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Import") },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("library_import_fab"),
            )
        }
    }

    docToRename?.let { target ->
        RenameDialog(
            currentTitle = target.title,
            onDismiss = { docToRename = null },
            onConfirm = { newTitle ->
                onRenameDocument(target, newTitle)
                docToRename = null
            },
        )
    }

    docToDelete?.let { target ->
        DeleteConfirmDialog(
            title = target.title,
            onDismiss = { docToDelete = null },
            onConfirm = {
                onDeleteDocument(target)
                docToDelete = null
            },
        )
    }
}

@Composable
private fun EmptyLibraryContent(
    onImportFiles: () -> Unit,
    onScanPage: () -> Unit,
    onNewDocument: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_library_1798651119517)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(MaterialTheme.shapes.large),
                ) {
                    AsyncImage(
                        model = R.drawable.img_empty_library_1798651119517,
                        contentDescription = stringResource(R.string.cd_empty_illustration),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = stringResource(R.string.empty_library_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.empty_library_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onImportFiles,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("empty_import_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_import_files))
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onScanPage,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("empty_scan_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_scan_page), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onNewDocument,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("empty_new_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Note", maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "PDF · DOCX · TXT · MD · CSV · HTML · RTF · ODT · EPUB · OCR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
