package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentFormat
import com.example.data.model.DocumentFormatters
import com.example.ui.components.CsvTableViewer
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.FormatStamp
import com.example.ui.components.MarkdownReaderView
import com.example.ui.components.PdfPageViewer
import com.example.ui.components.RenameDialog
import com.example.ui.components.SlidePageViewer
import com.example.ui.components.TagsDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.DetailViewMode
import com.example.ui.viewmodel.DocumentDetailUiState
import java.io.File

@Composable
fun DocumentDetailScreen(
    state: DocumentDetailUiState,
    initialSearchQuery: String = "",
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onSelectMode: (DetailViewMode) -> Unit,
    onDraftChange: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReplaceAll: (String, String) -> Unit,
    onSaveNow: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: (String) -> Unit,
    onUpdateTags: (String) -> Unit,
    onAdjustReadingScale: (Float) -> Unit,
    onRerunOcr: () -> Unit,
    onConvert: (Long) -> Unit,
    onQuickExport: (DocumentFormat, String) -> Unit,
    onShare: (DocumentEntity) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val doc = state.document
    var menuOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var tagsOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf(initialSearchQuery.isNotBlank()) }
    var findQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCount by remember { mutableIntStateOf(0) }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.isDeleted) {
        if (state.isDeleted) onBack()
    }

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (doc == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Document not found", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onBack) { Text("Return to Library") }
            }
        }
        return
    }

    val availableModes = remember(doc.docFormat) {
        when (doc.docFormat) {
            DocumentFormat.PDF, DocumentFormat.PPTX -> listOf(
                DetailViewMode.ORIGINAL to "Pages",
                DetailViewMode.READ to "Read",
                DetailViewMode.EDIT to "Edit",
            )
            DocumentFormat.CSV, DocumentFormat.XLSX -> listOf(
                DetailViewMode.ORIGINAL to "Table",
                DetailViewMode.EDIT to "Raw CSV",
            )
            DocumentFormat.IMAGE_OCR -> listOf(
                DetailViewMode.READ to "Text",
                DetailViewMode.SCAN_IMAGE to "Scan",
                DetailViewMode.EDIT to "Edit",
            )
            else -> listOf(
                DetailViewMode.READ to "Read",
                DetailViewMode.EDIT to "Edit",
                DetailViewMode.PREVIEW to "Preview",
            )
        }
    }

    var textFieldValue by remember(doc.id) {
        mutableStateOf(TextFieldValue(state.draftContent))
    }
    LaunchedEffect(state.draftContent) {
        if (state.draftContent != textFieldValue.text) {
            val safeCursor = textFieldValue.selection.end.coerceIn(0, state.draftContent.length)
            textFieldValue = TextFieldValue(
                text = state.draftContent,
                selection = TextRange(safeCursor),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = {
                            if (state.hasUnsavedChanges) onSaveNow()
                            onBack()
                        },
                        modifier = Modifier.testTag("detail_back_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FormatStamp(format = doc.docFormat, compact = true)
                        Text(
                            text = doc.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    val words = DocumentFormatters.countWords(state.draftContent)
                    val readMin = DocumentFormatters.readingTimeMinutes(words)
                    Text(
                        text = "${state.saveStatus} · $words words · ${readMin}m read",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = { findOpen = !findOpen },
                    modifier = Modifier.testTag("detail_find_button"),
                ) {
                    Icon(
                        Icons.Outlined.FindReplace,
                        contentDescription = "Find in document",
                        tint = if (findOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = { onConvert(doc.id) },
                    modifier = Modifier.testTag("detail_convert_button"),
                ) {
                    Icon(
                        Icons.Outlined.SwapHoriz,
                        contentDescription = stringResource(R.string.action_convert),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.testTag("detail_menu_button"),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (doc.isPinned) "Unpin" else "Pin to top") },
                            leadingIcon = {
                                Icon(
                                    if (doc.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onTogglePin()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                renameOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Edit tags") },
                            leadingIcon = { Icon(Icons.Outlined.Label, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                tagsOpen = true
                            },
                        )
                        if (doc.docFormat == DocumentFormat.PDF || doc.docFormat == DocumentFormat.IMAGE_OCR) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_rerun_ocr)) },
                                leadingIcon = { Icon(Icons.Outlined.DocumentScanner, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onRerunOcr()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Export as PDF") },
                            leadingIcon = { Icon(Icons.Outlined.SaveAlt, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onQuickExport(DocumentFormat.PDF, doc.title)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export as Word (.docx)") },
                            leadingIcon = { Icon(Icons.Outlined.SaveAlt, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onQuickExport(DocumentFormat.DOCX, doc.title)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export as Text (.txt)") },
                            leadingIcon = { Icon(Icons.Outlined.SaveAlt, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onQuickExport(DocumentFormat.TXT, doc.title)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onShare(doc)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuOpen = false
                                deleteOpen = true
                            },
                        )
                    }
                }
            }
        }

        val activeTabIdx = availableModes.indexOfFirst { it.first == state.mode }.coerceAtLeast(0)
        TabRow(
            selectedTabIndex = activeTabIdx,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            availableModes.forEach { (mode, label) ->
                Tab(
                    selected = mode == state.mode,
                    onClick = { onSelectMode(mode) },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("detail_tab_${mode.name.lowercase()}"),
                )
            }
        }

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        AnimatedVisibility(visible = findOpen) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = {
                                findQuery = it
                                activeMatchIdx = 0
                            },
                            placeholder = { Text(stringResource(R.string.editor_find_placeholder)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("find_input"),
                        )
                        if (state.mode == DetailViewMode.READ && matchCount > 0) {
                            Text(
                                text = "${activeMatchIdx + 1}/$matchCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = {
                                    activeMatchIdx = if (activeMatchIdx <= 0) matchCount - 1 else activeMatchIdx - 1
                                },
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                            }
                            IconButton(
                                onClick = {
                                    activeMatchIdx = (activeMatchIdx + 1) % matchCount
                                },
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                            }
                        }
                        IconButton(onClick = { findOpen = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find")
                        }
                    }
                    if (state.mode == DetailViewMode.EDIT) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                placeholder = { Text(stringResource(R.string.editor_replace_placeholder)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { onReplaceAll(findQuery, replaceQuery) },
                                enabled = findQuery.isNotEmpty(),
                                modifier = Modifier.testTag("replace_all_button"),
                            ) {
                                Text("Replace")
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (state.mode) {
                DetailViewMode.ORIGINAL -> {
                    when (doc.docFormat) {
                        DocumentFormat.PDF -> PdfPageViewer(filePath = doc.localFilePath)
                        DocumentFormat.PPTX -> SlidePageViewer(
                            content = state.draftContent,
                            fontScale = state.readingFontScale,
                        )
                        DocumentFormat.CSV, DocumentFormat.XLSX -> CsvTableViewer(
                            csvContent = state.draftContent,
                            editable = true,
                            onContentChange = onDraftChange,
                        )
                        else -> MarkdownReaderView(
                            content = state.draftContent,
                            fontScale = state.readingFontScale,
                            searchQuery = findQuery,
                            activeMatchIndex = activeMatchIdx,
                            onMatchCountChanged = { matchCount = it },
                        )
                    }
                }
                DetailViewMode.SCAN_IMAGE -> {
                    val imgFile = doc.localFilePath?.let { File(it) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (imgFile != null && imgFile.exists()) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                AsyncImage(
                                    model = imgFile,
                                    contentDescription = "Scanned page image",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onRerunOcr,
                                modifier = Modifier.testTag("rerun_ocr_button"),
                            ) {
                                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_rerun_ocr))
                            }
                        } else {
                            Text(
                                "Original scan image is unavailable.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                DetailViewMode.READ, DetailViewMode.PREVIEW -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            MarkdownReaderView(
                                content = state.draftContent,
                                fontScale = state.readingFontScale,
                                searchQuery = findQuery,
                                activeMatchIndex = activeMatchIdx,
                                onMatchCountChanged = { matchCount = it },
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${doc.docFormat.displayName} · ${DocumentFormatters.formatBytes(doc.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { onAdjustReadingScale(-0.1f) }) {
                                        Text("A−", style = MaterialTheme.typography.labelLarge)
                                    }
                                    TextButton(onClick = { onAdjustReadingScale(0.1f) }) {
                                        Text("A+", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
                DetailViewMode.EDIT -> {
                    val isCodeOrCsv = doc.docFormat == DocumentFormat.CSV ||
                        doc.docFormat == DocumentFormat.XLSX ||
                        doc.docFormat == DocumentFormat.JSON ||
                        doc.docFormat == DocumentFormat.XML
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                        ) {
                            if (textFieldValue.text.isEmpty()) {
                                Text(
                                    text = "Start typing or paste text here…",
                                    style = TextStyle(
                                        fontFamily = if (isCodeOrCsv) JetBrainsMonoFontFamily else NewsreaderFontFamily,
                                        fontSize = if (isCodeOrCsv) 13.5.sp else 16.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    ),
                                )
                            }
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { next ->
                                    textFieldValue = next
                                    onDraftChange(next.text)
                                },
                                textStyle = TextStyle(
                                    fontFamily = if (isCodeOrCsv) JetBrainsMonoFontFamily else NewsreaderFontFamily,
                                    fontSize = if (isCodeOrCsv) 13.5.sp else 16.5.sp,
                                    lineHeight = if (isCodeOrCsv) 20.sp else 26.sp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 360.dp)
                                    .testTag("editor_body_input"),
                            )
                        }

                        if (!isCodeOrCsv) {
                            RichFormattingToolbar(
                                canUndo = state.canUndo,
                                canRedo = state.canRedo,
                                onUndo = onUndo,
                                onRedo = onRedo,
                                onWrapSelection = { prefix, suffix ->
                                    val updated = wrapSelection(textFieldValue, prefix, suffix)
                                    textFieldValue = updated
                                    onDraftChange(updated.text)
                                },
                                onPrefixLine = { prefix ->
                                    val updated = prefixCurrentLine(textFieldValue, prefix)
                                    textFieldValue = updated
                                    onDraftChange(updated.text)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (renameOpen) {
        RenameDialog(
            currentTitle = doc.title,
            onDismiss = { renameOpen = false },
            onConfirm = { newTitle ->
                onRename(newTitle)
                renameOpen = false
            },
        )
    }

    if (tagsOpen) {
        TagsDialog(
            currentTags = doc.tags,
            onDismiss = { tagsOpen = false },
            onConfirm = { tags ->
                onUpdateTags(tags)
                tagsOpen = false
            },
        )
    }

    if (deleteOpen) {
        DeleteConfirmDialog(
            title = doc.title,
            onDismiss = { deleteOpen = false },
            onConfirm = {
                deleteOpen = false
                onDelete()
            },
        )
    }
}

@Composable
private fun RichFormattingToolbar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onWrapSelection: (prefix: String, suffix: String) -> Unit,
    onPrefixLine: (prefix: String) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolbarTextButton("H1", onClick = { onPrefixLine("# ") })
            ToolbarTextButton("H2", onClick = { onPrefixLine("## ") })
            ToolbarIconButton(Icons.Rounded.FormatBold, "Bold") { onWrapSelection("**", "**") }
            ToolbarIconButton(Icons.Rounded.FormatItalic, "Italic") { onWrapSelection("*", "*") }
            ToolbarIconButton(Icons.Rounded.FormatUnderlined, "Underline") { onWrapSelection("<u>", "</u>") }
            ToolbarIconButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "Bullet list") { onPrefixLine("- ") }
            ToolbarIconButton(Icons.Outlined.FormatListNumbered, "Numbered list") { onPrefixLine("1. ") }
            ToolbarIconButton(Icons.Rounded.FormatQuote, "Quote") { onPrefixLine("> ") }
            ToolbarIconButton(Icons.Rounded.Code, "Code") { onWrapSelection("`", "`") }
            ToolbarIconButton(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = canUndo, onClick = onUndo)
            ToolbarIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = canRedo, onClick = onRedo)
        }
    }
}

@Composable
private fun ToolbarTextButton(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun wrapSelection(value: TextFieldValue, prefix: String, suffix: String): TextFieldValue {
    val text = value.text
    val start = value.selection.min.coerceIn(0, text.length)
    val end = value.selection.max.coerceIn(0, text.length)
    val selected = text.substring(start, end)
    val replacement = "$prefix$selected$suffix"
    val nextText = text.replaceRange(start, end, replacement)
    val nextCursor = if (start == end) {
        TextRange(start + prefix.length)
    } else {
        TextRange(start + prefix.length, start + prefix.length + selected.length)
    }
    return TextFieldValue(text = nextText, selection = nextCursor)
}

private fun prefixCurrentLine(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let {
        if (it == -1) 0 else it + 1
    }
    val nextText = if (text.substring(lineStart).startsWith(prefix)) {
        text.removeRange(lineStart, lineStart + prefix.length)
    } else {
        text.substring(0, lineStart) + prefix + text.substring(lineStart)
    }
    val delta = if (nextText.length > text.length) prefix.length else -prefix.length
    val nextCursor = (cursor + delta).coerceIn(0, nextText.length)
    return TextFieldValue(text = nextText, selection = TextRange(nextCursor))
}
