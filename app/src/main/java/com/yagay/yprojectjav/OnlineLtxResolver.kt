package com.yagay.yprojectjav

import android.content.Context
import com.yagay.yprojectjav.catalog.Btih
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

/** Metadata only. No local DHT, cloud task submission, tracker requests or media download. */
internal class OnlineLtxResolver(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("online_ltx_hash_v1",Context.MODE_PRIVATE)
    private val gate=Semaphore(2)
    private val client=OkHttpClient.Builder()
        .connectTimeout(4,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS)
        .callTimeout(30,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).build()

    suspend fun resolve(identity:String):Boolean=gate.withPermit {
        val hash=Btih.normalize(identity)?:return@withPermit false
        val cached=prefs.getLong(hash,0)
        if(cached==1L)return@withPermit true
        if(cached==2L)return@withPermit false
        if(cached>2L && System.currentTimeMillis()-cached in 0 until RETRY_MS)return@withPermit false
        val result=try{
            val torrent=request(Request.Builder().url("https://itorrents.net/torrent/"+hash.uppercase(Locale.ROOT)+".torrent").get().build(),4)
            val fast=torrent?.let{TorrentLtxEvidence.inspect(it,hash)}
            if(fast!=null) {
                AppDiagnostics.event("ltx.online","source" to "itorrents","result" to if(fast)"ltx" else "negative")
                if(fast)1L else 2L
            } else {
                val body=JSONObject().put("query",hash).toString().toRequestBody("application/json".toMediaType())
                val data=request(Request.Builder().url("https://torrentmeta.fly.dev/").post(body).build(),30)
                val hit=data?.let{OnlineLtxResponse.inspect(it,hash)}
                AppDiagnostics.event("ltx.online","source" to "torrent_metadata","result" to when(hit){true->"ltx";false->"negative";null->"unavailable"})
                if(hit==true)1L else System.currentTimeMillis()
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){AppDiagnostics.error("ltx.online_error",e);System.currentTimeMillis()}
        // Confirmed positives survive restarts; only exact hash-verified negatives are permanent.
        withContext(Dispatchers.IO){prefs.edit().putLong(hash,result).commit()}
        result==1L
    }
    private suspend fun request(request:Request,seconds:Long):ByteArray?=suspendCancellableCoroutine{cont->
        val call=client.newCall(request)
        call.timeout().timeout(seconds,TimeUnit.SECONDS)
        cont.invokeOnCancellation{call.cancel()}
        call.enqueue(object:Callback{
            override fun onFailure(call:Call,e:IOException){if(cont.isActive)cont.resume(null)}
            override fun onResponse(call:Call,response:Response){
                val data=runCatching{response.use{r->
                    if(!r.isSuccessful)return@use null
                    val b=r.body?:return@use null
                    if(b.contentLength()>MAX_BYTES)return@use null
                    val source=b.source()
                    if(source.request(MAX_BYTES+1))return@use null
                    source.readByteArray()
                }}.getOrNull()
                if(cont.isActive)cont.resume(data)
            }
        })
    }
    companion object{
        private const val MAX_BYTES=5L*1024*1024
        private const val RETRY_MS=24L*60*60*1000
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
