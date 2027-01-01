package com.nexaai.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Calendar

/*
 * Scheduled tasks.
 *
 * Rules that keep this safe:
 *  - Only the person can make, approve, edit or delete a task. Nexa has no tool for it, so nothing Nexa reads can set one up.
 *  - Running in the background needs one approval ("master"), kept as an encrypted token only this app can make.
 *    Every task also has its own encrypted approval over its exact text and schedule. Change a word and it stops being approved.
 *  - Before every run the gate checks: master approval, task approval, notifications on (so the "Nexa is working" notice can show).
 *    If any check fails the run does not happen, ALL tasks are switched off, their alarms are cancelled, and the person is
 *    warned and asked again the next time the app opens.
 *  - Master off means every task is off. Master on brings back the tasks that were on.
 *  - A scheduled run is unattended: it cannot run commands, publish, use connected apps or open the browser, and any step that
 *    would need a yes is refused. It stops after 10 minutes. It uses the notification stream for its finished sound.
 */
class SchedTask(val id: String, val name: String, val prompt: String, val kind: String, val hour: Int, val minute: Int, val everyH: Int,
  var on: Boolean, var keep: Boolean, var last: Long, var tok: String, val screen: Boolean = false, val apps: String = "", val minutes: Int = 30, val dow: Int = 0)

object Sched {
  const val MAX_TASKS = 6
  private const val MASTER = "bg-ok-v1"
  /** Weekday names, Calendar.DAY_OF_WEEK order (1=Sunday..7=Saturday). */
  val DOW_NAMES = listOf("", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

  fun load(store: Store): List<SchedTask> = try {
    val a = JSONArray(store.str("sched_tasks", "[]"))
    (0 until a.length()).map { val o = a.getJSONObject(it); SchedTask(o.getString("id"), o.getString("n"), o.getString("p"), o.getString("k"), o.optInt("h"), o.optInt("m"), o.optInt("e", 1), o.optBoolean("on"), o.optBoolean("keep"), o.optLong("last"), o.optString("t"), o.optBoolean("sc"), o.optString("ap"), o.optInt("mi", 30), o.optInt("dw", 0)) }
  } catch (e: Exception) { emptyList() }

  fun save(store: Store, l: List<SchedTask>) {
    val a = JSONArray(); l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("p", it.prompt).put("k", it.kind).put("h", it.hour).put("m", it.minute).put("e", it.everyH).put("on", it.on).put("keep", it.keep).put("last", it.last).put("t", it.tok).put("sc", it.screen).put("ap", it.apps).put("mi", it.minutes).put("dw", it.dow)) }
    store.setStr("sched_tasks", a.toString())
  }

  private fun sig(t: SchedTask): String = MessageDigest.getInstance("SHA-256").digest("${t.id}|${t.name}|${t.prompt}|${t.kind}|${t.hour}|${t.minute}|${t.everyH}|${t.screen}|${t.apps}|${t.minutes}|${t.dow}".toByteArray()).joinToString("") { "%02x".format(it) }
  fun tokOk(t: SchedTask): Boolean = t.tok.isNotEmpty() && Crypto.dec(t.tok) == "ok:" + sig(t)
  fun masterOk(store: Store): Boolean = Crypto.dec(store.str("sched_master")) == MASTER

  fun summary(t: SchedTask): String = when (t.kind) {
    "daily" -> "Every day at %02d:%02d".format(t.hour, t.minute)
    "weekly" -> "Every ${DOW_NAMES.getOrElse(t.dow) { "week" }} at %02d:%02d".format(t.hour, t.minute)
    else -> "Every ${t.everyH} hour" + (if (t.everyH == 1) "" else "s")
  }

  fun make(name: String, prompt: String, kind: String, hour: Int, minute: Int, everyH: Int, screen: Boolean = false, apps: String = "", minutes: Int = 30, dow: Int = 0): SchedTask =
    SchedTask(java.util.UUID.randomUUID().toString().take(8), name.trim().take(40), prompt.trim().take(300), kind, hour.coerceIn(0, 23), minute.coerceIn(0, 59), everyH.coerceIn(1, 24), false, true, 0L, "", screen && apps.isNotBlank(), apps.trim().take(120), minutes.coerceIn(10, 480), dow.coerceIn(0, 7))

  // ---- model-facing tool: Nexa can ask the person, in chat, to approve a new scheduled task ----
  fun defs(store: Store): List<JSONObject> {
    if (load(store).size >= MAX_TASKS) return emptyList()
    fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    fun int(d: String) = JSONObject().put("type", "integer").put("description", d)
    return listOf(JSONObject().put("type", "function").put("function", JSONObject().put("name", "schedule_task")
      .put("description", "Ask the person to approve a task that runs later, on its own, while the app is closed - for example \"every week check for app updates\". Shows them an approval card; nothing is scheduled until they approve. At most $MAX_TASKS tasks, each running up to 10 minutes, unattended (it cannot run commands, publish, or use connected apps, and skips anything needing a yes).")
      .put("parameters", JSONObject().put("type", "object").put("properties", JSONObject()
        .put("name", str("Short name for the task, e.g. \"Weekly check for app updates\""))
        .put("prompt", str("What Nexa should do when it runs, in plain words"))
        .put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("daily", "weekly", "every"))).put("description", "daily: once a day at hour:minute. weekly: once a week on day_of_week at hour:minute. every: every every_hours hours."))
        .put("hour", int("Hour 0-23 (daily/weekly)")).put("minute", int("Minute 0-59 (daily/weekly)"))
        .put("day_of_week", JSONObject().put("type", "string").put("enum", JSONArray(DOW_NAMES.drop(1))).put("description", "For kind weekly"))
        .put("every_hours", int("For kind every: how many hours between runs, 1-24")))
        .put("required", JSONArray(listOf("name", "prompt", "kind")))))
    )
  }

  fun describe(a: JSONObject) = "Ask to schedule \"${a.optString("name")}\""

  /** The person said yes to background tasks. This is the only place the master approval is written. */
  fun approveMaster(ctx: Context, store: Store, add: SchedTask? = null) {
    store.setStr("sched_master", Crypto.enc(MASTER)); store.setStr("sched_warn", "")
    val l = load(store).toMutableList()
    if (add != null) l.add(add)
    l.forEach { if (it.keep || it === add) { it.on = true; it.tok = Crypto.enc("ok:" + sig(it)) } }
    save(store, l); arm(ctx, store); Holder.s?.let { it.schedWarn = "" }
  }

  /** The person turned background tasks off. Every task goes off with it, and remembers whether it was on. */
  fun disableMaster(ctx: Context, store: Store) {
    store.setStr("sched_master", "")
    val l = load(store); l.forEach { it.keep = it.keep || it.on; it.on = false }; save(store, l); cancelAll(ctx, l)
  }

  fun setTask(ctx: Context, store: Store, id: String, on: Boolean) {
    if (on && !masterOk(store)) return
    val l = load(store); l.firstOrNull { it.id == id }?.let { if (on && !tokOk(it)) return; it.on = on; it.keep = on }; save(store, l); arm(ctx, store)
  }

  fun delete(ctx: Context, store: Store, id: String) { val l = load(store); cancel(ctx, id); save(store, l.filter { it.id != id }) }

  /** Returns why this task may not run now, or null when every check passes. */
  fun gate(ctx: Context, store: Store, t: SchedTask): String? {
    if (!masterOk(store)) return "Background tasks are not allowed, so \"${t.name}\" did not run."
    if (!tokOk(t)) return "\"${t.name}\" was changed after you approved it, so it did not run."
    if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return "Notifications for Nexa are off, so Nexa cannot show when it works in the background. \"${t.name}\" did not run."
    return null
  }

  /** A check failed: turn everything off, stop the alarms, and make the app ask again. */
  fun shutOff(ctx: Context, store: Store, reason: String) {
    val l = load(store); l.forEach { it.keep = it.keep || it.on; it.on = false }; save(store, l)
    store.setStr("sched_master", ""); store.setStr("sched_warn", reason); cancelAll(ctx, l)
    Holder.s?.let { s -> android.os.Handler(android.os.Looper.getMainLooper()).post { s.schedWarn = reason } }
    Notify.done(ctx, "Scheduled tasks turned off", reason.take(110))
  }

  fun next(t: SchedTask, now: Long): Long {
    if (t.kind == "daily") {
      val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, t.hour); set(Calendar.MINUTE, t.minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
      if (c.timeInMillis <= now + 30_000) c.add(Calendar.DAY_OF_YEAR, 1)
      return c.timeInMillis
    }
    if (t.kind == "weekly") {
      val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, t.hour); set(Calendar.MINUTE, t.minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
      val dow = t.dow.coerceIn(1, 7)
      while (c.get(Calendar.DAY_OF_WEEK) != dow || c.timeInMillis <= now + 30_000) c.add(Calendar.DAY_OF_YEAR, 1)
      return c.timeInMillis
    }
    val step = t.everyH * 3_600_000L
    return maxOf(now + 60_000, (if (t.last > 0) t.last else now) + step)
  }

  private fun pi(ctx: Context, id: String): PendingIntent =
    PendingIntent.getBroadcast(ctx, id.hashCode(), Intent(ctx, SchedReceiver::class.java).setAction("com.nexaai.app.SCHED").putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

  fun cancel(ctx: Context, id: String) { try { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx, id)) } catch (_: Exception) {} }
  fun cancelAll(ctx: Context, l: List<SchedTask>) { l.forEach { cancel(ctx, it.id) } }

  /** Sets one alarm per task that is on. A task that is off gets its alarm cancelled. */
  fun arm(ctx: Context, store: Store) {
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val ok = masterOk(store); val now = System.currentTimeMillis()
    for (t in load(store)) {
      if (ok && t.on && tokOk(t)) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(t, now), pi(ctx, t.id)) } catch (_: Exception) {} } else cancel(ctx, t.id)
    }
  }

  /** Called when an alarm fires. */
  fun fire(ctx: Context, id: String, done: () -> Unit) {
    val store = Store(ctx)
    val t = load(store).firstOrNull { it.id == id }
    if (t == null) { cancel(ctx, id); done(); return }
    val why = if (!t.on && !masterOk(store)) "Background tasks were turned off, so \"${t.name}\" did not run." else if (!t.on) null else gate(ctx, store, t)
    if (why != null) { shutOff(ctx, store, why); done(); return }
    if (!t.on) { cancel(ctx, id); done(); return }
    t.last = System.currentTimeMillis(); save(store, load(store).map { if (it.id == t.id) t else it }); arm(ctx, store)
    CoroutineScope(Dispatchers.Default).launch {
      try {
        Engine.boot(ctx.applicationContext)
        KeepAlive.start(ctx.applicationContext)
        var waited = 0
        while (Engine.state != "ready" && waited < 90) { delay(1000); waited++ }
        withContext(Dispatchers.Main) {
          val st = Holder.s ?: AppState(Store(ctx.applicationContext), ctx.applicationContext).also { Holder.s = it }
          if (Engine.state != "ready") { Notify.done(ctx, "Scheduled task did not run", "\"${t.name}\": Nexa's engine was not ready."); KeepAlive.stop(ctx.applicationContext) }
          else st.runScheduled(t.name, t.prompt, if (t.screen) t.apps.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.take(8) else emptyList(), t.minutes)
        }
      } catch (_: Exception) {} finally { done() }
    }
  }
}

/** One schedule_task tool call waiting for the person's Allow or Don't allow, asked right in the chat. */
class SchedAsk(val task: SchedTask, val chatId: String = "") { val answer = CompletableDeferred<Boolean>() }

@Composable
fun SchedAskDialog(st: AppState) {
  val a = st.schedAsk ?: return
  if (a.chatId.isNotEmpty() && a.chatId != st.current.id) return
  val t = a.task
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  androidx.compose.ui.window.Dialog({ a.answer.complete(false); st.schedAsk = null }) {
    Column(Modifier.clip(rs(21)).background(p.pop).border(1.dp, p.line, rs(21)).padding(Sp.l)) {
      Text("Run this in the background?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
      Spacer(Modifier.height(Sp.s))
      Text("\"${t.name}\": ${Sched.summary(t)}", color = p.text, style = Type.body)
      Spacer(Modifier.height(Sp.xs))
      Text(t.prompt, color = p.muted, style = Type.secondary)
      Spacer(Modifier.height(Sp.s))
      Text("Nexa will wake up on its own at that time and show a \"Nexa is working\" notice while it runs, using your internet and AI quota. It cannot run commands, publish, open the browser or use connected apps, and it skips anything that needs your OK. You can turn this off at any time in Settings and every task stops.", color = p.muted, style = Type.secondary)
      Spacer(Modifier.height(Sp.l))
      Pill("Allow") {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) { st.notice = "Turn on notifications for Nexa first, then ask again."; a.answer.complete(false) }
        else { Sched.approveMaster(ctx, st.store, t); a.answer.complete(true) }
        st.schedAsk = null
      }
      AppTextButton({ a.answer.complete(false); st.schedAsk = null }, Modifier.fillMaxWidth()) { Text("Don't allow", color = p.text) }
    }
  }
}

class SchedReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, i: Intent) {
    val id = i.getStringExtra("id") ?: return
    val p = goAsync()
    Sched.fire(ctx.applicationContext, id) { try { p.finish() } catch (_: Exception) {} }
  }
}

/** After a restart the alarms are gone. Put them back, but only if every check still passes. */
class SchedBoot : BroadcastReceiver() {
  override fun onReceive(ctx: Context, i: Intent) {
    if (i.action != Intent.ACTION_BOOT_COMPLETED) return
    val store = Store(ctx.applicationContext)
    if (Sched.load(store).none { it.on }) return
    val bad = Sched.load(store).firstNotNullOfOrNull { t -> if (t.on) Sched.gate(ctx, store, t) else null }
    if (bad != null) Sched.shutOff(ctx.applicationContext, store, bad) else Sched.arm(ctx.applicationContext, store)
  }
}

/** The Settings block: one master switch, the task list, and a form to add a task. */
@Composable
fun ScheduledSection(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var tick by remember { mutableStateOf(0) }
  val tasks = remember(tick, st.schedWarn) { Sched.load(st.store) }
  val master = remember(tick, st.schedWarn) { Sched.masterOk(st.store) }
  var form by remember { mutableStateOf(false) }
  var ask by remember { mutableStateOf<SchedTask?>(null) }       // a task waiting for the approval dialog
  var askMaster by remember { mutableStateOf(false) }
  val permNotif = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { tick++ }
  val notifOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

  SectionTitle("Scheduled tasks")
  Text("Nexa can do a job for you at set times while the app is closed. You approve it first. It cannot run commands, publish, or use your connected apps, and anything that needs your OK is skipped.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(bottom = Sp.s))
  GroupCard {
    ActionRow("clock", "Allow background tasks", if (master) "On. Scheduled tasks are running." else "Off. No task will run.", trailing = {
      AppToggle(master, { v ->
        if (v) { if (!notifOn) { if (android.os.Build.VERSION.SDK_INT >= 33) permNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS) else st.notice = "Turn on notifications for Nexa in your phone settings first." } else askMaster = true }
        else { Sched.disableMaster(ctx, st.store); tick++ }
      })
    })
    tasks.forEach { t ->
      ActionRow("clock", t.name, Sched.summary(t) + (if (t.on && master) "" else " · off"), trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          AppToggle(t.on && master, { v -> if (v && !master) askMaster = true else { Sched.setTask(ctx, st.store, t.id, v); tick++ } })
          AppIconButton({ Sched.delete(ctx, st.store, t.id); tick++ }) { Lucide("trash", DangerRed, 18.dp) }
        }
      })
    }
    if (tasks.size < Sched.MAX_TASKS) ActionRow("plus", "Add a task", "Up to ${Sched.MAX_TASKS}. Each runs for at most 10 minutes.") { if (notifOn || !master) form = true else st.notice = "Turn on notifications for Nexa first." }
  }

  if (form) {
    var name by remember { mutableStateOf("") }; var prompt by remember { mutableStateOf("") }
    var useScr by remember { mutableStateOf(false) }; var apps by remember { mutableStateOf("") }; var mins by remember { mutableStateOf(30) }
    var kind by remember { mutableStateOf("daily") }; var hh by remember { mutableStateOf("8") }; var mm by remember { mutableStateOf("0") }; var ev by remember { mutableStateOf("6") }
    AppDialog(onDismissRequest = { form = false }, title = { Text("New scheduled task") },
      text = { Column(Modifier.verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(Sp.m)) {
        AppTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = "Name", singleLine = true)
        AppTextField(prompt, { prompt = it.take(300) }, Modifier.fillMaxWidth(), label = "What should Nexa do?", minHeight = 80.dp)
        SegRow { Seg("Every day", kind == "daily", first = true) { kind = "daily" }; Seg("Every few hours", kind == "every") { kind = "every" } }
        if (kind == "daily") Row(horizontalArrangement = Arrangement.spacedBy(Sp.m)) {
          AppTextField(hh, { hh = it.filter { c -> c.isDigit() }.take(2) }, Modifier.weight(1f), label = "Hour (0-23)", singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
          AppTextField(mm, { mm = it.filter { c -> c.isDigit() }.take(2) }, Modifier.weight(1f), label = "Minute (0-59)", singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        } else AppTextField(ev, { ev = it.filter { c -> c.isDigit() }.take(2) }, Modifier.fillMaxWidth(), label = "Every how many hours (1-24)", singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        ActionRow("phone", "Use apps on the screen", if (useScr) "On. Needs screen control switched on, the phone awake and unlocked." else "Off", trailing = { AppToggle(useScr, { useScr = it }) })
        if (useScr) {
          AppTextField(apps, { apps = it.take(120) }, Modifier.fillMaxWidth(), label = "Apps it may use, separated by commas", singleLine = true)
          SegRow { listOf(15, 30, 60, 120).forEachIndexed { i, m -> Seg(if (m < 60) "$m min" else "${m / 60} h", mins == m, first = i == 0) { mins = m } } }
        }
      } },
      confirmButton = { AppTextButton({
        if (name.isNotBlank() && prompt.isNotBlank() && (!useScr || apps.isNotBlank())) { val t = Sched.make(name, prompt, kind, hh.toIntOrNull() ?: 8, mm.toIntOrNull() ?: 0, ev.toIntOrNull() ?: 6, useScr, apps, mins); form = false; ask = t }
      }) { Text("Next") } },
      dismissButton = { AppTextButton({ form = false }) { Text("Cancel") } })
  }

  ask?.let { t ->
    AppDialog(onDismissRequest = { ask = null }, title = { Text("Allow this to run in the background?") },
      text = { Column(verticalArrangement = Arrangement.spacedBy(Sp.s)) {
        Text("\"${t.name}\": ${Sched.summary(t)}", color = p.text, style = Type.body)
        Text(t.prompt, color = p.muted, style = Type.secondary)
        if (t.screen) Text("It may use these apps on your screen: ${t.apps}, for up to ${t.minutes} minutes. It never uses banking, payment, password or system settings apps. Nobody can answer while it runs, so it skips anything that would send, pay or delete, and it stops if it gets stuck or leaves these apps. The phone must be awake and unlocked.", color = p.text, style = Type.secondary)
        Text("Nexa will wake up at that time, even if the app is closed, and show a \"Nexa is working\" notice while it runs. It uses your internet and your AI quota. It cannot run commands, publish, open the browser or use connected apps, and it skips anything that needs your OK.", color = p.muted, style = Type.secondary)
        Text("If you turn this off later, every scheduled task stops and Nexa asks you again before any task can run.", color = p.muted, style = Type.secondary)
      } },
      confirmButton = { AppTextButton({ Sched.approveMaster(ctx, st.store, t); ask = null; tick++ }) { Text("Allow") } },
      dismissButton = { AppTextButton({ ask = null }) { Text("Don't allow") } })
  }

  if (askMaster) {
    AppDialog(onDismissRequest = { askMaster = false }, title = { Text("Allow background tasks?") },
      text = { Text("Scheduled tasks will run while the app is closed, with a \"Nexa is working\" notice. They cannot run commands, publish, open the browser or use connected apps. You can turn this off at any time and every task stops.", color = p.muted, style = Type.secondary) },
      confirmButton = { AppTextButton({ Sched.approveMaster(ctx, st.store); askMaster = false; tick++ }) { Text("Allow") } },
      dismissButton = { AppTextButton({ askMaster = false }) { Text("Don't allow") } })
  }
}

/** Shown from the app's root whenever a check turned the tasks off: tells the person why and asks again. */
@Composable
fun SchedWarnDialog(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val why = st.schedWarn
  if (why.isBlank()) return
  AppDialog(onDismissRequest = { }, title = { Text("Scheduled tasks are off") },
    text = { Column(verticalArrangement = Arrangement.spacedBy(Sp.s)) {
      Text(why, color = p.text, style = Type.body)
      Text("Nexa turned all scheduled tasks off so nothing runs without your approval. Allow background tasks again to turn them back on.", color = p.muted, style = Type.secondary)
    } },
    confirmButton = { AppTextButton({
      if (NotificationManagerCompat.from(ctx).areNotificationsEnabled()) Sched.approveMaster(ctx, st.store)
      else { st.notice = "Turn on notifications for Nexa in your phone settings first, then allow again."; }
    }) { Text("Allow again") } },
    dismissButton = { AppTextButton({ st.store.setStr("sched_warn", ""); st.schedWarn = "" }) { Text("Keep off") } })
}

@Composable
private fun Modifier.verticalScrollCompat(): Modifier = this.then(Modifier.heightIn(max = 420.dp)).verticalScroll(rememberScrollState())
