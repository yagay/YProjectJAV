package com.yagay.yprojectjav.catalog

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** A bounded structural report; never export page text, option values, cookies or inline scripts. */
object SourceInspection {
    private val safeIdentifier = Regex("[A-Za-z0-9_.:\\[\\]-]{1,100}")
    private fun identifier(value: String) = value.takeIf { safeIdentifier.matches(it) }.orEmpty()
    private fun route(value: String): String {
        val url = value.toHttpUrlOrNull() ?: return "[unresolved]"
        if (!ProjectSource.isAllowed(value)) return "[external]"
        // Record only a route family; individual records may identify user interests.
        val first = url.pathSegments.firstOrNull().orEmpty()
        return if (first.isEmpty()) "/" else "/" + identifier(first) +
            if (url.pathSegments.size > 1) "/[...]" else ""
    }

    fun inspect(doc: Document, pageUrl: String): String = buildString {
        appendLine("YProjectJAV source structure v2")
        appendLine("route=" + route(pageUrl))
        doc.select("form").take(40).forEachIndexed { index, form ->
            appendLine("form[$index] method=" + identifier(form.attr("method").ifBlank { "get" }) +
                " action=" + route(form.absUrl("action").ifBlank { pageUrl }) +
                " id=" + identifier(form.id()))
        }
        doc.select("select, input, textarea, [role=combobox], [role=listbox], [role=slider]").filter {
            it.attr("type").lowercase() !in setOf("hidden", "password", "button", "submit", "file") &&
                it.closest("[disabled]") == null
        }.take(120).forEach { control ->
            val names = control.attributes().map { it.key }.filter { it.startsWith("data-") }.map(::identifier).filter { it.isNotBlank() }.sorted()
            val owner = control.attr("form").ifBlank { control.closest("form")?.id().orEmpty() }
            appendLine("control=" + identifier(control.tagName()) +
                " id=" + identifier(control.id()) +
                " name=" + identifier(control.attr("name")) +
                " type=" + identifier(control.attr("type")) +
                " role=" + identifier(control.attr("role")) +
                " form=" + identifier(owner) +
                " list=" + identifier(control.attr("list")) +
                " options=" + control.select("option").size +
                " multiple=" + control.hasAttr("multiple") +
                " dataKeys=" + names.joinToString(","))
            // Only report explicit endpoint attribute names and coarse route families, not parameters.
            listOf("data-url", "data-ajax-url", "data-source", "data-endpoint").forEach { key ->
                if (control.hasAttr(key)) appendLine("  $key=" + route(control.absUrl(key)))
            }
        }
        val scripts = doc.select("script[src]")
        appendLine("externalScripts=" + scripts.size)
        ScriptInspector.resourceDecisions(doc).forEach { entry -> appendLine("script=" + entry.label + " status=" + entry.status) }
        appendLine("inlineScriptCount=" + doc.select("script:not([src])").size)
        appendLine("No query values, option values, page content, credentials or script bodies included.")
    }.take(24000)
}
