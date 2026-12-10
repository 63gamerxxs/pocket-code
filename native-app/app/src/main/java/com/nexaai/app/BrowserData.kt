package com.nexaai.app

import android.content.Context

/** Bookmarks and history for the in-app browser, kept on the phone. */
object BrowserData {
  private fun sp(c: Context) = c.getSharedPreferences("nexa_browser", Context.MODE_PRIVATE)
  private fun read(c: Context, k: String): List<Pair<String, String>> = sp(c).getString(k, "").orEmpty().split("\n").filter { it.contains("\t") }.map { it.substringBefore("\t") to it.substringAfter("\t") }
  private fun write(c: Context, k: String, l: List<Pair<String, String>>) { sp(c).edit().putString(k, l.joinToString("\n") { it.first.replace("\t", " ").replace("\n", " ") + "\t" + it.second }).apply() }
  fun bookmarks(c: Context) = read(c, "bm")
  fun history(c: Context) = read(c, "hist")
  fun isBookmarked(c: Context, url: String) = bookmarks(c).any { it.second == url }
  fun toggle(c: Context, title: String, url: String): Boolean { val l = bookmarks(c); return if (l.any { it.second == url }) { write(c, "bm", l.filter { it.second != url }); false } else { write(c, "bm", listOf(title.ifBlank { url } to url) + l); true } }
  fun visit(c: Context, title: String, url: String) { if (!url.startsWith("http")) return; write(c, "hist", (listOf(title.ifBlank { url } to url) + history(c).filter { it.second != url }).take(300)) }
  fun clearHistory(c: Context) = sp(c).edit().remove("hist").apply()
}
