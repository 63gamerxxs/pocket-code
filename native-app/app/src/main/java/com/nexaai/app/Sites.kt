package com.nexaai.app

import android.webkit.WebResourceResponse
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Sites Nexa will not open, in the built-in browser and when Nexa reads pages itself. There is no switch to turn it off.
 * Three layers: a built-in list of domains and words (adult, piracy and illegal-marketplace sites), a safe-search rule for
 * search pages, and a family DNS check (Cloudflare's family resolver answers 0.0.0.0 for adult and malware domains).
 * The DNS check needs internet and fails open when the lookup fails, so no filter is perfect. Report misses so the list can grow.
 */
object SiteBlock {
  private val domains = setOf(
    // adult
    "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "redtube.com", "youporn.com", "tube8.com", "spankbang.com", "eporner.com", "beeg.com",
    "porn.com", "brazzers.com", "onlyfans.com", "fansly.com", "chaturbate.com", "stripchat.com", "bongacams.com", "camsoda.com", "livejasmin.com",
    "myfreecams.com", "rule34.xxx", "rule34.xyz", "e-hentai.org", "exhentai.org", "nhentai.net", "hentaihaven.xxx", "hanime.tv", "erome.com", "motherless.com",
    "fapello.com", "thothub.to", "pornpics.com", "tnaflix.com", "txxx.com", "hqporner.com", "daftsex.com", "sex.com", "xxxbunker.com", "gelbooru.com", "danbooru.donmai.us",
    "literotica.com", "adultfriendfinder.com", "ashleymadison.com", "backpage.com", "skipthegames.com", "eros.com",
    // piracy
    "thepiratebay.org", "1337x.to", "rarbg.to", "yts.mx", "nyaa.si", "fitgirl-repacks.site", "kickasstorrents.to", "limetorrents.lol", "torrentz2.eu", "torrentgalaxy.to",
    "zlibrary.to", "z-lib.io", "libgen.is", "libgen.rs", "sci-hub.se", "sci-hub.st", "soap2day.to", "fmovies.to", "123movies.net", "putlocker.vip",
    // illegal marketplaces and fraud
    "silkroad6ownowfk.onion.ws", "darkfail.org", "dread.today",
  )
  private val tlds = listOf(".xxx", ".porn", ".sex", ".adult", ".sexy")
  private val hostWords = Regex("(porn|xxx|hentai|xvideos|xnxx|nsfw|camgirl|camshow|escort|sexcam|sexchat|sextube|freesex|livesex|sexvid|nudes|onlyfans|erotic)", RegexOption.IGNORE_CASE)
  private val queryWords = Regex("\\b(porn\\w*|xxx|hentai|nudes?|naked|nsfw|sex ?(video|tape|cam|chat)s?|onlyfans leak\\w*|escort\\w*|erotic\\w*|fetish\\w*)\\b", RegexOption.IGNORE_CASE)
  private val searchHosts = Regex("(^|\\.)(google\\.[a-z.]+|bing\\.com|duckduckgo\\.com|yahoo\\.com|brave\\.com|ecosia\\.org|yandex\\.[a-z]+)$")

  private val cache = ConcurrentHashMap<String, Pair<Long, Boolean>>()
  private val http = OkHttpClient.Builder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS).build()
  private const val MSG = "Nexa does not open this kind of site (adult, illegal or unsafe content)."

  private fun hostOf(url: String): String? = try { android.net.Uri.parse(url).host?.lowercase()?.removePrefix("www.") } catch (e: Exception) { null }

  /** Local rules only. Fast, no network. */
  fun local(url: String): String? {
    val h = hostOf(url) ?: return null
    if (domains.any { h == it || h.endsWith(".$it") }) return MSG
    if (tlds.any { h.endsWith(it) }) return MSG
    if (hostWords.containsMatchIn(h)) return MSG
    if (searchHosts.containsMatchIn(h)) {
      val u = android.net.Uri.parse(url)
      val q = listOf("q", "p", "query", "text").mapNotNull { try { u.getQueryParameter(it) } catch (e: Exception) { null } }.joinToString(" ")
      if (queryWords.containsMatchIn(q)) return "Nexa does not search for adult or illegal content."
    }
    return null
  }

  /** Family DNS lookup. Fails open (returns false) when the network or the service does not answer. */
  private fun dns(host: String): Boolean {
    val now = System.currentTimeMillis()
    cache[host]?.let { if (now - it.first < 6 * 3_600_000L) return it.second }
    val blocked = try {
      http.newCall(Request.Builder().url("https://family.cloudflare-dns.com/dns-query?name=" + java.net.URLEncoder.encode(host, "UTF-8") + "&type=A").header("accept", "application/dns-json").build()).execute().use { r ->
        if (!r.isSuccessful) return false
        val a = JSONObject(r.body?.string() ?: return false).optJSONArray("Answer")
        a != null && (0 until a.length()).any { a.getJSONObject(it).optString("data") == "0.0.0.0" }
      }
    } catch (e: Exception) { return false }
    cache[host] = now to blocked
    if (cache.size > 2000) cache.clear()
    return blocked
  }

  /** Reason the address is refused, or null. Do not call on the main thread. */
  fun check(url: String): String? {
    local(url)?.let { return it }
    val h = hostOf(url) ?: return null
    if (h == "localhost" || h.matches(Regex("[0-9.]+")) || h.contains(':')) return null
    return if (dns(h)) MSG else null
  }

  /** A plain page shown in place of a blocked site. */
  fun page(reason: String): WebResourceResponse {
    val html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{font-family:sans-serif;background:#1E1E1E;color:#E0E0E0;display:flex;align-items:center;justify-content:center;height:100vh;margin:0;text-align:center}div{max-width:300px;padding:24px}p{color:#A0A0A0;line-height:1.5}</style></head><body><div><h2>Blocked</h2><p>" +
      reason.replace("<", "&lt;") + "</p></div></body></html>"
    return WebResourceResponse("text/html", "utf-8", 403, "Blocked", mapOf("Cache-Control" to "no-store"), html.byteInputStream())
  }

  /** Adds safe search to a search address that Nexa builds. */
  fun safeSearch(url: String): String = when {
    url.startsWith("https://www.google.com/search?") -> "$url&safe=active"
    url.startsWith("https://duckduckgo.com/?") -> "$url&kp=1"
    else -> url
  }
}
