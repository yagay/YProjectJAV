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
    private fun magnet(id:String,variant:String="",name:String="")=MagnetItem("magnet:?xt=urn:btih:"+id,"urn:btih:"+id,name,variant=variant)

    @Test fun ownershipAndAiUseSeparateHashes(){
        val mixed=entry.copy(magnets=listOf(magnet(hash),magnet(other,"AI DECENSORED")))
        assertEquals(setOf(hash,other),WorkMagnetPolicy.allHashes(mixed))
        assertTrue(WorkMagnetPolicy.isOwned(mixed,emptyMap(),live,now))
        assertEquals(setOf(other),WorkMagnetPolicy.hashes(mixed))
        val matched=entry.copy(magnets=listOf(magnet(hash,"AI DECENSORED"),magnet(other)))
        assertTrue(WorkMagnetPolicy.isOwned(matched,emptyMap(),live,now))
        assertEquals(setOf(hash),WorkMagnetPolicy.hashes(matched))
        assertFalse(WorkMagnetPolicy.isOwned(entry,emptyMap(),live,now))
    }
    @Test fun ordinaryHistoryWorksOnBareCoverWithoutCreatingAiEvidence(){
        val detail=entry.copy(magnets=listOf(magnet(hash)))
        val cache=mapOf("/movie/example" to WorkMagnetPolicy.allHashes(detail))
        val history=live.copy(snapshot=live.snapshot.copy(entries=mapOf(hash to Y115Resource("history_downloaded",1L))))
        assertTrue(WorkMagnetPolicy.isOwned(entry,cache,history,now))
        assertTrue(WorkMagnetPolicy.visibleEntries(listOf(entry),true,cache,history,now).isEmpty())
        assertTrue(WorkMagnetPolicy.hashes(detail).isEmpty())
        assertTrue(WorkMagnetPolicy.onlineLtxCandidates(detail).isEmpty())
        assertFalse(WorkMagnetPolicy.hasLtx(detail,emptyMap(),setOf(hash)))
    }
    @Test fun onlyExplicitVariantQualifies(){
        assertTrue(WorkMagnetPolicy.isQualifiedVariant(" ai   decensored "))
        assertTrue(WorkMagnetPolicy.isQualifiedVariant("1080p · AI DECENSORED"))
        assertFalse(WorkMagnetPolicy.isQualifiedVariant("NOT AI DECENSORED"))
        assertFalse(WorkMagnetPolicy.isQualifiedVariant("DECENSORED"))
        assertTrue(WorkMagnetPolicy.isOwned(entry.copy(magnets=listOf(magnet(hash,name="AI DECENSORED"))),emptyMap(),live,now))
    }
    @Test fun detailAssociationWorksForCardWithoutMagnets(){
        val cached=mapOf("/movie/example" to WorkMagnetPolicy.hashes(entry.copy(magnets=listOf(magnet(hash,"AI DECENSORED")))))
        assertTrue(WorkMagnetPolicy.isOwned(entry,cached,live,now))
        assertTrue(WorkMagnetPolicy.isOwned(entry.copy(url="https://www.projectjav.com/movie/example/"),cached,live,now))
        assertFalse(WorkMagnetPolicy.isOwned(entry.copy(url="https://projectjav.com/movie/other"),cached,live,now))
        assertFalse(WorkMagnetPolicy.isOwned(entry.copy(url="https://example.org/movie/example"),cached,live,now))
    }
    @Test fun cachedUnownedVariantDoesNotBlockOrdinaryOwnedHash(){
        val cached=mapOf("/movie/example" to setOf(other))
        assertTrue(WorkMagnetPolicy.isOwned(entry.copy(magnets=listOf(magnet(hash))),cached,live,now))
    }
    @Test fun currentMirrorAndScopeControlBadge(){
        val cached=mapOf("/movie/example" to setOf(hash))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,live.copy(live=false),now))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,live.copy(snapshot=live.snapshot.copy(entries=emptyMap())),now))
        val played=live.copy(snapshot=live.snapshot.copy(entries=mapOf(hash to Y115Resource("played",now))))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,played.copy(includePlayed=false),now))
        assertFalse(WorkMagnetPolicy.isOwned(entry,cached,live,now+Y115Mirror.MAX_AGE+1))
    }
    @Test fun variantBadgeDoesNotRequireOwnedResource(){
        val variantEntry=entry.copy(magnets=listOf(magnet(other,"AI DECENSORED")))
        assertTrue(WorkMagnetPolicy.hasQualifiedVariant(variantEntry,emptyMap()))
        assertFalse(WorkMagnetPolicy.isOwned(variantEntry,emptyMap(),live,now))
        assertFalse(WorkMagnetPolicy.hasQualifiedVariant(entry.copy(magnets=listOf(magnet(hash))),emptyMap()))
    }
    @Test fun cachedVariantBadgeSurvivesWithoutLiveOwnership(){
        val known=mapOf("/movie/example" to setOf(other))
        assertTrue(WorkMagnetPolicy.hasQualifiedVariant(entry,known))
        assertFalse(WorkMagnetPolicy.isOwned(entry,known,live.copy(live=false),now))
        assertFalse(WorkMagnetPolicy.hasQualifiedVariant(entry.copy(url="https://projectjav.com/movie/other"),known))
    }
    @Test fun alternateExplicitSpellingAndUnicodeSpacesQualify(){
        assertTrue(WorkMagnetPolicy.isQualifiedVariant("AI DECENSONRED"))
        assertTrue(WorkMagnetPolicy.isQualifiedVariant("ＡＩ\u00a0DECENSORED"))
        assertTrue(WorkMagnetPolicy.isQualifiedVariant("AI\u200b DECENSORED"))
        assertFalse(WorkMagnetPolicy.isQualifiedVariant("NOT AI DECENSORED"))
        val row=magnet(hash,"AI DECENSONRED")
        assertTrue(WorkMagnetPolicy.rowStatus(row,live,now).qualifiedOwned)
        assertTrue(WorkMagnetPolicy.isOwned(entry.copy(magnets=listOf(row)),emptyMap(),live,now))
    }
    @Test fun sameHashMergePreservesExplicitVariant(){
        val merged=WorkMagnetPolicy.mergeMagnetRows(listOf(magnet(hash)),listOf(magnet(hash,"AI DECENSONRED"),magnet(other)))
        assertEquals(2,merged.size)
        assertTrue(WorkMagnetPolicy.isOwned(entry.copy(magnets=merged),emptyMap(),live,now))
    }
    @Test fun cachedMetadataUsedByBothRowAndCoverAfterRefresh(){
        val fresh=entry.copy(magnets=listOf(magnet(hash)))
        val known=mapOf("/movie/example" to setOf(hash))
        assertTrue(WorkMagnetPolicy.rowStatus(fresh.magnets.single(),live,now,known.getValue("/movie/example")).qualifiedOwned)
        assertTrue(WorkMagnetPolicy.hasQualifiedVariant(fresh,known))
        assertTrue(WorkMagnetPolicy.isOwned(fresh,known,live,now))
        assertFalse(WorkMagnetPolicy.isOwned(fresh,known,live.copy(live=false),now))
    }
    @Test fun hideOwnedUsesExactlyTheBadgePredicate(){
        val owned=entry.copy(magnets=listOf(magnet(hash,"AI DECENSORED")))
        val unknown=entry.copy(url="https://projectjav.com/movie/unknown",magnets=listOf(magnet(other,"AI DECENSORED")))
        val list=listOf(owned,unknown)
        assertEquals(listOf(unknown),WorkMagnetPolicy.visibleEntries(list,true,emptyMap(),live,now))
        assertEquals(list,WorkMagnetPolicy.visibleEntries(list,false,emptyMap(),live,now))
        assertEquals(list,WorkMagnetPolicy.visibleEntries(list,true,emptyMap(),live.copy(live=false),now))
        assertEquals(list,WorkMagnetPolicy.visibleEntries(list,true,emptyMap(),live,now+Y115Mirror.MAX_AGE+1))
    }
    @Test fun onlineLtxOnlyRequestsExplicitAiDecensoredHashes(){
        val mixed=entry.copy(magnets=listOf(magnet(hash,"AI DECENSORED"),magnet(other)))
        assertEquals(listOf(hash),WorkMagnetPolicy.onlineLtxCandidates(mixed))
        assertTrue(WorkMagnetPolicy.onlineLtxCandidates(entry.copy(magnets=listOf(magnet(other,"1080p",name="AI DECENSORED")))).isEmpty())
    }
    @Test fun ltxAndAiMustBelongToSameMagnet(){
        val mixed=entry.copy(magnets=listOf(magnet(hash,"AI DECENSORED"),magnet(other,name="LTX")))
        assertFalse(WorkMagnetPolicy.hasLtx(mixed,mapOf("/movie/example" to setOf(other))))
        assertFalse(WorkMagnetPolicy.hasLtx(mixed,emptyMap(),setOf(other)))
        assertTrue(WorkMagnetPolicy.hasLtx(mixed,emptyMap(),setOf(hash)))
        assertFalse(WorkMagnetPolicy.isLtx(mixed.magnets[1],setOf(other)))
    }
    @Test fun previouslyObservedAiHashRetainsQualification(){
        val fresh=entry.copy(magnets=listOf(magnet(hash),magnet(other)))
        val known=mapOf("/movie/example" to setOf(hash))
        assertEquals(listOf(hash),WorkMagnetPolicy.onlineLtxCandidates(fresh,known.getValue("/movie/example")))
        assertTrue(WorkMagnetPolicy.hasLtx(fresh,emptyMap(),setOf(hash),known))
        assertFalse(WorkMagnetPolicy.hasLtx(fresh,emptyMap(),setOf(other),known))
        assertTrue(WorkMagnetPolicy.hasLtx(entry,mapOf("/movie/example" to setOf(hash)),emptySet(),known))
    }
}
