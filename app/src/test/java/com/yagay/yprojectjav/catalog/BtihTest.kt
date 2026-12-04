package com.yagay.yprojectjav.catalog
import org.junit.Assert.*
import org.junit.Test
class BtihTest {
    @Test fun base32AndHexMatch(){
        val hash="0000000000000000000000000000000000000000"
        assertEquals(hash,Btih.normalize("urn:btih:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"))
        assertEquals(hash,Btih.normalize("urn:btih:"+hash))
        assertEquals("ffffffffffffffffffffffffffffffffffffffff",Btih.normalize("77777777777777777777777777777777"))
    }
    @Test fun invalidAndV2DoNotMatch(){
        assertNull(Btih.normalize("urn:btmh:1220"+"a".repeat(64)))
        assertNull(Btih.normalize("not-a-hash"))
    }
}
