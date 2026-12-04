package com.yagay.yprojectjav

/** Main-thread state machine for one document picker and one write at a time. */
internal class ReportExportQueue {
    private var pending:String?=null
    private var writing=false
    val busy:Boolean get()=pending!=null||writing

    fun begin(content:String):Boolean {
        if(busy||content.isBlank())return false
        pending=content
        return true
    }

    fun cancel(){pending=null}

    fun takeForWrite():String? {
        if(writing)return null
        val content=pending ?: return null
        pending=null
        writing=true
        return content
    }

    fun finish(){writing=false}
}
