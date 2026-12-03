package com.nexaai.app

import androidx.compose.runtime.*
import kotlinx.coroutines.*

class AppState(val store: Store) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var job: Job? = null
  val chats = mutableStateListOf<Chat>().also { it.addAll(store.loadChats()) }
  var current by mutableStateOf(Chat())
  var busy by mutableStateOf(false)
  var error by mutableStateOf<String?>(null)
  var accepted by mutableStateOf(store.accepted)
  var accent by mutableStateOf(store.accent)

  private fun upsert(c: Chat) { val i = chats.indexOfFirst { it.id == c.id }; if (i >= 0) chats[i] = c else chats.add(0, c) }
  private fun persist() = store.saveChats(chats.toList())

  fun accept() { store.accepted = true; accepted = true }
  fun pickAccent(i: Int) { store.accent = i; accent = i }

  /** A new chat only joins the history once something is sent in it. */
  fun newChat() { if (!busy && current.msgs.isNotEmpty()) current = Chat(); error = null }
  fun open(c: Chat) { if (!busy) { current = c; error = null } }
  fun delete(c: Chat) {
    if (busy) return
    chats.removeAll { it.id == c.id }; persist()
    if (current.id == c.id) current = Chat()
  }
  fun wipe() { job?.cancel(); busy = false; store.wipe(); chats.clear(); current = Chat(); accepted = false; accent = 0; error = null }
  fun stop() { job?.cancel() }

  private fun setLast(t: String) {
    current = current.copy(msgs = current.msgs.dropLast(1) + Msg("assistant", t)); upsert(current)
  }

  fun send(text: String) {
    val t = text.trim(); if (t.isEmpty() || busy) return
    error = null
    val first = current.msgs.isEmpty()
    val asked = current.copy(title = if (first) t.take(40) else current.title, msgs = current.msgs + Msg("user", t))
    current = asked.copy(msgs = asked.msgs + Msg("assistant", "")); upsert(current)
    busy = true
    job = scope.launch {
      val sb = StringBuilder()
      try {
        withContext(Dispatchers.IO) {
          Router.stream(store.providers, asked.msgs) { d -> sb.append(d); val s = sb.toString(); launch(Dispatchers.Main) { setLast(s) } }
        }
      } catch (e: CancellationException) {
      } catch (e: NoProvider) {
        error = "Add a provider key in Settings to start chatting."
      } catch (e: Exception) {
        error = "Couldn't get a reply. Check your providers in Settings."
      } finally {
        if (sb.isEmpty()) current = current.copy(msgs = current.msgs.dropLast(1)).also { upsert(it) } else setLast(sb.toString())
        busy = false; persist()
      }
    }
  }
}

object Holder { var s: AppState? = null }
