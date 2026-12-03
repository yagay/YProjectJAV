package com.yagay.yprojectjav.catalog
import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class ProjectSourceTest {
    @Test fun extractsCardsFiltersAndPage() {
        val html = """<form method="get" action="/"><label for="sort">Sort</label><select id="sort" name="sort"><option value="recent">Recent</option></select><input name="searchTerm"/></form><div class="video-item"><a href="/movie/sample-1">Sample entry</a></div><ul class="pagination"><li class="active">1</li><li><a href="/?page=2">2</a></li></ul>"""
        val p = ProjectSource.parse(Jsoup.parse(html, "https://projectjav.com/"), "https://projectjav.com/")
        assertEquals("Sample entry", p.entries.single().title)
        assertEquals("sort", p.form!!.fields.first().key)
        assertEquals("https://projectjav.com/?page=2", p.next)
    }
    @Test fun preservesCardMetadataAndSeparateForms() {
        val url = "https://projectjav.com/?sort=old&page=3"
        val html = """<form action="/"><select name="sort"><option value="new">New</option><option value="old">Old</option></select></form><form action="/"><input name="searchTerm"/></form><input id="lookup" placeholder="Lookup"/><div class="video-item"><h3><a href="/movie/sample-1">Sample entry</a></h3><a href="/movie/sample-1">2026-01-01 | 123</a><a href="/category/example">Example</a></div>"""
        val p = ProjectSource.parse(Jsoup.parse(html, url), url)
        assertEquals(2, p.forms.size)
        assertTrue(p.unmapped.contains("Lookup"))
        assertEquals("Sample entry", p.entries.single().title)
        assertTrue(p.entries.single().facts.contains("2026-01-01 | 123"))
        assertEquals("Example", p.entries.single().related.single().label)
        assertEquals(setOf("old"), p.forms.first { it.fields.any { f -> f.key == "sort" } }.fields.single().selected)
    }
    @Test fun rejectsForeignAndInsecureUrls() {
        assertFalse(ProjectSource.isAllowed("https://projectjav.com.example.org/"))
        assertFalse(ProjectSource.isAllowed("http://projectjav.com/"))
        assertFalse(ProjectSource.isAllowed("https://other.example/"))
        assertTrue(ProjectSource.isAllowed("https://projectjav.com/"))
    }
    @Test fun preservesMultipleValues() {
        val form = FilterForm("https://projectjav.com/", listOf(Filter("category", "Category", listOf(Option("One", "1"), Option("Two", "2")), true)), emptyMap())
        val url = ProjectSource().apply(form, mapOf("category" to setOf("1", "2")))
        assertTrue(url.contains("category=1"))
        assertTrue(url.contains("category=2"))
    }
}
