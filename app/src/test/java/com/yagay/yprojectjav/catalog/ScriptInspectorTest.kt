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
    @Test fun reportsSyntaxCountsWithoutSourceOrValues() {
        val js = """const x = document.getElementById('private-id'); x.addEventListener('input', () => fetch('/api/example?secret=value').then(r => r.json())); new URLSearchParams();"""
        val report = ScriptInspector.syntaxEvidence(js).joinToString("\n")
        assertTrue(report.contains("event-listener=1"))
        assertTrue(report.contains("dom-id-lookup=1"))
        assertTrue(report.contains("fetch-call=1"))
        assertTrue(report.contains("json-response=1"))
        assertTrue(report.contains("url-search-params=1"))
        assertFalse(report.contains("private-id"))
        assertFalse(report.contains("secret"))
    }
    @Test fun structureDistinguishesUnnamedControlsAndFormOwnership() {
        val doc = Jsoup.parse("""<form id="sample"><input id="only-id" type="search"><select name="sort"><option selected value="private-value">private-label</option><option disabled>other</option></select></form><input name="outside"><input name="associated" form="sample">""", base)
        val report = SourceInspection.inspect(doc, base)
        assertTrue(report.lines().any { "id=only-id" in it && "binding=id-only" in it && "form=form[0]" in it })
        assertTrue(report.lines().any { "name=sort" in it && "enabledOptions=1" in it && "selectedOptions=1" in it })
        assertTrue(report.lines().any { "name=outside" in it && "binding=named-outside-form" in it })
        assertTrue(report.lines().any { "name=associated" in it && "form=form[0]" in it })
        assertFalse(report.contains("private-value"))
        assertFalse(report.contains("private-label"))
    }
    @Test fun capsResourceCount() {
        val doc = Jsoup.parse((1..20).joinToString("") { """<script src="/static/s$it.js"></script>""" }, base)
        assertEquals(ScriptInspector.MAX_FILES, ScriptInspector.scriptUrls(doc).size)
    }
}
