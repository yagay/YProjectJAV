package com.yagay.yprojectjav.catalog

/** A pending forward navigation has not yet committed a history entry. */
internal fun shouldCancelNavigation(visible: String?, target: String, append: Boolean, remember: Boolean): Boolean =
    visible != null && visible != target && !append && remember

/** Refresh the displayed page, not a failed forward navigation. */
internal fun refreshAddress(root: String, visible: String?, target: String, home: String): String =
    root.ifBlank { visible.orEmpty().ifBlank { target.ifBlank { home } } }

/** A completed request may be refreshed, but an identical in-flight request is retained. */
internal fun isDuplicateLoad(loading: Boolean, currentTarget: String, requestedTarget: String): Boolean =
    loading && currentTarget == requestedTarget

/** A retry retains the exact original destination and navigation intent. */
internal data class LoadIntent(val url: String, val append: Boolean, val remember: Boolean, val refresh: Boolean) {
    fun forRetry(): LoadIntent = copy(refresh = true)
}

internal fun connectionNotice(validated: Boolean?, failed: Boolean): String? = when {
    validated == false -> "当前网络尚未通过系统连接验证，请检查网络。"
    validated == true && failed -> "系统网络可用，可以手动重试。"
    else -> null
}

/** Refresh the root without throwing away the already visited continuation in this session.
 * The newly fetched root is authoritative for its own entries; the retained tail is not re-fetched.
 */
internal fun retainLoadedTail(fresh:CatalogPage,previous:CatalogPage,previousRootEntries:Set<String>):CatalogPage {
    if(fresh.detail!=null||previous.detail!=null||previousRootEntries.isEmpty()||
        !sameListing(fresh.url,previous.url))return fresh
    val tail=previous.entries.filterNot{it.url in previousRootEntries}
    if(tail.isEmpty())return fresh
    val links=(fresh.navigation+previous.navigation).distinctBy{it.url}
    return fresh.copy(
        entries=(fresh.entries+tail).distinctBy{it.url},
        next=previous.next,
        navigation=links,
        groups=links.groupBy{ProjectSource.groupOf(it.url)?:"其他"}.map{(label,group)->NavGroup(label,group)}
    )
}

/** Prepare navigation bookkeeping without changing the committed page.
 * The caller publishes this only when the request has completed successfully.
 */
internal fun visitedAfterLoad(previous:Set<String>,requested:String,returned:String,append:Boolean,preserveTail:Boolean):Set<String> =
    (if(append||preserveTail)previous else emptySet()) + requested + returned

internal fun pushNavigationHistory(remember:Boolean,append:Boolean,previous:String?,returned:String):Boolean =
    remember&&!append&&previous!=null&&previous!=returned
