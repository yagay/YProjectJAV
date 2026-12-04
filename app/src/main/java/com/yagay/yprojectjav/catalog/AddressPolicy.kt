package com.yagay.yprojectjav.catalog

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Central address validation; document and resource host rules stay distinct. */
internal object AddressPolicy {
    private val documentHosts = setOf("projectjav.com", "www.projectjav.com")

    fun document(value: String): Boolean {
        val url = value.toHttpUrlOrNull() ?: return false
        return url.isHttps && url.host in documentHosts &&
            url.port == 443 && url.username.isEmpty() && url.password.isEmpty()
    }

    fun resource(value: String): Boolean {
        val url = value.toHttpUrlOrNull() ?: return false
        return url.isHttps && (url.host == "projectjav.com" || url.host.endsWith(".projectjav.com")) &&
            url.port == 443 && url.username.isEmpty() && url.password.isEmpty()
    }
}
