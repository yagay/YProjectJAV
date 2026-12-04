package com.yagay.yprojectjav.catalog

import org.junit.Assert.*
import org.junit.Test

class RetainLoadedTailTest{
    private val root="https://projectjav.com/"
    private fun entry(id:String)=Entry("https://projectjav.com/movie/"+id,id)
    private fun page(url:String,entries:List<Entry>,next:String?=null)=CatalogPage(url,entries,emptyList(),next,emptyList(),null)
    @Test fun freshRootReplacesOldRootButRetainsLoadedContinuation(){
        val a=entry("a");val b=entry("b");val c=entry("c");val d=entry("d")
        val old=page(root+"?page=2",listOf(a,b,c),root+"?page=3")
        val fresh=page(root,listOf(d,b),root+"?page=2")
        val merged=retainLoadedTail(fresh,old,setOf(a.url,b.url))
        assertEquals(listOf(d,b,c),merged.entries)
        assertEquals(old.next,merged.next)
    }
    @Test fun avoidsDuplicatesAndPreservesEndOfListing(){
        val a=entry("a");val b=entry("b")
        val old=page(root+"?page=2",listOf(a,b))
        val merged=retainLoadedTail(page(root,listOf(b),root+"?page=2"),old,setOf(a.url))
        assertEquals(listOf(b),merged.entries)
        assertNull(merged.next)
    }
    @Test fun differentSearchDoesNotReuseOldTail(){
        val a=entry("a");val b=entry("b")
        val fresh=page(root+"?searchTerm=other",listOf(a))
        assertEquals(fresh,retainLoadedTail(fresh,page(root,listOf(a,b)),setOf(a.url)))
    }
}
