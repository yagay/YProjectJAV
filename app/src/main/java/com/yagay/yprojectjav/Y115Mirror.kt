package com.yagay.yprojectjav

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.staticCompositionLocalOf
import com.yagay.yprojectjav.catalog.Btih
import org.json.JSONArray
import org.json.JSONObject

private val HISTORY=setOf("history_downloaded","history_temp","history_played","history_saved")

data class Y115Resource(val locations:Map<String,Long>){
    constructor(status:String,verifiedAt:Long):this(mapOf(status to verifiedAt))
    fun withLocation(location:String,verifiedAt:Long):Y115Resource =
        Y115Resource(locations+(location to maxOf(verifiedAt,locations[location]?:0L)))
}
data class Y115Snapshot(
    val version:String="",
    val entries:Map<String,Y115Resource> = emptyMap(),
    val syncedAt:Long=0L,
    val rebuiltAt:Long=0L
)
data class Y115MirrorState(
    val snapshot:Y115Snapshot=Y115Snapshot(),
    val live:Boolean=false,
    val syncing:Boolean=false,
    val message:String="尚未同步",
    val enabled:Boolean=true,
    val startup:Boolean=true,
    val refresh:Boolean=true,
    val resume:Boolean=true,
    val includeSaved:Boolean=true,
    val includePlayed:Boolean=true,
    val ltxHashes:Set<String> = emptySet(),
    val historySupported:Boolean=false
){
    data class Match(val status:String?,val reason:String)
    fun match(identity:String,now:Long=System.currentTimeMillis()):Match{
        if(!enabled)return Match(null,"disabled")
        if(!live)return Match(null,"not_live")
        val fresh=now-snapshot.syncedAt in 0..Y115Mirror.MAX_AGE
        val key=Btih.normalize(identity)?:return Match(null,"invalid_hash")
        val entry=snapshot.entries[key]?:return Match(null,"hash_missing")
        val allowed=listOfNotNull("saved".takeIf{includeSaved},"played".takeIf{includePlayed},"temp")
        val found=if(!fresh)null else allowed.firstOrNull{location->entry.locations[location]?.let{now-it in 0..Y115Mirror.MAX_AGE}==true}
        // A completed download proves past ownership only. Never infer a live folder from it.
        if(found==null){
            val history=entry.locations.keys.any{location->
                location in HISTORY && (location=="history_downloaded"||location.removePrefix("history_") in allowed)
            }
            if(history)return Match("history","history_matched")
            if(!fresh)return Match(null,"snapshot_expired")
        }
        return Match(found,when{
            found!=null->"matched"
            entry.locations.any{(location,time)->location in HISTORY || (location !in allowed&&now-time in 0..Y115Mirror.MAX_AGE)}->"scope_excluded"
            else->"record_expired"
        })
    }
    fun status(identity:String,now:Long=System.currentTimeMillis()):String?=match(identity,now).status
    fun historyCount():Int=snapshot.entries.values.count{resource->resource.locations.keys.any{it in HISTORY}}
    fun count(location:String,now:Long=System.currentTimeMillis()):Int = snapshot.entries.values.count { resource ->
        resource.locations[location]?.let{now-it in 0..Y115Mirror.MAX_AGE}==true
    }
}
val LocalY115Mirror=staticCompositionLocalOf{Y115MirrorState()}

/** All catalogue rows use one immutable local snapshot; never a per-row provider call. */
class Y115Mirror(context:Context){
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("y115_mirror_v1",0)
    fun initial():Y115MirrorState=Y115MirrorState(
        enabled=prefs.getBoolean("enabled",true),
        startup=prefs.getBoolean("startup",true),
        refresh=prefs.getBoolean("refresh",true),
        resume=prefs.getBoolean("resume",true),
        includeSaved=prefs.getBoolean("includeSaved",true),
        includePlayed=prefs.getBoolean("includePlayed",true),
        ltxHashes=prefs.getStringSet("confirmed_ltx_hashes",emptySet()).orEmpty().toSet()
    )
    fun preference(key:String,value:Boolean){prefs.edit().putBoolean(key,value).apply()}
    private fun read():Y115Snapshot=runCatching {
        val root=JSONObject(prefs.getString("snapshot","").orEmpty())
        // V1 discarded secondary locations. Force a fresh complete snapshot rather than guessing.
        check(root.optInt("schema")==2)
        val rows=root.getJSONArray("rows")
        val entries=HashMap<String,Y115Resource>()
        for(i in 0 until rows.length()){
            val row=rows.getJSONArray(i)
            val hash=Btih.normalize(row.getString(0))?:continue
            val status=row.getString(1)
            if(status in STATUSES){
                val verified=row.getLong(2)
                entries[hash]=entries[hash]?.withLocation(status,verified)?:Y115Resource(status,verified)
            }
        }
        Y115Snapshot(root.getString("version"),entries,prefs.getLong("synced_at",root.getLong("syncedAt")),prefs.getLong("rebuilt_at",root.optLong("rebuiltAt")))
    }.getOrDefault(Y115Snapshot())
    private fun write(snapshot:Y115Snapshot){
        val array=JSONArray()
        snapshot.entries.forEach{(hash,entry)->entry.locations.forEach{(location,verified)->array.put(JSONArray().put(hash).put(location).put(verified))}}
        val root=JSONObject().put("schema",2).put("version",snapshot.version).put("syncedAt",snapshot.syncedAt).put("rebuiltAt",snapshot.rebuiltAt).put("rows",array)
        check(prefs.edit().putString("snapshot",root.toString()).putLong("synced_at",snapshot.syncedAt).putLong("rebuilt_at",snapshot.rebuiltAt).commit()){"Cannot persist Y115 snapshot"}
    }
    private fun clear(){prefs.edit().remove("snapshot").remove("synced_at").remove("rebuilt_at").commit()}
    private fun synchronizeLtx(current:Y115MirrorState):Y115MirrorState {
        return try{
            app.contentResolver.query(LTX_URI,null,null,null,null)?.use{cursor->
                check(cursor.moveToFirst()&&cursor.getString(0).isEmpty())
                val status=cursor.getString(1)
                if(status!="ready"){
                    AppDiagnostics.event("ltx.provider","status" to status)
                    return current
                }
                val incoming=HashSet<String>()
                while(cursor.moveToNext()){
                    check(cursor.getString(1)=="ltx")
                    val hash=Btih.normalize(cursor.getString(0))?:error("Invalid LTX hash")
                    incoming.add(hash)
                    check(incoming.size<=200000)
                }
                val merged=current.ltxHashes+incoming
                if(merged!=current.ltxHashes){
                    check(prefs.edit().putStringSet("confirmed_ltx_hashes",merged).commit()){"Cannot persist LTX evidence"}
                }
                AppDiagnostics.event("ltx.sync","received" to incoming.size,"new" to (merged.size-current.ltxHashes.size),"cached" to merged.size)
                current.copy(ltxHashes=merged)
            }?:current
        }catch(e:Exception){
            // Older Y115 versions do not expose this endpoint; ownership sync must still work.
            AppDiagnostics.error("ltx.provider_unavailable",e)
            current
        }
    }
    fun synchronize(current:Y115MirrorState):Y115MirrorState=synchronizeOwnership(synchronizeLtx(current))
    private fun synchronizeOwnership(current:Y115MirrorState):Y115MirrorState{
        // Read the potentially large on-disk mirror on the caller\u0027s IO dispatcher, not during UI startup.
        val previous=if(current.snapshot.version.isBlank())current.copy(snapshot=read()) else current
        val now=System.currentTimeMillis()
        val uri=URI.buildUpon().appendQueryParameter("history","1").apply{if(previous.snapshot.version.isNotBlank())appendQueryParameter("version",previous.snapshot.version)}.build()
        return try{
            app.contentResolver.query(uri,null,null,null,null)?.use{cursor->
                check(cursor.moveToFirst()&&cursor.getString(0).isEmpty()){"Invalid snapshot header"}
                val state=cursor.getString(1)
                AppDiagnostics.event("mirror.provider","state" to (state.takeIf{it in setOf("ready","unchanged","disabled","unavailable")}?: "invalid"),"cached" to previous.snapshot.entries.size)
                val rebuilt=cursor.getLong(2)
                val version=cursor.getString(3)
                if(state=="disabled"||state=="unavailable"){
                    clear()
                    return previous.copy(snapshot=Y115Snapshot(),live=false,syncing=false,message=if(state=="disabled")"请在 Y115 → 设置 → 下载与Aria2 中授权磁力索引联动" else "Y115 尚未登录或正在初始化")
                }
                check(version.matches(Regex("[0-9a-f]{64}")))
                val snapshot=if(state=="unchanged"){
                    check(previous.snapshot.version==version)
                    previous.snapshot.copy(syncedAt=now,rebuiltAt=rebuilt)
                }else{
                    check(state=="ready")
                    val entries=HashMap<String,Y115Resource>()
                    while(cursor.moveToNext()){
                        val hash=Btih.normalize(cursor.getString(0))?:error("Invalid hash")
                        val location=cursor.getString(1)
                        val verified=cursor.getLong(2)
                        check(location in STATUSES&&cursor.getString(3)==version)
                        val prior=entries[hash]
                        entries[hash]=prior?.withLocation(location,verified)?:Y115Resource(location,verified)
                        check(entries.size<=200000){"Index too large"}
                    }
                    Y115Snapshot(version,entries,now,rebuilt)
                }
                if(state=="unchanged")check(prefs.edit().putLong("synced_at",snapshot.syncedAt).putLong("rebuilt_at",snapshot.rebuiltAt).commit())
                else write(snapshot)
                val supported=cursor.extras.getBoolean("history_supported")||snapshot.entries.values.any{r->r.locations.keys.any{it in HISTORY}}
                previous.copy(snapshot=snapshot,live=true,syncing=false,historySupported=supported,
                    message=if(supported)"已同步文件索引和下载历史" else "仅同步了文件索引，请更新 Y115 以同步下载历史")
            }?:run{AppDiagnostics.event("mirror.provider_null");previous.copy(live=false,syncing=false,message="无法读取 Y115 索引")}
        }catch(e:Exception){
            AppDiagnostics.error("mirror.error",e)
            // Keep the historical local snapshot for diagnostics, but never label an unverified account as owned.
            previous.copy(live=false,syncing=false,message="Y115 未安装、未授权或暂时不可用")
        }
    }
    companion object{
        val URI:Uri=Uri.parse("content://com.yagay.y115.magnetindex/snapshot")
        private val LTX_URI:Uri=Uri.parse("content://com.yagay.y115.magnetindex/ltx-snapshot")
        const val MAX_AGE=24L*60*60*1000
        private val STATUSES=setOf("temp","played","saved")+HISTORY
    }
}
