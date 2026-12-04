package com.yagay.yprojectjav.catalog

import android.content.Context

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)
    fun read(key: String): List<Entry> = StoredRecords.entries(raw(key))

    private fun raw(key: String): String = runCatching { prefs.getString(key, "[]") ?: "[]" }.getOrDefault("[]")

    private fun write(key: String, value: String) {
        if (raw(key) != value) prefs.edit().putString(key, value).apply()
    }

    fun save(key: String, entries: List<Entry>) = write(key, StoredRecords.encodeEntries(entries))

    fun searchHistory(): List<String> = StoredRecords.strings(raw("searchHistory"), 30)
    fun saveSearchHistory(items: List<String>) = write("searchHistory", StoredRecords.encodeStrings(items, 30))

    fun directory(): List<NavLink> = StoredRecords.directory(raw("directory"))
    fun saveDirectory(items: List<NavLink>) = write("directory", StoredRecords.encodeDirectory(items))
    fun autoPage(): Boolean = prefs.getBoolean("autoPage", true)
    fun autoPage(value: Boolean) { prefs.edit().putBoolean("autoPage", value).apply() }

    fun dynamicColors(): Boolean = prefs.getBoolean("dynamicColors", false)
    fun dynamicColors(value:Boolean) { prefs.edit().putBoolean("dynamicColors",value).apply() }

    fun themeMode(): Int = prefs.getInt("themeMode", 0).coerceIn(0, 2)
    fun themeMode(value: Int) { prefs.edit().putInt("themeMode", value.coerceIn(0, 2)).apply() }

    fun columns(): Int = prefs.getInt("columns", 1).coerceIn(1, 3)
    fun columns(value: Int) { prefs.edit().putInt("columns", value.coerceIn(1, 3)).apply() }
}
