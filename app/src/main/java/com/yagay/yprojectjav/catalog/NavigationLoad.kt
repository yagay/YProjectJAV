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
