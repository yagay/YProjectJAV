package com.yagay.yprojectjav

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.yagay.yprojectjav.catalog.Btih
import com.yagay.yprojectjav.catalog.Entry
import com.yagay.yprojectjav.catalog.MagnetItem
import com.yagay.yprojectjav.catalog.ProjectSource
import com.yagay.yprojectjav.catalog.VariantMetadata
import com.yagay.yprojectjav.catalog.LtxMetadata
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
    const val VARIANT_LABEL=VariantMetadata.LABEL
    fun isQualifiedVariant(variant:String):Boolean=VariantMetadata.qualified(variant)
    fun variantDiagnostic(value:String):String=VariantMetadata.diagnosticText(value)
    fun variantReason(value:String):String=when{
        value.isBlank()->"absent"
        isQualifiedVariant(value)->"recognized"
        else->"unrecognized"
    }
    data class RowStatus(val variant:Boolean,val ownership:String?){
        val qualifiedOwned:Boolean get()=variant&&ownership!=null
    }
    fun rowStatus(magnet:MagnetItem,mirror:Y115MirrorState,now:Long=System.currentTimeMillis(),knownHashes:Set<String> = emptySet())=
        RowStatus(isQualifiedVariant(magnet.variant)||Btih.normalize(magnet.identity)?.let{it in knownHashes}==true,mirror.status(magnet.identity,now))

    // Prefer explicit variant metadata on either observation of the same canonical hash.
    fun mergeMagnetRows(primary:List<MagnetItem>,previous:List<MagnetItem>):List<MagnetItem>{
        val rows=linkedMapOf<String,MagnetItem>()
        for(item in primary+previous){
            val hash=Btih.normalize(item.identity)?:item.identity
            val old=rows[hash]
            rows[hash]=if(old==null)item else old.copy(
                variant=VariantMetadata.prefer(old.variant,item.variant)
            )
        }
        return rows.values.toList()
    }
    /** Only the exact magnet with an explicit AI variant (including previously observed same-hash evidence). */
    fun isAiCandidate(magnet:MagnetItem,aiKnown:Set<String> = emptySet()):Boolean =
        isQualifiedVariant(magnet.variant)||Btih.normalize(magnet.identity)?.let{it in aiKnown}==true
    fun onlineLtxCandidates(entry:Entry,aiKnown:Set<String> = emptySet()):List<String> =
        entry.magnets.filter{isAiCandidate(it,aiKnown)}.sortedByDescending{it.seeds?:0}
            .mapNotNull{Btih.normalize(it.identity)}.distinct()
    fun ltxHashes(entry:Entry,verified:Set<String> = emptySet(),aiKnown:Set<String> = emptySet()):Set<String> =
        entry.magnets.filter{isLtx(it,verified,aiKnown)}.mapNotNull{Btih.normalize(it.identity)}.toSet()
    fun isLtx(magnet:MagnetItem,known:Set<String> = emptySet(),aiKnown:Set<String> = emptySet()):Boolean =
        isAiCandidate(magnet,aiKnown)&&(LtxMetadata.qualified(magnet)||Btih.normalize(magnet.identity)?.let{it in known}==true)
    fun hasLtx(entry:Entry,known:Map<String,Set<String>>,verified:Set<String> = emptySet(),aiKnown:Map<String,Set<String>> = emptyMap()):Boolean {
        val key=key(entry.url)?:return false
        val qualified=aiKnown[key].orEmpty()+hashes(entry)
        return entry.magnets.any{isLtx(it,verified+known[key].orEmpty(),qualified)}||
            qualified.any{it in known[key].orEmpty()||it in verified}
    }
    fun allHashes(entry:Entry):Set<String> = entry.magnets.mapNotNull{Btih.normalize(it.identity)}.toSet()
    fun hashes(entry:Entry):Set<String> = entry.magnets.asSequence()
        .filter{isQualifiedVariant(it.variant)}
        .mapNotNull{Btih.normalize(it.identity)}.toSet()
    /** Variant presence is independent of the linked storage account and sync state. */
    fun hasQualifiedVariant(entry:Entry,known:Map<String,Set<String>>):Boolean{
        val key=key(entry.url)?:return false
        return entry.magnets.any{isQualifiedVariant(it.variant)}||known[key].orEmpty().isNotEmpty()
    }
    fun logEntry(entry:Entry,known:Map<String,Set<String>>,mirror:Y115MirrorState,where:String,ltxKnown:Map<String,Set<String>> = emptyMap(),ownership:Map<String,Set<String>> = known){
        if(!AppDiagnostics.enabled.value)return
        val key=key(entry.url)
        val id=AppDiagnostics.id(key?:entry.url)
        val now=System.currentTimeMillis()
        val rows=entry.magnets
        val knownCount=ownership[key].orEmpty().size
        AppDiagnostics.changed("cover."+where,id,"validKey" to (key!=null),"rows" to rows.size,
            "qualified" to rows.count{isQualifiedVariant(it.variant)},"owned" to rows.count{mirror.status(it.identity,now)!=null},
            "cached" to knownCount,"cachedMatched" to ownership[key].orEmpty().count{mirror.status(it,now)!=null},"variantBadge" to hasQualifiedVariant(entry,known),"ownedBadge" to isOwned(entry,ownership,mirror,now),
            "ltxRows" to rows.count{isLtx(it,mirror.ltxHashes,known[key].orEmpty())},"ltxCached" to ltxKnown[key].orEmpty().count{it in (known[key].orEmpty()+hashes(entry))},"ltxBadge" to hasLtx(entry,ltxKnown,mirror.ltxHashes,known),
            "live" to mirror.live)
        if(where=="detail")rows.take(100).forEach{magnet->
            val match=mirror.match(magnet.identity,now)
            AppDiagnostics.changed("magnet.detail",id+":"+AppDiagnostics.id(Btih.normalize(magnet.identity)?:magnet.identity),
                "variant" to variantReason(magnet.variant),"variantLength" to magnet.variant.length,"variantText" to variantDiagnostic(magnet.variant),
                "containsAI" to magnet.variant.contains("AI",true),"containsDecensor" to magnet.variant.contains("DECENS",true),
                "match" to match.reason,"location" to (match.status?:"none"))
        }
    }
    /** A display-only predicate shared with the green cover badge. */
    fun visibleEntries(entries:List<Entry>,hide:Boolean,known:Map<String,Set<String>>,mirror:Y115MirrorState,now:Long=System.currentTimeMillis()):List<Entry> =
        if(!hide||!mirror.enabled||!mirror.live)entries else entries.filterNot{isOwned(it,known,mirror,now)}
    fun isOwned(entry:Entry,known:Map<String,Set<String>>,mirror:Y115MirrorState,now:Long=System.currentTimeMillis()):Boolean{
        val key=key(entry.url)?:return false
        // Always use the current mirror/scope, never persist an "owned" boolean.
        return entry.magnets.any{mirror.status(it.identity,now)!=null} ||
            known[key].orEmpty().any{mirror.status(it,now)!=null}
    }
}
internal val LocalOwnershipHashes=staticCompositionLocalOf<Map<String,Set<String>>>{emptyMap()}
internal val LocalWorkMagnetHashes=staticCompositionLocalOf<Map<String,Set<String>>>{emptyMap()}
internal val LocalWorkLtxHashes=staticCompositionLocalOf<Map<String,Set<String>>>{emptyMap()}

/** Durable cache of hashes whose own magnet rows carry the required explicit variant. */
internal class WorkMagnetIndex(context:Context){
    // V1 contained unqualified hashes, so it cannot be migrated as positive evidence.
    private val prefs=context.applicationContext.getSharedPreferences("work_magnet_index_qualified_v2",Context.MODE_PRIVATE)
    private val _hashes=MutableStateFlow<Map<String,Set<String>>>(emptyMap())
    val hashes=_hashes.asStateFlow()
    private val ownershipPrefs=context.applicationContext.getSharedPreferences("work_ownership_hashes_v1",Context.MODE_PRIVATE)
    private val _ownership=MutableStateFlow<Map<String,Set<String>>>(emptyMap())
    val ownership=_ownership.asStateFlow()
    private val ltxPrefs=context.applicationContext.getSharedPreferences("work_magnet_index_ltx_v1",Context.MODE_PRIVATE)
    private val _ltxHashes=MutableStateFlow<Map<String,Set<String>>>(emptyMap())
    val ltxHashes=_ltxHashes.asStateFlow()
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
        // Existing AI-associated hashes are also valid ownership candidates, never vice versa.
        val all=result.toMutableMap()
        ownershipPrefs.all.forEach{(key,value)->
            val ids=(value as? Set<*>)?.mapNotNull{(it as? String)?.let(Btih::normalize)}.orEmpty()
            if(key.startsWith("/movie/")&&ids.isNotEmpty())all[key]=all[key].orEmpty()+ids
        }
        _ownership.value=all.toMap()
        _ltxHashes.value=ltxPrefs.all.mapNotNull{(key,value)->
            val hashes=(value as? Set<*>)?.mapNotNull{(it as? String)?.let(Btih::normalize)}?.toSet().orEmpty()
            if(key.startsWith("/movie/")&&hashes.isNotEmpty())key to hashes else null
        }.toMap()
        loaded=true
        AppDiagnostics.event("work_index.load","works" to result.size,"hashes" to result.values.sumOf{it.size})
    }
    @Synchronized fun record(entries:List<Entry>,verifiedLtx:Set<String> = emptySet()){
        load()
        val additions=mutableMapOf<String,Set<String>>()
        for(entry in entries){
            val key=WorkMagnetPolicy.key(entry.url)?:continue
            val prior=additions[key]?:_ownership.value[key].orEmpty()
            val merged=prior+WorkMagnetPolicy.allHashes(entry)
            if(merged!=prior)additions[key]=merged
        }
        if(additions.isNotEmpty()){
            val editor=ownershipPrefs.edit()
            additions.forEach{(key,hashes)->editor.putStringSet(key,hashes)}
            if(!editor.commit())AppDiagnostics.event("work_index.ownership_persist_failed")
            _ownership.value=_ownership.value+additions
        }
        val ltxChanged=HashMap<String,Set<String>>()
        for(entry in entries){
            val key=WorkMagnetPolicy.key(entry.url)?:continue
            val observed=WorkMagnetPolicy.ltxHashes(entry,verifiedLtx,_hashes.value[key].orEmpty())
            if(observed.isEmpty())continue
            val prior=ltxChanged[key]?:_ltxHashes.value[key].orEmpty()
            val merged=prior+observed
            if(merged!=prior)ltxChanged[key]=merged
        }
        if(ltxChanged.isNotEmpty()){
            val editor=ltxPrefs.edit()
            ltxChanged.forEach{(key,hashes)->editor.putStringSet(key,hashes)}
            if(!editor.commit())AppDiagnostics.event("work_index.ltx_persist_failed")
            _ltxHashes.value=_ltxHashes.value+ltxChanged
            AppDiagnostics.event("work_index.ltx_record","changed" to ltxChanged.size)
        }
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
        val persisted=editor.commit()
        if(!persisted)AppDiagnostics.event("work_index.persist_failed")
        _hashes.value=_hashes.value+changed
        AppDiagnostics.event("work_index.record","changed" to changed.size,"works" to _hashes.value.size)
    }
}
