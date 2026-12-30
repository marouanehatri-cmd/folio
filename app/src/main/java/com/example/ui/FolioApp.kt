package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.FolioAppContainer
import com.example.data.model.DocumentFormat
import com.example.data.model.OperationState
import com.example.ui.components.NewDocumentDialog
import com.example.ui.screens.ConvertScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.viewmodel.ConverterViewModel
import com.example.ui.viewmodel.DocumentDetailViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.SearchViewModel
import com.example.ui.viewmodel.ToolsViewModel
import kotlinx.coroutines.launch
import java.io.File

private const val ROUTE_LIBRARY = "library"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_CONVERT = "convert"
private const val ROUTE_TOOLS = "tools"
private const val ROUTE_DETAIL = "detail/{docId}?query={query}"

private fun detailRoute(docId: Long, query: String = ""): String =
    "detail/$docId?query=${Uri.encode(query)}"

private enum class TopLevelTab(
    val route: String,
    val label: String,
    val iconOutlined: ImageVector,
    val iconFilled: ImageVector,
) {
    LIBRARY(ROUTE_LIBRARY, "Library", Icons.Outlined.Folder, Icons.Rounded.Folder),
    SEARCH(ROUTE_SEARCH, "Search", Icons.Outlined.Search, Icons.Rounded.Search),
    CONVERT(ROUTE_CONVERT, "Convert", Icons.Outlined.SwapHoriz, Icons.Rounded.SwapHoriz),
    TOOLS(ROUTE_TOOLS, "Tools", Icons.Outlined.Build, Icons.Rounded.Build),
}

private data class PendingSaveRequest(
    val sourcePath: String,
    val fileName: String,
    val mimeType: String,
)

private data class PendingQuickExport(
    val docId: Long,
    val format: DocumentFormat,
    val baseTitle: String,
)

@Composable
fun FolioApp(
    container: FolioAppContainer,
    incomingUri: Uri? = null,
    onIncomingUriConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val libraryVm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container.documentRepository))
    val searchVm: SearchViewModel = viewModel(factory = SearchViewModel.factory(container.documentRepository))
    val converterVm: ConverterViewModel = viewModel(
        factory = ConverterViewModel.factory(container.documentRepository, container.preferencesRepository)
    )
    val toolsVm: ToolsViewModel = viewModel(factory = ToolsViewModel.factory(container.preferencesRepository))

    val libraryState by libraryVm.uiState.collectAsStateWithLifecycle()
    val searchState by searchVm.uiState.collectAsStateWithLifecycle()
    val converterState by converterVm.uiState.collectAsStateWithLifecycle()
    val userPreferences by toolsVm.preferences.collectAsStateWithLifecycle()

    var showNewDocDialog by remember { mutableStateOf(false) }
    var showScanChooser by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingSaveRequest by remember { mutableStateOf<PendingSaveRequest?>(null) }
    var pendingQuickExport by remember { mutableStateOf<PendingQuickExport?>(null) }
    var expandedSelectedDocId by remember { mutableStateOf<Long?>(null) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isDetailRoute = currentRoute?.startsWith("detail/") == true

    val openDocsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            libraryVm.importUris(uris) { singleId ->
                navController.navigate(detailRoute(singleId))
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            libraryVm.importImageUriForOcr(uri) { docId ->
                navController.navigate(detailRoute(docId))
            }
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists()) {
            libraryVm.importScannedFile(file) { docId ->
                navController.navigate(detailRoute(docId))
            }
        }
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val req = pendingSaveRequest
        pendingSaveRequest = null
        if (uri != null && req != null) {
            converterVm.saveConvertedCopyToUri(req.sourcePath, uri) { _, message ->
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        }
    }

    val quickExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val req = pendingQuickExport
        pendingQuickExport = null
        if (uri != null && req != null) {
            val doc = libraryState.allDocuments.firstOrNull { it.id == req.docId } ?: return@rememberLauncherForActivityResult
            scope.launch {
                container.documentRepository.exportDocumentDirectly(doc, req.format, uri)
                    .onSuccess { snackbarHostState.showSnackbar("Exported as ${req.format.shortBadge}") }
                    .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Export failed") }
            }
        }
    }

    fun launchImportFiles() {
        openDocsLauncher.launch(arrayOf("*/*"))
    }

    fun launchCameraScan() {
        runCatching {
            val (file, uri) = libraryVm.createCameraCaptureTarget()
            pendingCameraFile = file
            cameraCaptureLauncher.launch(uri)
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Camera unavailable on this device. Try picking a photo instead.") }
        }
    }

    fun launchGalleryScan() {
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun shareIntentSafely(intent: Intent?) {
        if (intent == null) {
            scope.launch { snackbarHostState.showSnackbar("File is not available to share.") }
            return
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share document"))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("No app found to share this document.") }
        }
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            libraryVm.importUris(listOf(incomingUri)) { docId ->
                navController.navigate(detailRoute(docId))
            }
            onIncomingUriConsumed()
        }
    }

    val libraryOp = libraryState.operationState
    LaunchedEffect(libraryOp) {
        when (libraryOp) {
            is OperationState.Success -> {
                val showUndo = libraryOp.message.startsWith("Deleted ") && libraryState.lastDeleted != null
                val result = snackbarHostState.showSnackbar(
                    message = libraryOp.message,
                    actionLabel = if (showUndo) "Undo" else null,
                    duration = if (showUndo) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed && showUndo) {
                    libraryVm.undoDelete()
                }
                libraryVm.clearOperationState()
            }
            is OperationState.Error -> {
                snackbarHostState.showSnackbar(libraryOp.message, duration = SnackbarDuration.Long)
                libraryVm.clearOperationState()
            }
            else -> Unit
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 600.dp
        val useListDetail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail && !isDetailRoute) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            TopLevelTab.entries.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(ROUTE_LIBRARY) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.iconFilled else tab.iconOutlined,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && !isDetailRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TopLevelTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(ROUTE_LIBRARY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.iconFilled else tab.iconOutlined,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}"),
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_LIBRARY,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable(ROUTE_LIBRARY) {
                        val openDocAction: (Long) -> Unit = { id ->
                            if (useListDetail) {
                                expandedSelectedDocId = id
                            } else {
                                navController.navigate(detailRoute(id))
                            }
                        }

                        if (useListDetail && libraryState.totalCount > 0) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                LibraryScreen(
                                    state = libraryState,
                                    selectedDocumentId = expandedSelectedDocId ?: libraryState.filteredDocuments.firstOrNull()?.id,
                                    onSelectFilter = libraryVm::selectFilter,
                                    onSelectSort = libraryVm::selectSort,
                                    onImportFiles = ::launchImportFiles,
                                    onScanPage = { showScanChooser = true },
                                    onNewDocument = { showNewDocDialog = true },
                                    onOpenSearch = {
                                        navController.navigate(ROUTE_SEARCH) {
                                            popUpTo(ROUTE_LIBRARY) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onOpenDocument = { openDocAction(it.id) },
                                    onConvertDocument = { doc ->
                                        converterVm.selectDocument(doc.id)
                                        navController.navigate(ROUTE_CONVERT) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onTogglePin = libraryVm::togglePin,
                                    onRenameDocument = libraryVm::renameDocument,
                                    onShareDocument = { doc ->
                                        scope.launch { shareIntentSafely(libraryVm.buildShareIntent(doc)) }
                                    },
                                    onDeleteDocument = { doc ->
                                        if (expandedSelectedDocId == doc.id) expandedSelectedDocId = null
                                        libraryVm.deleteDocument(doc)
                                    },
                                    modifier = Modifier.weight(0.44f),
                                )
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                val paneDocId = expandedSelectedDocId ?: libraryState.filteredDocuments.firstOrNull()?.id
                                if (paneDocId != null) {
                                    val detailVm: DocumentDetailViewModel = viewModel(
                                        key = "pane_$paneDocId",
                                        factory = DocumentDetailViewModel.factory(
                                            paneDocId,
                                            container.documentRepository,
                                            container.preferencesRepository,
                                        ),
                                    )
                                    val detailState by detailVm.uiState.collectAsStateWithLifecycle()
                                    LaunchedEffect(detailState.toastMessage) {
                                        detailState.toastMessage?.let { msg ->
                                            snackbarHostState.showSnackbar(msg)
                                            detailVm.clearToast()
                                        }
                                    }
                                    DocumentDetailScreen(
                                        state = detailState,
                                        showBackButton = false,
                                        onBack = {},
                                        onSelectMode = detailVm::setMode,
                                        onDraftChange = { detailVm.updateDraft(it) },
                                        onUndo = detailVm::undo,
                                        onRedo = detailVm::redo,
                                        onReplaceAll = detailVm::replaceAll,
                                        onSaveNow = detailVm::saveNow,
                                        onTogglePin = detailVm::togglePin,
                                        onRename = detailVm::rename,
                                        onUpdateTags = detailVm::updateTags,
                                        onAdjustReadingScale = detailVm::adjustReadingScale,
                                        onRerunOcr = detailVm::rerunOcr,
                                        onConvert = { id ->
                                            converterVm.selectDocument(id)
                                            navController.navigate(ROUTE_CONVERT) { launchSingleTop = true }
                                        },
                                        onQuickExport = { format, title ->
                                            pendingQuickExport = PendingQuickExport(paneDocId, format, title)
                                            quickExportLauncher.launch("$title.${format.extension}")
                                        },
                                        onShare = {
                                            scope.launch { shareIntentSafely(detailVm.buildShareIntent()) }
                                        },
                                        onDelete = {
                                            expandedSelectedDocId = null
                                            detailVm.deleteDocument()
                                        },
                                        modifier = Modifier.weight(0.56f),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.weight(0.56f).fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "Select a document to read or edit",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            LibraryScreen(
                                state = libraryState,
                                onSelectFilter = libraryVm::selectFilter,
                                onSelectSort = libraryVm::selectSort,
                                onImportFiles = ::launchImportFiles,
                                onScanPage = { showScanChooser = true },
                                onNewDocument = { showNewDocDialog = true },
                                onOpenSearch = {
                                    navController.navigate(ROUTE_SEARCH) {
                                        popUpTo(ROUTE_LIBRARY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenDocument = { openDocAction(it.id) },
                                onConvertDocument = { doc ->
                                    converterVm.selectDocument(doc.id)
                                    navController.navigate(ROUTE_CONVERT) {
                                        launchSingleTop = true
                                    }
                                },
                                onTogglePin = libraryVm::togglePin,
                                onRenameDocument = libraryVm::renameDocument,
                                onShareDocument = { doc ->
                                    scope.launch { shareIntentSafely(libraryVm.buildShareIntent(doc)) }
                                },
                                onDeleteDocument = libraryVm::deleteDocument,
                            )
                        }
                    }

                    composable(ROUTE_SEARCH) {
                        SearchScreen(
                            state = searchState,
                            onQueryChange = searchVm::updateQuery,
                            onSelectFilter = searchVm::selectFilter,
                            onClearQuery = searchVm::clearQuery,
                            onOpenResult = { doc, query ->
                                navController.navigate(detailRoute(doc.id, query))
                            },
                        )
                    }

                    composable(ROUTE_CONVERT) {
                        ConvertScreen(
                            state = converterState,
                            onSelectDocument = converterVm::selectDocument,
                            onSelectTargetFormat = converterVm::selectTargetFormat,
                            onSelectPageSize = converterVm::selectPageSize,
                            onSelectTypography = converterVm::selectTypography,
                            onFontScaleChange = converterVm::setFontScale,
                            onIncludeHeaderChange = converterVm::setIncludeHeader,
                            onIncludePageNumbersChange = converterVm::setIncludePageNumbers,
                            onSaveToLibraryChange = converterVm::setSaveToLibrary,
                            onConvertNow = converterVm::convertSelected,
                            onImportFiles = ::launchImportFiles,
                            onOpenDocumentId = { id -> navController.navigate(detailRoute(id)) },
                            onSaveCopy = { fileName, mimeType, sourcePath ->
                                pendingSaveRequest = PendingSaveRequest(sourcePath, fileName, mimeType)
                                saveCopyLauncher.launch(fileName)
                            },
                            onShareResult = { res ->
                                shareIntentSafely(converterVm.createShareIntentForResult(res))
                            },
                            onShareJob = { job ->
                                shareIntentSafely(converterVm.createShareIntentForJob(job))
                            },
                            onDeleteJob = converterVm::deleteJob,
                            onDismissStatus = converterVm::dismissStatus,
                        )
                    }

                    composable(ROUTE_TOOLS) {
                        ToolsScreen(
                            preferences = userPreferences,
                            onImportFiles = ::launchImportFiles,
                            onScanWithCamera = ::launchCameraScan,
                            onScanFromGallery = ::launchGalleryScan,
                            onNewDocument = { showNewDocDialog = true },
                            onSelectTheme = toolsVm::setThemeMode,
                            onSelectPageSize = toolsVm::setDefaultPageSize,
                            onSelectTypography = toolsVm::setDefaultTypography,
                        )
                    }

                    composable(
                        route = ROUTE_DETAIL,
                        arguments = listOf(
                            navArgument("docId") { type = NavType.LongType },
                            navArgument("query") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) { entry ->
                        val docId = entry.arguments?.getLong("docId") ?: 0L
                        val query = entry.arguments?.getString("query").orEmpty()
                        val detailVm: DocumentDetailViewModel = viewModel(
                            key = "detail_$docId",
                            factory = DocumentDetailViewModel.factory(
                                docId,
                                container.documentRepository,
                                container.preferencesRepository,
                            ),
                        )
                        val detailState by detailVm.uiState.collectAsStateWithLifecycle()

                        LaunchedEffect(detailState.toastMessage) {
                            detailState.toastMessage?.let { msg ->
                                snackbarHostState.showSnackbar(msg)
                                detailVm.clearToast()
                            }
                        }

                        DocumentDetailScreen(
                            state = detailState,
                            initialSearchQuery = query,
                            showBackButton = true,
                            onBack = { navController.popBackStack() },
                            onSelectMode = detailVm::setMode,
                            onDraftChange = { detailVm.updateDraft(it) },
                            onUndo = detailVm::undo,
                            onRedo = detailVm::redo,
                            onReplaceAll = detailVm::replaceAll,
                            onSaveNow = detailVm::saveNow,
                            onTogglePin = detailVm::togglePin,
                            onRename = detailVm::rename,
                            onUpdateTags = detailVm::updateTags,
                            onAdjustReadingScale = detailVm::adjustReadingScale,
                            onRerunOcr = detailVm::rerunOcr,
                            onConvert = { id ->
                                converterVm.selectDocument(id)
                                navController.navigate(ROUTE_CONVERT) {
                                    popUpTo(ROUTE_LIBRARY) { saveState = true }
                                    launchSingleTop = true
                                }
                            },
                            onQuickExport = { format, title ->
                                pendingQuickExport = PendingQuickExport(docId, format, title)
                                quickExportLauncher.launch("$title.${format.extension}")
                            },
                            onShare = {
                                scope.launch { shareIntentSafely(detailVm.buildShareIntent()) }
                            },
                            onDelete = detailVm::deleteDocument,
                        )
                    }
                }
            }
        }
    }

    if (showNewDocDialog) {
        NewDocumentDialog(
            onDismiss = { showNewDocDialog = false },
            onCreate = { title, format, template ->
                showNewDocDialog = false
                libraryVm.createNewDocument(title, format, template) { id ->
                    navController.navigate(detailRoute(id))
                }
            },
        )
    }

    if (showScanChooser) {
        ScanSourceDialog(
            onDismiss = { showScanChooser = false },
            onCamera = {
                showScanChooser = false
                launchCameraScan()
            },
            onGallery = {
                showScanChooser = false
                launchGalleryScan()
            },
        )
    }
}

@Composable
private fun ScanSourceDialog(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scan document", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Extract searchable, editable text completely offline using on-device recognition.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onCamera)
                        .testTag("scan_option_camera"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Capture with Camera", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Take a fresh photo of a page",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onGallery)
                        .testTag("scan_option_gallery"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Pick Photo for OCR", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Scan an existing image or screenshot",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
