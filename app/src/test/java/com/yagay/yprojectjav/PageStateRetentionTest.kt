package com.yagay.yprojectjav

import org.junit.Assert.*
import org.junit.Test

class PageStateRetentionTest {
    @Test fun transientPagesAreBounded(){
        var keys=emptyList<String>()
        repeat(100){keys=retainPageState(keys,"page:$it",32).retained}
        assertEquals(32,keys.size)
        assertEquals("page:68",keys.first())
        assertEquals("page:99",keys.last())
    }

    @Test fun fixedSectionsAreNotEvicted(){
        val result=retainPageState(listOf("tab:directory","profile:SETTINGS","page:1","page:2"),"page:3",2)
        assertEquals(listOf("page:1"),result.evicted)
        assertEquals(listOf("tab:directory","profile:SETTINGS","page:2","page:3"),result.retained)
    }

    @Test fun revisitingPageUpdatesRecency(){
        val result=retainPageState(listOf("page:1","page:2"),"page:1",2)
        assertEquals(listOf("page:2","page:1"),result.retained)
        assertTrue(result.evicted.isEmpty())
    }
}
