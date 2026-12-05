package com.yagay.yprojectjav.catalog

import org.junit.Assert.*
import org.junit.Test

class LtxMetadataTest {
    private fun item(name:String="",uri:String="magnet:?xt=urn:btih:abc",variant:String="")=MagnetItem(uri,"abc",name,variant=variant)
    @Test fun explicitFilenameTokens(){
        assertTrue(LtxMetadata.qualified(item("sample.LTX.mp4")))
        assertTrue(LtxMetadata.qualified(item("sample-ltx2.mkv")))
        assertTrue(LtxMetadata.qualified(item("sample_ＬＴＸ.mp4")))
        assertTrue(LtxMetadata.qualified(item(variant="LTX")))
        assertFalse(LtxMetadata.qualified(item("sample.ABLTX.mp4")))
    }
    @Test fun decodedDisplayNameOnly(){
        assertTrue(LtxMetadata.qualified(item(uri="magnet:?xt=urn:btih:abc&dn=sample%20LTX%20video.mp4")))
        assertFalse(LtxMetadata.qualified(item(uri="magnet:?xt=urn:btih:abc&tr=https%3A%2F%2Fexample.org%2FLTX")))
        assertFalse(LtxMetadata.qualified(item(uri="magnet:?xt=urn:btih:LTX")))
    }
}
