package com.allview.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.allview.app.AppOption
import com.allview.app.AppRouterPrefs
import com.allview.app.FileUtils

@Composable
fun DefaultAppPickerDialog(
    extension: String,
    onDismiss: () -> Unit,
    onAppSelected: (packageName: String, always: Boolean) -> Unit
) {
    val context = LocalContext.current
    val mimeType = remember(extension) { FileUtils.getMimeTypeForExt(extension) }
    val apps = remember(mimeType) { AppRouterPrefs.queryCompatibleApps(context, mimeType) }
    var alwaysUse by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open .$extension files with") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Checkbox(checked = alwaysUse, onCheckedChange = { alwaysUse = it })
                    Text("Always use this app for .$extension")
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("AllView (Built-in Viewer)") },
                            supportingContent = { Text("Fast, offline native viewer") },
                            modifier = Modifier.clickable {
                                onAppSelected(AppRouterPrefs.BUILT_IN, alwaysUse)
                            }
                        )
                    }
                    items(apps) { app: AppOption ->
                        ListItem(
                            headlineContent = { Text(app.label) },
                            supportingContent = { Text(app.packageName) },
                            modifier = Modifier.clickable {
                                onAppSelected(app.packageName, alwaysUse)
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
