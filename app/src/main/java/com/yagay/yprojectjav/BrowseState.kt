package com.yagay.yprojectjav

import com.yagay.yprojectjav.catalog.CatalogPage
import com.yagay.yprojectjav.catalog.Entry
import com.yagay.yprojectjav.catalog.NavLink

data class BrowseState(
    val page: CatalogPage? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val target: String = "",
    val favorites: List<Entry> = emptyList(),
    val history: List<Entry> = emptyList(),
    val columns: Int = 2,
    val diagnostics: List<String> = emptyList(),
    val canBack: Boolean = false,
    val directory: List<NavLink> = emptyList(),
    val browseRoot: String = "",
    val searchHistory: List<String> = emptyList(),
    val autoPage: Boolean = true,
    val appendLoading: Boolean = false,
    val autoAppendBlocked: Boolean = false,
    val themeMode: Int = 0,
    val scriptLoading: Boolean = false,
    val scriptReport: String = "",
    val pendingNavigation: Boolean = false,
    val cacheClearing: Boolean = false,
    val cacheMessage: String? = null,
    val networkValidated: Boolean? = null,
    val dynamicColors: Boolean = false,
    val hideOwned115:Boolean=false
)
