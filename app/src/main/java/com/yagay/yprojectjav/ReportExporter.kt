package com.yagay.yprojectjav

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun rememberReportExporter(): (String, String) -> Unit {
    val exportContext = LocalContext.current
    var exportText by remember { mutableStateOf("") }
    val reportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val result = runCatching { exportContext.contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray(Charsets.UTF_8)) } ?: error("No output stream") }
            Toast.makeText(exportContext, if (result.isSuccess) "诊断已保存" else "诊断保存失败", Toast.LENGTH_SHORT).show()
        }
        exportText = ""
    }
    return { name, content ->
        exportText = content
        reportLauncher.launch(name)
    }
}
