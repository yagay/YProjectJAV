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
}
