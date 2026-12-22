package com.allview.app.viewers

import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.allview.app.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

@Composable
fun OfficeViewerScreen(uri: Uri, category: FileCategory) {
    val context = LocalContext.current
    var htmlContent by remember(uri) { mutableStateOf<String?>(null) }
    var errorMsg by remember(uri) { mutableStateOf<String?>(null) }

    LaunchedEffect(uri, category) {
        withContext(Dispatchers.IO) {
            try {
                val entries = mutableMapOf<String, ByteArray>()
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                entries[entry.name] = zis.readBytes()
                            }
                            entry = zis.nextEntry
                        }
                    }
                } ?: throw IllegalStateException("Cannot open Office file.")

                htmlContent = when (category) {
                    FileCategory.DOCX -> parseDocxToHtml(entries)
                    FileCategory.XLSX -> parseXlsxToHtml(entries)
                    FileCategory.PPTX -> parsePptxToHtml(entries)
                    else -> "<p>Unsupported Office format.</p>"
                }
            } catch (e: Exception) {
                errorMsg = "Error reading document: ${e.localizedMessage}"
            }
        }
    }

    when {
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
        }
        htmlContent == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                }
            },
            update = { webView ->
                webView.loadDataWithBaseURL(null, htmlContent!!, "text/html", "UTF-8", null)
            }
        )
    }
}

private fun wrapHtml(body: String): String = """
    <html><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
    <style>
        body { font-family: sans-serif; padding: 16px; line-height: 1.5; color: #222; }
        table { border-collapse: collapse; width: 100%; margin-bottom: 16px; font-size: 13px; }
        th, td { border: 1px solid #ccc; padding: 6px 8px; text-align: left; }
        .slide { border: 1px solid #ddd; border-radius: 8px; padding: 14px; margin-bottom: 16px; background: #fafafa; }
        .slide-title { font-weight: bold; color: #1a73e8; margin-bottom: 8px; }
    </style></head><body>$body</body></html>
""".trimIndent()

private fun parseDocxToHtml(entries: Map<String, ByteArray>): String {
    val docXml = entries["word/document.xml"] ?: return wrapHtml("<p>Empty Word document.</p>")
    val sb = StringBuilder()
    val parser = XmlPullParserFactory.newInstance().newPullParser()
    parser.setInput(ByteArrayInputStream(docXml), "UTF-8")

    var event = parser.eventType
    var inParagraph = false
    val pText = StringBuilder()
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                if (parser.name.endsWith("p")) {
                    inParagraph = true
                    pText.clear()
                }
            }
            XmlPullParser.TEXT -> {
                if (inParagraph) pText.append(parser.text)
            }
            XmlPullParser.END_TAG -> {
                if (parser.name.endsWith("p") && inParagraph) {
                    val text = escapeHtml(pText.toString().trim())
                    if (text.isNotEmpty()) sb.append("<p>").append(text).append("</p>")
                    inParagraph = false
                }
            }
        }
        event = parser.next()
    }
    return wrapHtml(sb.toString())
}

private fun parseXlsxToHtml(entries: Map<String, ByteArray>): String {
    val sharedStrings = mutableListOf<String>()
    entries["xl/sharedStrings.xml"]?.let { ssBytes ->
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(ssBytes), "UTF-8")
        var event = parser.eventType
        val cur = StringBuilder()
        var inSi = false
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "si") { inSi = true; cur.clear() }
            else if (event == XmlPullParser.TEXT && inSi) cur.append(parser.text)
            else if (event == XmlPullParser.END_TAG && parser.name == "si") { sharedStrings.add(cur.toString()); inSi = false }
            event = parser.next()
        }
    }

    val sheetEntry = entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }
        ?: return wrapHtml("<p>No worksheets found.</p>")

    val sb = StringBuilder("<table>")
    val parser = XmlPullParserFactory.newInstance().newPullParser()
    parser.setInput(ByteArrayInputStream(sheetEntry.value), "UTF-8")
    var event = parser.eventType
    var cellType = ""
    var inValue = false
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "row" -> sb.append("<tr>")
                "c" -> cellType = parser.getAttributeValue(null, "t") ?: ""
                "v" -> inValue = true
            }
            XmlPullParser.TEXT -> if (inValue) {
                val raw = parser.text
                val display = if (cellType == "s") {
                    sharedStrings.getOrNull(raw.toIntOrNull() ?: -1) ?: raw
                } else raw
                sb.append("<td>").append(escapeHtml(display)).append("</td>")
            }
            XmlPullParser.END_TAG -> when (parser.name) {
                "v" -> inValue = false
                "row" -> sb.append("</tr>")
            }
        }
        event = parser.next()
    }
    sb.append("</table>")
    return wrapHtml(sb.toString())
}

private fun parsePptxToHtml(entries: Map<String, ByteArray>): String {
    val slides = entries.keys
        .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
        .sortedBy { it.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 0 }

    val sb = StringBuilder()
    slides.forEachIndexed { index, key ->
        sb.append("<div class='slide'><div class='slide-title'>Slide ${index + 1}</div>")
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(entries[key]!!), "UTF-8")
        var event = parser.eventType
        var inText = false
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("t")) inText = true
            else if (event == XmlPullParser.TEXT && inText) sb.append("<p>").append(escapeHtml(parser.text)).append("</p>")
            else if (event == XmlPullParser.END_TAG && parser.name.endsWith("t")) inText = false
            event = parser.next()
        }
        sb.append("</div>")
    }
    return wrapHtml(sb.toString())
}

private fun escapeHtml(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
