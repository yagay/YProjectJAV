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
