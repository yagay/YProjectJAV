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
    @Test fun acceptsVersionedPublicScriptsButSkipsInfrastructureAndSensitiveQueries() {
        val doc = Jsoup.parse("""<script src="/cdn-cgi/example.js"></script><script src="/scripts/app.js?v=abc123"></script><script src="/scripts/filters.mjs?version=2.0"></script><script src="/scripts/private.js?token=secret"></script>""", base)
        assertEquals(listOf(base + "scripts/app.js?v=abc123", base + "scripts/filters.mjs?version=2.0"), ScriptInspector.scriptUrls(doc))
        val report = ScriptInspector.resourceDecisions(doc).joinToString("\n") { it.label + " " + it.status }
        assertTrue(report.contains("skipped infrastructure"))
        assertTrue(report.contains("skipped non-version query"))
        assertFalse(report.contains("secret"))
        assertFalse(report.contains("abc123"))
    }
    @Test fun capsResourceCount() {
        val doc = Jsoup.parse((1..20).joinToString("") { """<script src="/static/s$it.js"></script>""" }, base)
        assertEquals(ScriptInspector.MAX_FILES, ScriptInspector.scriptUrls(doc).size)
    }
}
