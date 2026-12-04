package com.yagay.yprojectjav

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.yagay.yprojectjav.catalog.Btih
import com.yagay.yprojectjav.catalog.Entry
import com.yagay.yprojectjav.catalog.ProjectSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Only observed associations; no speculative title matching or extra requests. */
internal object WorkMagnetPolicy {
    fun key(url:String):String?{
        if(!ProjectSource.isAllowed(url))return null
        val address=url.toHttpUrlOrNull()?:return null
        val path=address.encodedPath.trimEnd('/')
        if(!path.startsWith("/movie/")||path.removePrefix("/movie/").isBlank())return null
        return path
    }
    private val whitespace=Regex("\\s+")
    // Match explicit row metadata only; do not infer a variant from a title or filename.
    fun isQualifiedVariant(variant:String):Boolean = variant.split('·','|').any{
        it.trim().replace(whitespace," ").equals("AI DECENSORED",ignoreCase=true)
    }
    fun hashes(entry:Entry):Set<String> = entry.magnets.asSequence()
        .filter{isQualifiedVariant(it.variant)}
        .mapNotNull{Btih.normalize(it.identity)}.toSet()
    /** Variant presence is independent of the linked storage account and sync state. */
    fun hasQualifiedVariant(entry:Entry,known:Map<String,Set<String>>):Boolean{
        val key=key(entry.url)?:return false
        return entry.magnets.any{isQualifiedVariant(it.variant)}||known[key].orEmpty().isNotEmpty()
    }
    fun isOwned(entry:Entry,known:Map<String,Set<String>>,mirror:Y115MirrorState,now:Long=System.currentTimeMillis()):Boolean{
        val key=key(entry.url)?:return false
        // Always use the current mirror/scope, never persist an "owned" boolean.
        // Both conditions must belong to the same hash, not two magnets on the same work.
        return hashes(entry).any{mirror.status(it,now)!=null} ||
            known[key].orEmpty().any{mirror.status(it,now)!=null}
    }
}
internal val LocalWorkMagnetHashes=staticCompositionLocalOf<Map<String,Set<String>>>{emptyMap()}

/** Durable cache of hashes whose own magnet rows carry the required explicit variant. */
internal class WorkMagnetIndex(context:Context){
    // V1 contained unqualified hashes, so it cannot be migrated as positive evidence.
    private val prefs=context.applicationContext.getSharedPreferences("work_magnet_index_qualified_v2",Context.MODE_PRIVATE)
    private val _hashes=MutableStateFlow<Map<String,Set<String>>>(emptyMap())
    val hashes=_hashes.asStateFlow()
    private var loaded=false
    @Synchronized fun load(){
        if(loaded)return
        val result=HashMap<String,Set<String>>()
        prefs.all.forEach{(key,value)->
            if(key.startsWith("/movie/")){
                val hashes=(value as? Set<*>)?.mapNotNull{(it as? String)?.let(Btih::normalize)}?.toSet().orEmpty()
                if(hashes.isNotEmpty())result[key]=hashes
            }
        }
        _hashes.value=result.toMap()
        loaded=true
    }
    @Synchronized fun record(entries:List<Entry>){
        load()
        val changed=HashMap<String,Set<String>>()
        for(entry in entries){
            val key=WorkMagnetPolicy.key(entry.url)?:continue
            val observed=WorkMagnetPolicy.hashes(entry)
            if(observed.isEmpty())continue
            val prior=changed[key]?:_hashes.value[key].orEmpty()
            val merged=prior+observed
            if(merged!=prior)changed[key]=merged
        }
        if(changed.isEmpty())return
        val editor=prefs.edit()
        changed.forEach{(key,hashes)->editor.putStringSet(key,hashes)}
        editor.apply()
        _hashes.value=_hashes.value+changed
    }
}
