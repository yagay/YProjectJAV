package com.yagay.yprojectjav.catalog

/** A pending forward navigation has not yet committed a history entry. */
internal fun shouldCancelNavigation(visible: String?, target: String, append: Boolean, remember: Boolean): Boolean =
    visible != null && visible != target && !append && remember

/** Refresh the displayed page, not a failed forward navigation. */
internal fun refreshAddress(root: String, visible: String?, target: String, home: String): String =
    root.ifBlank { visible.orEmpty().ifBlank { target.ifBlank { home } } }
