package com.yagay.yprojectjav.catalog

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document

/** Static inspection only. Never executes JavaScript or calls discovered endpoints. */
object ScriptInspector {
    const val MAX_FILES = 6
    const val MAX_BYTES = 512L * 1024
    private const val MAX_MATCHES = 60
    private val calls = listOf(
        "fetch" to Regex("""\bfetch\s*\(\s*['"]([^'"\r\n]{1,240})['"]"""),
        "xhr" to Regex("""\.open\s*\(\s*['"](?:GET|POST|PUT|PATCH|DELETE)['"]\s*,\s*['"]([^'"\r\n]{1,240})['"]""", RegexOption.IGNORE_CASE),
        "ajax-url" to Regex("""\burl\s*:\s*['"]([^'"\r\n]{1,240})['"]"""),
        "axios" to Regex("""\baxios\s*\.\s*(?:get|post|put|patch|delete)\s*\(\s*['"]([^'"\r\n]{1,240})['"]""")
    )
    private val safeKey = Regex("[A-Za-z_][A-Za-z0-9_.-]{0,63}")

    fun scriptUrls(doc: Document): List<String> =
        doc.select("script[src]").mapNotNull { script ->
            val url = script.absUrl("src").toHttpUrlOrNull() ?: return@mapNotNull null
            if (!ProjectSource.isAllowed(url.toString()) || !url.encodedPath.endsWith(".js", true)) return@mapNotNull null
            // Only query-free, same-site static resource addresses. Do not forward arbitrary parameters.
            if (url.querySize != 0) return@mapNotNull null
            url.newBuilder().fragment(null).build().toString()
        }.distinct().take(MAX_FILES)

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

    fun inlineFindings(doc: Document, pageUrl: String): List<String> =
        doc.select("script:not([src])").take(12).flatMap { script ->
            scan(script.data().take(64 * 1024), pageUrl)
        }.distinct().take(MAX_MATCHES)

    fun resourceLabel(url: String): String = routeFamily(url)
}
