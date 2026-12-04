package com.yagay.yprojectjav
import org.junit.Assert.*
import org.junit.Test
class Y115MirrorStateTest {
    @Test fun onlyFreshLiveSnapshotProducesBadge(){
        val hash="0".repeat(40)
        val now=100000000L
        val state=Y115MirrorState(snapshot=Y115Snapshot("v",mapOf(hash to Y115Resource("temp",now)),now),live=true)
        assertEquals("temp",state.status("urn:btih:"+"A".repeat(32),now))
        assertNull(state.copy(live=false).status(hash,now))
        assertNull(state.copy(enabled=false).status(hash,now))
        assertNull(state.status(hash,now+Y115Mirror.MAX_AGE+1))
    }
    @Test fun scopesPreserveOtherLocationsOfSameMagnet(){
        val hash="a".repeat(40)
        val now=100000000L
        val resource=Y115Resource("temp",now).withLocation("saved",now).withLocation("played",now)
        val state=Y115MirrorState(snapshot=Y115Snapshot("v",mapOf(hash to resource),now),live=true)
        assertEquals("saved",state.status(hash,now))
        assertEquals("played",state.copy(includeSaved=false).status(hash,now))
        assertEquals("temp",state.copy(includeSaved=false,includePlayed=false).status(hash,now))
        assertEquals(1,state.count("saved",now))
        val onlyPlayed=state.copy(snapshot=state.snapshot.copy(entries=mapOf(hash to Y115Resource("played",now))))
        assertNull(onlyPlayed.copy(includePlayed=false).status(hash,now))
    }
    @Test fun expiredLocationFallsBackToFreshLocation(){
        val hash="b".repeat(40)
        val now=100000000L
        val resource=Y115Resource("saved",now-Y115Mirror.MAX_AGE-1).withLocation("temp",now)
        val state=Y115MirrorState(snapshot=Y115Snapshot("v",mapOf(hash to resource),now),live=true)
        assertEquals("temp",state.status(hash,now))
    }
}
