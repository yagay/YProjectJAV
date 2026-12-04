package com.yagay.yprojectjav

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keep the pending report across rotation, not in the saved-state Bundle. */
internal class ReportExportState:ViewModel() {
    private var pending:String?=null
    private var writing=false
    fun begin(content:String):Boolean {
        if(pending!=null||writing||content.isBlank())return false
        pending=content
        return true
    }
    fun cancel(){pending=null}
    fun complete(context:Context,uri:Uri?) {
        val text=pending
        pending=null
        if(uri==null)return
        val app=context.applicationContext
        if(text==null){
            Toast.makeText(app,"报告内容已失效，请重新导出",Toast.LENGTH_SHORT).show()
            return
        }
        writing=true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: error("No output stream")
                }
                Toast.makeText(app,"诊断已保存",Toast.LENGTH_SHORT).show()
            }catch(e:CancellationException){throw e}
            catch(e:Exception){Toast.makeText(app,"诊断保存失败",Toast.LENGTH_SHORT).show()}
            finally{writing=false}
        }
    }
}

@Composable
internal fun rememberReportExporter(): (String, String) -> Unit {
    val context=LocalContext.current
    val export:ReportExportState=viewModel()
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){ uri ->
        export.complete(context,uri)
    }
    return { name,content ->
        if(export.begin(content)){
            try{launcher.launch(name)}
            catch(e:Exception){
                export.cancel()
                Toast.makeText(context,"无法打开保存窗口",Toast.LENGTH_SHORT).show()
            }
        }else Toast.makeText(context,"没有可导出的报告，或导出正在进行",Toast.LENGTH_SHORT).show()
    }
}
