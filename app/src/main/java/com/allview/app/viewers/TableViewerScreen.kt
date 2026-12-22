package com.allview.app.viewers

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

@Composable
fun CsvViewerScreen(uri: Uri) {
    val context = LocalContext.current
    var rows by remember(uri) { mutableStateOf<List<List<String>>?>(null) }
    var errorMsg by remember(uri) { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val reader = BufferedReader(InputStreamReader(stream))
                    val parsed = mutableListOf<List<String>>()
                    var line: String?
                    var count = 0
                    while (reader.readLine().also { line = it } != null && count < 5000) {
                        parsed.add(parseCsvLine(line ?: ""))
                        count++
                    }
                    rows = parsed
                } ?: run { errorMsg = "Unable to open CSV file." }
            } catch (e: Exception) {
                errorMsg = "Error reading CSV: ${e.localizedMessage}"
            }
        }
    }

    TableContent(rows = rows, errorMsg = errorMsg)
}

@Composable
fun ParquetViewerScreen(uri: Uri) {
    val context = LocalContext.current
    var rows by remember(uri) { mutableStateOf<List<List<String>>?>(null) }
    var headerInfo by remember(uri) { mutableStateOf<String?>(null) }
    var errorMsg by remember(uri) { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Unable to open Parquet file.")
                val summary = ParquetReader.readMetadata(bytes)
                headerInfo = "Parquet v${summary.version} • ${summary.numRows} rows • ${summary.rowGroupCount} row groups • ${summary.createdBy}"
                val table = mutableListOf<List<String>>()
                table.add(listOf("#", "Column Name", "Parquet Data Type"))
                summary.columns.forEachIndexed { idx, col ->
                    table.add(listOf("${idx + 1}", col.name, col.type))
                }
                rows = table
            } catch (e: Exception) {
                errorMsg = "Error reading Parquet: ${e.localizedMessage}"
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (headerInfo != null) {
            Text(
                text = headerInfo!!,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        TableContent(rows = rows, errorMsg = errorMsg)
    }
}

@Composable
private fun TableContent(rows: List<List<String>>?, errorMsg: String?) {
    when {
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(errorMsg, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
        }
        rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Empty table")
        }
        else -> {
            val hScroll = rememberScrollState()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll)
            ) {
                itemsIndexed(rows) { rowIndex, row ->
                    val isHeader = rowIndex == 0
                    Row(
                        modifier = Modifier.background(
                            if (isHeader) MaterialTheme.colorScheme.primaryContainer
                            else if (rowIndex % 2 == 0) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                    ) {
                        row.forEach { cell ->
                            Box(
                                modifier = Modifier
                                    .width(150.dp)
                                    .border(0.5.dp, Color.LightGray)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = cell,
                                    fontSize = 13.sp,
                                    fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    for (ch in line) {
        when {
            ch == '"' -> inQuotes = !inQuotes
            ch == ',' && !inQuotes -> {
                result.add(current.toString().trim())
                current.clear()
            }
            else -> current.append(ch)
        }
    }
    result.add(current.toString().trim())
    return result
}
