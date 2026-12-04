package com.yagay.yprojectjav

import com.yagay.yprojectjav.catalog.Entry
import com.yagay.yprojectjav.catalog.MagnetItem
import org.junit.Assert.*
import org.junit.Test

class WorkMagnetPolicyTest{
    private val hash="a".repeat(40)
    private val other="b".repeat(40)
    private val now=100000000L
    private val url="https://projectjav.com/movie/example"
    private val entry=Entry(url,"Example")
    private val live=Y115MirrorState(snapshot=Y115Snapshot("v",mapOf(hash to Y115Resource("temp",now)),now),live=true)

    @Test fun anyMatchingMagnetMarksWholeWork(){
        val item=entry.copy(magnets=listOf(MagnetItem("magnet:?xt=urn:btih:"+other,"urn:btih:"+other,""),MagnetItem("magnet:?xt=urn:btih:"+hash,"urn:btih:"+hash,"")))
        assertTrue(WorkMagnetPolicy.isOwned(item,emptyMap(),live,now))
        assertFalse(WorkMagnetPolicy.isOwned(entry,emptyMap(),live,now))
    }
    @Test fun detailAssociationWorksForCardWithoutMagnets(){
        val cached=mapOf("/movie/example" to setOf(hash))
        assertTrue(WorkMagnetPolicy.isOwned(entry,cached,live,now))
        assertTrue(WorkMagnetPolicy.isOwned(entry.copy(url="https://www.projectjav.com/movie/example/"),cached,live,now))
        assertFalse(WorkMagnetPolicy.isOwned(entry.copy(url="https://projectjav.com/movie/other"),cached,live,now))
        assertFalse(WorkMagnetPolicy.isOwned(entry.copy(url="https://example.org/movie/example"),cached,live,now))
    }
    @Test fun currentMirrorAndScopeControlBadge(){
        val cached=mapOf("/movie/example" to setOf(hash))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,live.copy(live=false),now))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,live.copy(snapshot=live.snapshot.copy(entries=emptyMap())),now))
        val played=live.copy(snapshot=live.snapshot.copy(entries=mapOf(hash to Y115Resource("played",now))))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,played.copy(includePlayed=false),now))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,live,now+Y115Mirror.MAX_AGE+1))
    }
}
