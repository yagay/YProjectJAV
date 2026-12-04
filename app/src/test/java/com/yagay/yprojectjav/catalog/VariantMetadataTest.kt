
package com.yagay.yprojectjav.catalog

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class VariantMetadataTest {
    private val a="a".repeat(40)
    private val b="b".repeat(40)
    private fun link(hash:String)="<a href='magnet:?xt=urn:btih:$hash'>Open</a>"
    private fun parse(html:String)=MagnetParser.parse(Jsoup.parseBodyFragment(html).body())
    @Test fun standaloneLabelsInSiblingContainers(){
        val rows=parse("<div class='video-item'><div>${link(a)}<span>[AI DECENSORED]</span></div><div>${link(b)}<span>Original</span></div></div>")
        assertEquals(2,rows.size)
        assertEquals(VariantMetadata.LABEL,rows.first().variant)
        assertFalse(VariantMetadata.qualified(rows.last().variant))
    }
    @Test fun explicitAttributesAndNestedLabels(){
        assertEquals(VariantMetadata.LABEL,parse("<div class='magnet-row'>${link(a)}<span aria-label='AI DECENSONRED'></span></div>").single().variant)
        assertEquals(VariantMetadata.LABEL,parse("<table><tr><td>${link(a)}</td><td><span>AI</span> <b>DECENSORED</b></td></tr></table>").single().variant)
    }
    @Test fun duplicateObservationsKeepQualifiedMetadata(){
        val rows=parse("<div class='magnet-row' data-variant='Original'>${link(a)}</div><div class='magnet-row' data-variant='AI DECENSORED'>${link(a)}</div>")
        assertEquals(VariantMetadata.LABEL,rows.single().variant)
    }
    @Test fun neverBorrowFromOtherRowsOrTitles(){
        val rows=parse("<div class='video-item'><h3>AI DECENSORED</h3><div>${link(a)}</div><div>${link(b)}</div></div>")
        assertTrue(rows.none{VariantMetadata.qualified(it.variant)})
        assertFalse(VariantMetadata.qualified("NOT AI DECENSORED"))
    }
}
