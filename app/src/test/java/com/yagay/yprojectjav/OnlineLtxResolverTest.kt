package com.yagay.yprojectjav

import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest
import java.util.Locale

class OnlineLtxResolverTest {
    private fun hash(info:String)=MessageDigest.getInstance("SHA-1")
        .digest(info.toByteArray()).joinToString(""){"%02x".format(Locale.ROOT,it.toInt() and 255)}
    private fun torrent(info:String)=("d4:info"+info+"e").toByteArray()
    @Test fun verifiedNameAndHash(){
        val info="d6:lengthi5e4:name12:exampleLTX.xe"
        assertEquals(true,TorrentLtxEvidence.inspect(torrent(info),hash(info)))
        assertNull(TorrentLtxEvidence.inspect(torrent(info),"0".repeat(40)))
        val normal="d6:lengthi5e4:name9:plain.mp4e"
        assertEquals(false,TorrentLtxEvidence.inspect(torrent(normal),hash(normal)))
    }
    @Test fun nestedFilePath(){
        val info="d5:filesld6:lengthi1e4:pathl10:ltx123.mp4eee4:name4:roote"
        assertEquals(true,TorrentLtxEvidence.inspect(torrent(info),hash(info)))
    }
    @Test fun remoteResponseChecksIdentityAndNames(){
        val hash="a".repeat(40)
        val response="""{"data":{"infoHash":"$hash","name":"root","files":[{"name":"sample.mp4","path":"root/LTX/sample.mp4"}]}}"""
        assertEquals(true,OnlineLtxResponse.inspect(response.toByteArray(),hash))
        assertNull(OnlineLtxResponse.inspect(response.toByteArray(),"b".repeat(40)))
        assertNull(OnlineLtxResponse.inspect("""{"data":{"infoHash":"$hash","name":"unknown"}}""".toByteArray(),hash))
    }
    @Test fun unrelatedMetadataNeverCounts(){
        val hash="a".repeat(40)
        val response="""{"data":{"infoHash":"$hash","comment":"LTX","name":"normal","files":[{"name":"plain.mp4","path":"plain.mp4"}]}}"""
        assertEquals(false,OnlineLtxResponse.inspect(response.toByteArray(),hash))
        assertNull(TorrentLtxEvidence.inspect("not a torrent".toByteArray(),hash))
    }
    @Test fun ordinaryMissDoesNotOpenCircuit(){
        val circuit=OnlineLtxCircuit()
        repeat(10){assertFalse(circuit.finish("cache",false,it.toLong()))}
        assertFalse(circuit.blocked("cache",10))
    }
    @Test fun repeatedFailuresIsolateOnlyThatProvider(){
        val circuit=OnlineLtxCircuit()
        assertFalse(circuit.finish("a",true,100))
        assertFalse(circuit.finish("a",true,200))
        assertTrue(circuit.finish("a",true,300))
        assertTrue(circuit.blocked("a",301))
        assertFalse(circuit.blocked("b",301))
        assertFalse(circuit.blocked("a",120300))
        assertFalse(circuit.finish("a",true,120301))
        assertFalse(circuit.blocked("a",120302))
    }
    @Test fun successfulRequestResetsFailureCount(){
        val circuit=OnlineLtxCircuit()
        repeat(2){circuit.finish("a",true,it.toLong())}
        circuit.finish("a",false,3)
        assertFalse(circuit.finish("a",true,4))
        assertFalse(circuit.blocked("a",5))
    }
}
