package com.yagay.yprojectjav

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Bounded, local-only, asynchronous diagnostic events. Never record raw URLs or hashes. */
internal object AppDiagnostics {
    private const val LIMIT=512*1024L
    private val session=UUID.randomUUID().toString()
    private val token=Regex("[A-Za-z0-9_.:-]{1,96}")
    private val _enabled=MutableStateFlow(true)
    val enabled=_enabled.asStateFlow()
    private val _recent=MutableStateFlow<List<String>>(emptyList())
    val recent=_recent.asStateFlow()
    private val dropped=AtomicLong()
    private val queue=ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,ArrayBlockingQueue(512),
        {r->Thread(r,"YProjectJAV-diagnostics").apply{isDaemon=true}},
        {_,_->dropped.incrementAndGet()})
    private val lock=Any()
    private val seen=object:LinkedHashMap<String,String>(128,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,String>?)=size>2048
    }
    @Volatile private var app:Context?=null
    private val prefs get()=app?.getSharedPreferences("app_diagnostics",0)
    private fun directory():File?=app?.noBackupFilesDir?.let{File(it,"diagnostics")}
    @Synchronized fun init(context:Context){
        if(app!=null)return
        app=context.applicationContext
        _enabled.value=prefs?.getBoolean("enabled",true)?:true
        queue.execute{
            synchronized(lock){
                _recent.value=readFiles().lineSequence().filter{it.isNotBlank()}.toList().takeLast(200).asReversed()
            }
        }
        val info=runCatching{context.packageManager.getPackageInfo(context.packageName,0)}.getOrNull()
        event("app.start","sdk" to android.os.Build.VERSION.SDK_INT,"version" to (info?.versionName?:"unknown"),"schema" to 2)
    }
    fun setEnabled(value:Boolean){
        _enabled.value=value;prefs?.edit()?.putBoolean("enabled",value)?.apply()
        synchronized(seen){seen.clear()}
        if(value)event("log.enabled")
    }
    private fun safe(value:Any)=value.toString().takeIf{token.matches(it)}?:"redacted"
    // Per-process salted IDs correlate events without disclosing catalogue URLs or resource hashes.
    fun id(value:String):String=MessageDigest.getInstance("SHA-256")
        .digest((session+":"+value).toByteArray(Charsets.UTF_8)).take(6)
        .joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
    fun event(name:String,vararg fields:Pair<String,Any>){
        if(!_enabled.value||app==null)return
        val line=System.currentTimeMillis().toString()+" "+session.take(8)+" "+safe(name)+
            fields.joinToString(""){" "+safe(it.first)+"="+safe(it.second)}
        queue.execute{if(_enabled.value)runCatching{
            synchronized(lock){
                val dir=directory()?:return@synchronized
                dir.mkdirs()
                val current=File(dir,"current.log");val previous=File(dir,"previous.log")
                if(current.length()+line.toByteArray(Charsets.UTF_8).size+1>LIMIT){
                    previous.delete()
                    if(!current.renameTo(previous))current.delete()
                }
                current.appendText(line+"\n")
                _recent.value=(listOf(line)+_recent.value).take(200)
            }
        }.onFailure{dropped.incrementAndGet()}}
    }
    fun changed(name:String,key:String,vararg fields:Pair<String,Any>){
        if(!_enabled.value)return
        val signature=fields.joinToString("|"){safe(it.second)}
        val emit=synchronized(seen){seen.put(name+":"+key,signature)!=signature}
        if(emit)event(name,"id" to key,*fields)
    }
    fun error(name:String,e:Throwable)=event(name,"error" to e.javaClass.simpleName)
    private fun readFiles():String{
        val dir=directory()?:return ""
        return listOf("previous.log","current.log").joinToString("\n"){name->
            val file=File(dir,name)
            if(file.isFile&&file.length()<=LIMIT+1024)runCatching{file.readText()}.getOrDefault("") else ""
        }
    }
    /** Run on IO; includes only persisted diagnostic events. */
    fun snapshot():String=synchronized(lock){
        "YProjectJAV diagnostic report\nSchema=2\nSDK="+android.os.Build.VERSION.SDK_INT+
            "\nLogging="+_enabled.value+"\nDropped="+dropped.get()+"\n"+readFiles()
    }
    fun clear(){
        queue.execute{synchronized(lock){
            directory()?.let{File(it,"current.log").delete();File(it,"previous.log").delete()}
            dropped.set(0);_recent.value=emptyList()
        };synchronized(seen){seen.clear()}}
    }
}
