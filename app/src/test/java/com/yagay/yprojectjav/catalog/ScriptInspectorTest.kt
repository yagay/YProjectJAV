package com.yagay.yprojectjav.catalog

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class ScriptInspectorTest {
    private val base = "https://projectjav.com/"
    @Test fun limitsScriptsToQueryFreeSameSiteJs() {
        val doc = Jsoup.parse("""<script src="/static/app.js"></script><script src="/static/app.js"></script><script src="/static/version.js?token=private"></script><script src="https://example.org/app.js"></script><script src="/page"></script>""", base)
        assertEquals(listOf(base + "static/app.js"), ScriptInspector.scriptUrls(doc))
    }
    @Test fun recognizesLiteralCallsWithoutValuesOrExternalRoutes() {
        val js = """fetch('/api/lookup?q=private-value'); xhr.open('GET','/api/other?limit=20'); axios.get('https://example.org/external'); fetch(variable); const config = {url:'/api/example?term=secret'};"""
        val report = ScriptInspector.scan(js, base).joinToString("\n")
        assertTrue(report.contains("fetch route=/api/[...] queryKeys=q"))
        assertTrue(report.contains("xhr route=/api/[...] queryKeys=limit"))
        assertTrue(report.contains("ajax-url route=/api/[...] queryKeys=term"))
        assertFalse(report.contains("private-value"))
        assertFalse(report.contains("secret"))
        assertFalse(report.contains("external"))
    }
    @Test fun capsResourceCount() {
        val doc = Jsoup.parse((1..20).joinToString("") { """<script src="/static/s$it.js"></script>""" }, base)
        assertEquals(ScriptInspector.MAX_FILES, ScriptInspector.scriptUrls(doc).size)
    }
}
