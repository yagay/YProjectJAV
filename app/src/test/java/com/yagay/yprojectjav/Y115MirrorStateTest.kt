package com.yagay.yprojectjav
import org.junit.Assert.*
import org.junit.Test
class Y115MirrorStateTest {
    @Test fun historySurvivesLocationExpiryButRequiresLiveAccount(){
        val hash="a".repeat(40)
        val now=100000000L
        val row=Y115Resource("history_downloaded",1L).withLocation("history_temp",1L).withLocation("saved",now)
        val state=Y115MirrorState(snapshot=Y115Snapshot("v",mapOf(hash to row),now),live=true)
        val later=now+Y115Mirror.MAX_AGE+1
        assertEquals("saved",state.status(hash,now))
        assertEquals("history",state.status(hash,later))
        assertEquals(1,state.historyCount())
        assertNull(state.copy(live=false).status(hash,later))
        assertNull(state.copy(enabled=false).status(hash,later))
        assertNull(state.copy(snapshot=Y115Snapshot("new",emptyMap(),later)).status(hash,later))
    }
    @Test fun locationHistoryRespectsFilters(){
        val hash="b".repeat(40)
        val state=Y115MirrorState(snapshot=Y115Snapshot("v",mapOf(hash to Y115Resource("history_saved",1L)),100L),live=true)
        assertEquals("history",state.status(hash,100L))
        assertNull(state.copy(includeSaved=false).status(hash,100L))
    }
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
