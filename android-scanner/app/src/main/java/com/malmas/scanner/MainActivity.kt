package com.malmas.scanner

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // واجهة من اليمين إلى اليسار للعربية
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme { AppScreen() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScreen() {
    val context = LocalContext.current
    val store = remember { ScanStore(context) }
    var files by remember { mutableStateOf(store.list()) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }

    val scanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pdf = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf
            if (pdf != null) {
                runCatching { store.save(pdf.uri) }
                    .onFailure { toast(context, "تعذّر حفظ الملف") }
                files = store.list()
            }
        }
    }

    fun startScan() {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)          // استيراد صور من المعرض
            .setPageLimit(50)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(context as Activity)
            .addOnSuccessListener { scanLauncher.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { toast(context, "تعذّر فتح الماسح: ${it.localizedMessage}") }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("ماسح الأوراق") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = ::startScan,
                icon = { Icon(Icons.Default.DocumentScanner, null) },
                text = { Text("مسح مستند") }
            )
        }
    ) { padding ->
        if (files.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("لا توجد مستندات بعد.\nاضغط «مسح مستند» لتحويل ورقة إلى PDF.")
            }
        } else {
            LazyColumn(Modifier.padding(padding)) {
                items(files, key = { it.absolutePath }) { file ->
                    ListItem(
                        headlineContent = {
                            Text(file.nameWithoutExtension, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text(
                                DateFormat.getDateTimeInstance().format(Date(file.lastModified())) +
                                    " · " + (file.length() / 1024) + " KB"
                            )
                        },
                        leadingContent = { Icon(Icons.Default.PictureAsPdf, null) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { open(context, store, file) }) {
                                    Icon(Icons.Default.OpenInNew, "فتح")
                                }
                                IconButton(onClick = { share(context, store, file) }) {
                                    Icon(Icons.Default.Share, "مشاركة")
                                }
                                IconButton(onClick = { renaming = file }) {
                                    Icon(Icons.Default.Edit, "إعادة تسمية")
                                }
                                IconButton(onClick = { deleting = file }) {
                                    Icon(Icons.Default.Delete, "حذف")
                                }
                            }
                        }
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    renaming?.let { file ->
        var name by remember(file) { mutableStateOf(file.nameWithoutExtension) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("إعادة تسمية") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    store.rename(file, name); files = store.list(); renaming = null
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("إلغاء") } }
        )
    }

    deleting?.let { file ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف المستند؟") },
            text = { Text(file.nameWithoutExtension) },
            confirmButton = {
                TextButton(onClick = {
                    store.delete(file); files = store.list(); deleting = null
                }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } }
        )
    }
}

private fun open(context: android.content.Context, store: ScanStore, file: File) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(store.uriFor(file), "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { toast(context, "لا يوجد تطبيق لعرض PDF") }
}

private fun share(context: android.content.Context, store: ScanStore, file: File) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, store.uriFor(file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "مشاركة"))
}

private fun toast(context: android.content.Context, msg: String) =
    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
