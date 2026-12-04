package com.yagay.yprojectjav.catalog

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document

/** Static inspection only. Never executes JavaScript or calls discovered endpoints. */
object ScriptInspector {
    const val MAX_FILES = 12
    const val MAX_BYTES = 512L * 1024
    private const val MAX_MATCHES = 60
    private val calls = listOf(
        "fetch" to Regex("""\bfetch\s*\(\s*['"]([^'"\r\n]{1,240})['"]"""),
        "xhr" to Regex("""\.open\s*\(\s*['"](?:GET|POST|PUT|PATCH|DELETE)['"]\s*,\s*['"]([^'"\r\n]{1,240})['"]""", RegexOption.IGNORE_CASE),
        "ajax-url" to Regex("""\burl\s*:\s*['"]([^'"\r\n]{1,240})['"]"""),
        "axios" to Regex("""\baxios\s*\.\s*(?:get|post|put|patch|delete)\s*\(\s*['"]([^'"\r\n]{1,240})['"]""")
    )
    private val safeKey = Regex("[A-Za-z_][A-Za-z0-9_.-]{0,63}")

    private val versionKeys = setOf("v", "ver", "version", "rev", "hash", "t", "ts", "timestamp", "_", "cache", "cachebust")
    private val versionValue = Regex("[A-Za-z0-9_.~-]{0,128}")

    data class ResourceDecision(val url: String?, val label: String, val status: String)

    fun resourceDecisions(doc: Document): List<ResourceDecision> =
        doc.select("script[src]").take(80).map { script ->
            val url = script.absUrl("src").toHttpUrlOrNull()
            if (url == null || !ProjectSource.isAllowed(url.toString())) {
                ResourceDecision(null, "[external or invalid]", "skipped origin")
            } else {
                val label = resourceLabel(url.toString())
                val path = url.encodedPath.lowercase()
                when {
                    path.startsWith("/cdn-cgi/") -> ResourceDecision(null, label, "skipped infrastructure")
                    !path.endsWith(".js") && !path.endsWith(".mjs") -> ResourceDecision(null, label, "skipped non-script suffix")
                    url.queryParameterNames.any { key ->
                        key.lowercase() !in versionKeys || url.queryParameterValues(key).any { value -> value == null || !versionValue.matches(value) }
                    } -> ResourceDecision(null, label, "skipped non-version query")
                    else -> ResourceDecision(url.newBuilder().fragment(null).build().toString(), label, "eligible")
                }
            }
        }

    fun scriptUrls(doc: Document): List<String> = resourceDecisions(doc).mapNotNull { it.url }
        .distinct().sortedBy { if (it.toHttpUrlOrNull()?.encodedPath?.startsWith("/scripts/") == true) 0 else 1 }
        .take(MAX_FILES)

    private fun routeFamily(address: String): String {
        val url = address.toHttpUrlOrNull() ?: return "[unresolved]"
        if (!ProjectSource.isAllowed(address)) return "[external]"
        val first = url.pathSegments.firstOrNull().orEmpty()
        return if (first.isEmpty()) "/" else "/" + (first.takeIf { safeKey.matches(it) } ?: "[redacted]") +
            if (url.pathSegments.size > 1) "/[...]" else ""
    }

    fun scan(script: String, pageUrl: String): List<String> {
        val base = pageUrl.toHttpUrlOrNull() ?: return emptyList()
        val bounded = script.take(MAX_BYTES.toInt())
        return calls.asSequence().flatMap { (kind, pattern) ->
            pattern.findAll(bounded).take(MAX_MATCHES).mapNotNull { match ->
                val literal = match.groupValues[1]
                if (!literal.startsWith("/") && !literal.startsWith("https://")) return@mapNotNull null
                val address = base.resolve(literal) ?: return@mapNotNull null
                if (!ProjectSource.isAllowed(address.toString())) return@mapNotNull null
                val keys = address.queryParameterNames.filter { safeKey.matches(it) }.sorted().take(16)
                "$kind route=" + routeFamily(address.toString()) +
                    if (keys.isEmpty()) "" else " queryKeys=" + keys.joinToString(",")
            }
        }.distinct().take(MAX_MATCHES).toList()
    }

    /** Counts syntax evidence without exporting source, request bodies or literal values.
     * These markers are file-level heuristics, not proof of executed requests or event bindings.
     */
    fun syntaxEvidence(script: String): List<String> {
        val bounded = script.take(MAX_BYTES.toInt())
        val patterns = linkedMapOf(
            "event-listener" to Regex("""\baddEventListener\s*\("""),
            "delegated-event" to Regex("""\.\s*on\s*\("""),
            "dom-id-lookup" to Regex("""\bgetElementById\s*\("""),
            "dom-selector" to Regex("""\bquerySelector(?:All)?\s*\("""),
            "fetch-call" to Regex("""\bfetch\s*\("""),
            "xhr-open" to Regex("""\.\s*open\s*\("""),
            "json-response" to Regex("""\.\s*json\s*\("""),
            "text-response" to Regex("""\.\s*text\s*\("""),
            "json-parse" to Regex("""\bJSON\s*\.\s*parse\s*\("""),
            "url-search-params" to Regex("""\bURLSearchParams\b"""),
            "url-encoding" to Regex("""\bencodeURIComponent\s*\("""),
            "form-data" to Regex("""\bFormData\b"""),
            "abort-controller" to Regex("""\bAbortController\b"""),
            "timer" to Regex("""\bsetTimeout\s*\("""),
            "storage" to Regex("""\b(?:localStorage|sessionStorage)\b"""),
            "history" to Regex("""\bhistory\s*\.\s*(?:pushState|replaceState)\s*\(""")
        )
        return patterns.mapNotNull { (name, pattern) ->
            val count = pattern.findAll(bounded).take(1001).count()
            if (count == 0) null else name + "=" + if (count > 1000) "1000+" else count.toString()
        }
    }

    fun inlineFindings(doc: Document, pageUrl: String): List<String> =
        doc.select("script:not([src])").take(12).flatMap { script ->
            scan(script.data().take(64 * 1024), pageUrl)
        }.distinct().take(MAX_MATCHES)

    fun resourceLabel(url: String): String {
        val address = url.toHttpUrlOrNull() ?: return "[invalid]"
        if (!ProjectSource.isAllowed(url)) return "[external]"
        val filename = address.pathSegments.lastOrNull().orEmpty()
        return routeFamily(url) + " file=" + (filename.takeIf { safeKey.matches(it) } ?: "[redacted]") +
            " queryKeys=" + address.queryParameterNames.filter { safeKey.matches(it) }.sorted().joinToString(",")
    }
}
