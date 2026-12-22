package com.allview.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.allview.app.ui.DefaultAppPickerDialog
import com.allview.app.viewers.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AllViewApp(initialUri = initialUri)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllViewApp(initialUri: Uri?) {
    val context = LocalContext.current
    var currentUri by remember { mutableStateOf(initialUri) }
    var showAppPickerForExt by remember { mutableStateOf<String?>(null) }

    val fileName = remember(currentUri) {
        currentUri?.let { FileUtils.getFileName(context, it) } ?: "AllView"
    }
    val ext = remember(fileName) { FileUtils.getExtension(fileName) }
    val mimeType = remember(currentUri) {
        currentUri?.let { context.contentResolver.getType(it) } ?: FileUtils.getMimeTypeForExt(ext)
    }
    val category = remember(fileName, mimeType) {
        FileUtils.getCategory(fileName, mimeType)
    }

    // Check if the user has saved an external app as default for this extension
    LaunchedEffect(currentUri) {
        val uri = currentUri ?: return@LaunchedEffect
        val savedPkg = AppRouterPrefs.getSavedAppForExt(context, ext)
        if (savedPkg != null && savedPkg != AppRouterPrefs.BUILT_IN) {
            AppRouterPrefs.launchExternalApp(context, uri, mimeType, savedPkg)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            currentUri = uri
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = fileName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (currentUri != null && ext.isNotBlank()) {
                        IconButton(onClick = { showAppPickerForExt = ext }) {
                            Icon(Icons.Default.OpenInNew, contentDescription = "Choose default app")
                        }
                    }
                    IconButton(onClick = { openDocumentLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Open file")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val uri = currentUri
            if (uri == null) {
                HomeEmptyState(onPickFile = { openDocumentLauncher.launch(arrayOf("*/*")) })
            } else {
                when (category) {
                    FileCategory.PDF -> PdfViewerScreen(uri)
                    FileCategory.TEXT -> TextViewerScreen(uri)
                    FileCategory.CSV -> CsvViewerScreen(uri)
                    FileCategory.PARQUET -> ParquetViewerScreen(uri)
                    FileCategory.DOCX, FileCategory.XLSX, FileCategory.PPTX -> OfficeViewerScreen(uri, category)
                    FileCategory.IMAGE -> ImageViewerScreen(uri)
                    FileCategory.UNKNOWN -> TextViewerScreen(uri)
                }
            }
        }
    }

    if (showAppPickerForExt != null && currentUri != null) {
        DefaultAppPickerDialog(
            extension = showAppPickerForExt!!,
            onDismiss = { showAppPickerForExt = null },
            onAppSelected = { pkg, always ->
                if (always) {
                    AppRouterPrefs.setSavedAppForExt(context, showAppPickerForExt!!, pkg)
                }
                showAppPickerForExt = null
                if (pkg != AppRouterPrefs.BUILT_IN) {
                    AppRouterPrefs.launchExternalApp(context, currentUri!!, mimeType, pkg)
                }
            }
        )
    }
}

@Composable
private fun HomeEmptyState(onPickFile: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("AllView", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Supports PDF, Word (.docx), Excel (.xlsx), PowerPoint (.pptx), CSV, Parquet, Text & Images.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPickFile) {
            Icon(Icons.Default.FolderOpen, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Open Any File")
        }
    }
}
