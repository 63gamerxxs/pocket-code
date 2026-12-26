package com.nexaai.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Turns failures into plain sentences: what happened, and what the person can do. No codes, no stack traces. */
object Friendly {
  /** True when the phone has a connection that actually reaches the internet. */
  fun online(ctx: Context): Boolean = try {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val c = cm.getNetworkCapabilities(cm.activeNetwork)
    c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
  } catch (e: Exception) { true }

  /** A real check that the internet answers. The phone can say "connected" while nothing gets through, and the engine then reports that as a full quota. */
  fun reachable(): Boolean = try {
    val c = java.net.URL("https://cloudflare.com/cdn-cgi/trace").openConnection() as java.net.HttpURLConnection
    c.connectTimeout = 3000; c.readTimeout = 3000; c.requestMethod = "HEAD"; val ok = c.responseCode in 200..399; c.disconnect(); ok
  } catch (e: Exception) { false }

  private val netWords = Regex("(?i)enotfound|econn(refused|reset|aborted)|etimedout|ehostunreach|enetunreach|getaddrinfo|fetch failed|network (is )?(unreachable|error)|offline|unable to resolve|failed to connect|socket|timed? ?out|connection (reset|closed|refused)")

  /** A network problem, not a usage limit. Used so a missing connection is never reported as a full quota. */
  fun isNetwork(e: Throwable, online: Boolean): Boolean =
    !online || e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException ||
      e is javax.net.ssl.SSLException || netWords.containsMatchIn(e.message.orEmpty())

  private fun detail(b: String): String { val c = Api.Http.clean(b).replace(Regex("\\s+"), " ").trim(); return if (c.isBlank()) "" else " Details: " + c.take(140) }

  fun explain(e: Exception, online: Boolean, localEngine: Boolean, engineState: String): String = when {
    !online -> "There is no internet connection. Check Wi-Fi or mobile data, then send again."
    e is Api.Http && e.code == 401 -> "The provider did not accept your key. Open Settings, then Provider keys, and check or replace it." + detail(e.body)
    e is Api.Http && e.code == 402 -> "The provider says the account has no credit left. Add credit there, or switch to another model." + detail(e.body)
    e is Api.Http && e.code == 403 -> "The provider refused this request. The key may not have access to this model. Try another model." + detail(e.body)
    e is Api.Http && e.code == 404 -> "The provider does not have that model. Pick another model in the model menu." + detail(e.body)
    e is Api.Http && e.code == 408 -> "The provider took too long to answer. Send it again."
    e is Api.Http && e.code == 413 -> "This chat or file is too big for the model. Start a new chat, or use /compact to shorten it."
    e is Api.Http && e.code == 429 -> "The free usage limit is used up for now. It comes back by itself; the banner shows when."
    e is Api.Http && e.code >= 500 -> "The provider is having trouble on its side. Wait a minute and try again, or pick another model."
    e is Api.Http -> "The provider could not do that." + detail(e.body)
    localEngine && engineState != "ready" && (e is java.net.ConnectException || e is java.net.UnknownHostException) -> "Nexa's built-in engine is still starting. Wait a few seconds and send again."
    e is javax.net.ssl.SSLException -> "A secure connection could not be made. Check that your phone's date and time are correct."
    e is java.net.SocketTimeoutException -> "The provider took too long to answer. Check your connection and try again."
    e is java.net.UnknownHostException || e is java.net.ConnectException -> "Nexa could not reach the provider. Check your connection and try again."
    e is org.json.JSONException -> "The provider sent back something Nexa could not read. Try again, or pick another model."
    e is java.io.IOException && netWords.containsMatchIn(e.message.orEmpty()) -> "The connection dropped while Nexa was waiting. Try again."
    else -> "Something went wrong: " + (e.message ?: "unknown problem").replace(Regex("\\s+"), " ").take(160) + ". Try again; if it repeats, pick another model."
  }
}
