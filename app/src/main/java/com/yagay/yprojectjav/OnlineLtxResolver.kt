package com.yagay.yprojectjav

import android.content.Context
import com.yagay.yprojectjav.catalog.Btih
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** A confirmed positive or verified negative is permanent; an unavailable result expires. */
internal class OnlineLtxResolver(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("online_ltx_hash_v1",Context.MODE_PRIVATE)
    private val fastGate=Semaphore(12)
    private val circuit=OnlineLtxCircuit()
    private val client=OkHttpClient.Builder()
        .connectTimeout(3,TimeUnit.SECONDS).readTimeout(15,TimeUnit.SECONDS)
        .callTimeout(18,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).build()

    fun cached(hash:String):Boolean?=when(prefs.getLong(hash,0L)){1L->true;2L->false;else->null}
    fun retryLater(hash:String,now:Long=System.currentTimeMillis()):Boolean {
        val value=prefs.getLong(hash,0L)
        return value>2L && now-value in 0 until RETRY_MS
    }
    private suspend fun save(hash:String,value:Long)=withContext(Dispatchers.IO){
        if(cached(hash)==null){
            if(value==1L||value==2L) {
                if(!prefs.edit().putLong(hash,value).commit())AppDiagnostics.event("ltx.cache_write_failed")
            } else prefs.edit().putLong(hash,value).apply()
        }
    }

    /** Independent fast cache tier. First hash-verified result wins; cancel redundant requests. */
    suspend fun fast(hash:String):Boolean? {
        cached(hash)?.let{return it}
        val upper=hash.uppercase(Locale.ROOT)
        val sources=listOf(
            "itorrents" to "https://itorrents.net/torrent/$upper.torrent",
            "torrage" to "https://torrage.info/torrent.php?h=$upper",
            "btcache" to "https://btcache.me/torrent/$upper"
        )
        val hit=coroutineScope{
            val results=Channel<Boolean?>(sources.size)
            val jobs=sources.map{(name,url)->launch{
                val result=fastGate.withPermit{
                    lookup(name,Request.Builder().url(url).get().build(),3L){TorrentLtxEvidence.inspect(it,hash)}
                }
                results.send(result)
            }}
            var found:Boolean?=null
            try{
                repeat(sources.size){
                    if(found==null)found=results.receive()
                }
                found
            }finally{jobs.forEach{it.cancel()};results.cancel()}
        }
        if(hit!=null)save(hash,if(hit)1L else 2L)
        return hit
    }

    /** Slower realtime service, scheduled separately. Unverified negatives only suppress retries temporarily. */
    suspend fun slow(hash:String):Boolean? {
        cached(hash)?.let{return it}
        if(retryLater(hash))return null
        if(circuit.blocked("torrent_metadata",android.os.SystemClock.elapsedRealtime()))return null
        val body=JSONObject().put("query","magnet:?xt=urn:btih:$hash").toString().toRequestBody("application/json".toMediaType())
        val hit=lookup("torrent_metadata",Request.Builder().url("https://torrentmeta.fly.dev/").post(body).build(),18L){
            OnlineLtxResponse.inspect(it,hash)
        }
        save(hash,if(hit==true)1L else System.currentTimeMillis())
        return hit
    }

    private suspend fun lookup(source:String,request:Request,seconds:Long,inspect:(ByteArray)->Boolean?):Boolean? {
        val start=android.os.SystemClock.elapsedRealtime()
        if(circuit.blocked(source,start))return null
        val response=fetch(request,seconds)
        val result=response.data?.let{runCatching{inspect(it)}.getOrNull()}
        val bad=response.code==429||response.code==403||response.code==401||response.code in 500..599||response.error=="timeout"||response.error=="network"||
            (source=="torrent_metadata"&&((response.code in 200..299&&result==null)||response.code in listOf(400,404,405)))
        if(circuit.finish(source,bad,android.os.SystemClock.elapsedRealtime()))AppDiagnostics.event("ltx.circuit_open","source" to source,"seconds" to 120)
        AppDiagnostics.event("ltx.online","source" to source,"http" to response.code,
            "ms" to (android.os.SystemClock.elapsedRealtime()-start),
            "reason" to (response.error?:if(result==null&&response.code in 200..299)"invalid_or_missing_metadata" else "response"),
            "result" to when(result){true->"ltx";false->"negative";null->"unavailable"})
        return result
    }
    private data class Reply(val code:Int=0,val data:ByteArray?=null,val error:String?=null)
    private suspend fun fetch(request:Request,seconds:Long):Reply=suspendCancellableCoroutine{cont->
        val call=client.newCall(request)
        call.timeout().timeout(seconds,TimeUnit.SECONDS)
        cont.invokeOnCancellation{call.cancel()}
        call.enqueue(object:Callback{
            override fun onFailure(call:Call,e:IOException){
                if(cont.isActive)cont.resume(Reply(error=if(e is java.io.InterruptedIOException)"timeout" else "network"))
            }
            override fun onResponse(call:Call,response:Response){
                val reply=try{response.use{r->
                    if(!r.isSuccessful)return@use Reply(r.code,error="http")
                    val b=r.body?:return@use Reply(r.code,error="empty")
                    if(b.contentLength()>MAX_BYTES)return@use Reply(r.code,error="oversize")
                    val buffer=b.source()
                    if(buffer.request(MAX_BYTES+1))return@use Reply(r.code,error="oversize")
                    Reply(r.code,buffer.readByteArray())
                }}catch(e:IOException){Reply(response.code,error=if(e is java.io.InterruptedIOException)"timeout" else "network")}
                if(cont.isActive)cont.resume(reply)
            }
        })
    }
    companion object{
        private const val MAX_BYTES=5L*1024*1024
        private const val RETRY_MS=24L*60*60*1000
    }
}

/** Do not trip on ordinary cache misses. Rate limits and repeated transport/service failures cool down per source. */
internal class OnlineLtxCircuit {
    private data class State(val failures:Int=0,val until:Long=0L)
    private val states=HashMap<String,State>()
    @Synchronized fun blocked(source:String,now:Long)=states[source]?.until?.let{it>now}==true
    @Synchronized fun finish(source:String,bad:Boolean,now:Long):Boolean{
        val old=states[source]?:State()
        if(old.until>now)return false
        val count=if(bad)(if(old.until>0L)0 else old.failures)+1 else 0
        states[source]=if(count>=3)State(0,now+120_000L) else State(count)
        return count>=3
    }
}

internal fun ltxName(value:String)=Normalizer.normalize(value,Normalizer.Form.NFKC).contains("LTX",ignoreCase=true)

/** The online API must echo the requested hash. Only name/path fields are inspected. */
internal object OnlineLtxResponse{
    fun inspect(bytes:ByteArray,hash:String):Boolean?=runCatching{
        val data=JSONObject(bytes.toString(Charsets.UTF_8)).optJSONObject("data")?:return null
        if(Btih.normalize(data.optString("infoHash"))!=hash)return null
        val name=data.optString("name")
        val files=data.optJSONArray("files")
        if(ltxName(name))return true
        if(files==null||files.length() !in 1..5000)return null
        for(i in 0 until files.length()){
            val file=files.optJSONObject(i)?:return null
            if(ltxName(file.optString("name"))||ltxName(file.optString("path")))return true
        }
        false
    }.getOrNull()
}

/** Strict bounded bencode reader; verifies SHA-1 over the exact info dictionary bytes. */
internal object TorrentLtxEvidence{
    fun inspect(bytes:ByteArray,hash:String):Boolean?=runCatching{
        require(bytes.size in 2..5*1024*1024)
        val p=Reader(bytes)
        require(p.take()==100)
        var found:Boolean?=null
        while(p.peek()!=101){
            val key=p.string()
            if(key=="info"){
                require(found==null)
                val start=p.pos
                val names=p.info()
                val digest=MessageDigest.getInstance("SHA-1").apply{update(bytes,start,p.pos-start)}
                    .digest().joinToString(""){"%02x".format(Locale.ROOT,it.toInt() and 255)}
                require(digest==hash && names.isNotEmpty())
                found=names.any(::ltxName)
            }else p.skip(1)
        }
        p.take()
        require(p.pos==bytes.size)
        found
    }.getOrNull()
    private class Reader(val data:ByteArray){
        var pos=0
        fun peek():Int{require(pos<data.size);return data[pos].toInt() and 255}
        fun take():Int=peek().also{pos++}
        private fun length():Int{
            var n=0;var digits=0
            while(peek()!=58){val v=take()-48;require(v in 0..9&&digits++<9);require(n<=(data.size-v)/10);n=n*10+v}
            take();require(digits>0&&n<=data.size-pos);return n
        }
        fun string():String{val n=length();require(n<=65536);return String(data,pos,n,Charsets.UTF_8).also{pos+=n}}
        private fun path(names:MutableList<String>){
            require(take()==108)
            while(peek()!=101){require(names.size<30000);names.add(string())}
            take()
        }
        fun info():List<String>{
            require(take()==100)
            val names=ArrayList<String>()
            var complete=false
            while(peek()!=101){
                when(string()){
                    "name","name.utf-8"->names.add(string())
                    "length"->{skip(1);complete=true}
                    "files"->{
                        require(take()==108)
                        var count=0
                        while(peek()!=101){
                            require(count++<5000&&take()==100)
                            while(peek()!=101){when(string()){"path","path.utf-8"->path(names);else->skip(2)}}
                            take()
                        }
                        take();complete=count>0
                    }
                    else->skip(1)
                }
            }
            take();require(complete)
            return names
        }
        fun skip(depth:Int){
            require(depth<=64)
            when(peek()){
                100->{take();while(peek()!=101){val n=length();pos+=n;skip(depth+1)};take()}
                108->{take();while(peek()!=101)skip(depth+1);take()}
                105->{take();if(peek()==45)take();var count=0;while(peek()!=101){require(take() in 48..57&&count++<24)};require(count>0);take()}
                in 48..57->{val n=length();pos+=n}
                else->error("Invalid metadata")
            }
        }
    }
}
