package com.enes.liquidtube.data

import android.content.SharedPreferences

// Reads that survive a value of the wrong type under a key (an older version stored another type there, or a damaged
// or hand-edited backup was restored): the default instead of a ClassCastException at every start of the app.

fun SharedPreferences.safeGetString(key: String, def: String?): String? = runCatching { getString(key, def) }.getOrDefault(def)
fun SharedPreferences.safeGetInt(key: String, def: Int): Int = runCatching { getInt(key, def) }.getOrDefault(def)
fun SharedPreferences.safeGetLong(key: String, def: Long): Long = runCatching { getLong(key, def) }.getOrDefault(def)
fun SharedPreferences.safeGetFloat(key: String, def: Float): Float = runCatching { getFloat(key, def) }.getOrDefault(def)
fun SharedPreferences.safeGetBoolean(key: String, def: Boolean): Boolean = runCatching { getBoolean(key, def) }.getOrDefault(def)
fun SharedPreferences.safeGetStringSet(key: String, def: Set<String>?): Set<String>? = runCatching { getStringSet(key, def) }.getOrDefault(def)
