package com.yagay.yprojectjav.catalog

import android.content.Context

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)
    fun read(key: String): List<Entry> = StoredRecords.entries(raw(key))

    private fun raw(key: String): String = runCatching { prefs.getString(key, "[]") ?: "[]" }.getOrDefault("[]")

    private fun write(key: String, value: String) {
        if (runCatching { prefs.getString(key, null) }.getOrNull() != value) {
            prefs.edit().putString(key, value).apply()
        }
    }

    private fun boolean(key:String,default:Boolean):Boolean =
        runCatching{prefs.getBoolean(key,default)}.getOrDefault(default)

    private fun integer(key:String,default:Int):Int =
        runCatching{prefs.getInt(key,default)}.getOrDefault(default)

    fun save(key: String, entries: List<Entry>) = write(key, StoredRecords.encodeEntries(entries))

    fun searchHistory(): List<String> = StoredRecords.strings(raw("searchHistory"), 30)
    fun saveSearchHistory(items: List<String>) = write("searchHistory", StoredRecords.encodeStrings(items, 30))

    fun directory(): List<NavLink> = StoredRecords.directory(raw("directory"))
    fun saveDirectory(items: List<NavLink>) = write("directory", StoredRecords.encodeDirectory(items))
    fun autoPage(): Boolean = boolean("autoPage", true)
    fun autoPage(value: Boolean) { prefs.edit().putBoolean("autoPage", value).apply() }

    fun hideOwned115():Boolean=boolean("hideOwned115",false)
    fun hideOwned115(value:Boolean){prefs.edit().putBoolean("hideOwned115",value).apply()}

    fun dynamicColors(): Boolean = boolean("dynamicColors", false)
    fun dynamicColors(value:Boolean) { prefs.edit().putBoolean("dynamicColors",value).apply() }

    fun themeMode(): Int = integer("themeMode", 0).coerceIn(0, 2)
    fun themeMode(value: Int) { prefs.edit().putInt("themeMode", value.coerceIn(0, 2)).apply() }

    fun columns(): Int = integer("columns", 1).coerceIn(1, 3)
    fun columns(value: Int) { prefs.edit().putInt("columns", value.coerceIn(1, 3)).apply() }
}
