package com.nexaai.app

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** A browser Nexa drives without showing it: open, read, click, type. */
object AgentBrowser {
  lateinit var app: Context
  private val main = Handler(Looper.getMainLooper())
  private var wv: WebView? = null
  @Volatile private var loaded = CountDownLatch(0)
  @Volatile private var blocked: String? = null

  private fun <T> onMain(f: () -> T): T {
    if (Looper.myLooper() == Looper.getMainLooper()) return f()
    val t = FutureTask(f); main.post(t); return t.get(30, TimeUnit.SECONDS)
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun view(): WebView = wv ?: WebView(app).also { w ->
    w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true; w.settings.allowFileAccess = false; w.settings.allowContentAccess = false
    w.layout(0, 0, 1080, 1920)
    w.webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
        val reason = Safety.privateBlock(r.url.toString())
        if (reason != null) { blocked = reason; return true }
        return false
      }
      override fun onPageFinished(v: WebView, url: String) { loaded.countDown() }
    }
    wv = w
  }

  private fun js(code: String): String {
    val box = arrayOfNulls<String>(1); val done = CountDownLatch(1)
    main.post { view().evaluateJavascript(code) { box[0] = it; done.countDown() } }
    done.await(15, TimeUnit.SECONDS)
    val raw = box[0] ?: return ""
    return try { (JSONTokener(raw).nextValue() as? String) ?: raw } catch (e: Exception) { raw }
  }

  private fun snapshot(): String {
    val url = onMain { view().url ?: "" }
    Safety.check(url)?.let { onMain { view().loadUrl("about:blank") }; return "Blocked: $it" }
    val title = onMain { view().title ?: "" }
    val text = js("(document.body ? document.body.innerText : '').replace(/\\n{3,}/g, '\\n\\n').slice(0, 5000)")
    return Safety.redact("Page: $title\n$url\n\n$text")
  }

  private val consoleErrors = java.util.Collections.synchronizedList(ArrayList<String>())

  /** Runs an HTML file from the workspace, collects what the page complains about and saves a screenshot. */
  fun testPage(f: java.io.File): String = try {
    val html = f.readText()
    consoleErrors.clear(); blocked = null; loaded = CountDownLatch(1)
    onMain {
      val w = view()
      w.webChromeClient = object : android.webkit.WebChromeClient() {
        override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
          if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR || m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.WARNING) consoleErrors.add(m.messageLevel().name + ": " + m.message() + " (line " + m.lineNumber() + ")")
          return true
        }
      }
      w.loadDataWithBaseURL("https://nexa.local/", html, "text/html", "utf-8", null)
    }
    loaded.await(20, TimeUnit.SECONDS)
    Thread.sleep(1500)
    val title = onMain { view().title ?: "" }
    val report = js("""(function(){
      var W=innerWidth,H=innerHeight,o=[];
      function vis(e){var r=e.getBoundingClientRect(),c=getComputedStyle(e);return r.width>0&&r.height>0&&c.visibility!='hidden'&&c.display!='none'&&c.opacity!='0';}
      var all=[].slice.call(document.querySelectorAll('body *')).filter(vis);
      var texts=(document.body?document.body.innerText:'').replace(/\s+/g,' ').trim();
      o.push('Viewport '+W+'x'+H+'. Visible elements: '+all.length+'. Text characters: '+texts.length+'.');
      o.push('Page height '+document.documentElement.scrollHeight+', width '+document.documentElement.scrollWidth+(document.documentElement.scrollWidth>W+2?' (sideways overflow)':'')+'.');
      var bg=getComputedStyle(document.body).backgroundColor+' / '+getComputedStyle(document.body).color;
      o.push('Body background / text colour: '+bg+'.');
      var hs=[].slice.call(document.querySelectorAll('h1,h2,h3')).filter(vis).map(function(h){return h.tagName+': '+h.innerText.trim().slice(0,60)}).slice(0,10);
      o.push('Headings: '+(hs.join(' | ')||'none'));
      var bt=[].slice.call(document.querySelectorAll('button,a[href],input,select,textarea,[role=button]')).filter(vis);
      o.push('Controls ('+bt.length+'): '+bt.slice(0,14).map(function(e){var r=e.getBoundingClientRect();return (e.tagName.toLowerCase())+' "'+((e.innerText||e.value||e.placeholder||e.getAttribute('aria-label')||'').trim().slice(0,24))+'" '+Math.round(r.width)+'x'+Math.round(r.height)+' at '+Math.round(r.left)+','+Math.round(r.top)}).join('; '));
      var small=bt.filter(function(e){var r=e.getBoundingClientRect();return r.height<32||r.width<32}).length;
      if(small)o.push(small+' controls are smaller than 32px.');
      var off=all.filter(function(e){var r=e.getBoundingClientRect();return r.right>W+2||r.left<-2}).length;
      if(off)o.push(off+' elements stick out past the screen edge.');
      var im=[].slice.call(document.images).filter(function(i){return !i.complete||i.naturalWidth==0}).length;
      if(im)o.push(im+' images failed to load.');
      var fs=all.filter(function(e){return e.childNodes.length&&[].some.call(e.childNodes,function(n){return n.nodeType==3&&n.textContent.trim()})}).map(function(e){return parseFloat(getComputedStyle(e).fontSize)});
      if(fs.length)o.push('Font sizes '+Math.min.apply(null,fs)+' to '+Math.max.apply(null,fs)+'px.');
      var empty=all.filter(function(e){var r=e.getBoundingClientRect();return r.height>H*0.6&&r.width>W*0.6&&!e.children.length&&!e.innerText.trim()}).length;
      if(empty)o.push('A large empty block fills most of the screen (check the background and content).');
      o.push('First text: '+texts.slice(0,500));
      return o.join('\n');
    })()""")
    val errs = synchronized(consoleErrors) { consoleErrors.toList() }.distinct().take(15)
    Safety.redact("Ran ${f.name}. Title: \"$title\".\n$report\n" + (if (errs.isEmpty()) "No console errors." else "Console problems:\n" + errs.joinToString("\n")) + "\nThis is a measured report, not a picture. Rate the page against what was asked: say what is right, what is missing or broken and why, then fix it and run preview_page again until it matches. Do not claim anything the report does not show.")
  } catch (e: Exception) { "Preview failed: ${e.message}" }

  fun run(a: JSONObject): String = try {
    when (val act = a.optString("action")) {
      "open" -> {
        val u = a.optString("url").let { if (it.startsWith("http")) it else "https://$it" }
        Safety.check(u)?.let { return "Blocked: $it" }
        blocked = null; loaded = CountDownLatch(1)
        onMain { view().loadUrl(u) }
        loaded.await(25, TimeUnit.SECONDS)
        blocked?.let { return "Blocked: $it" }
        snapshot()
      }
      "read" -> snapshot()
      "back" -> { loaded = CountDownLatch(1); onMain { view().goBack() }; loaded.await(10, TimeUnit.SECONDS); snapshot() }
      "links" -> js("Array.from(document.querySelectorAll('a[href]')).slice(0,40).map(function(a){return (a.innerText||'').trim().slice(0,60)+' -> '+a.href}).join('\\n')").ifBlank { "No links found." }
      "click" -> {
        val sel = a.optString("selector"); val txt = a.optString("text")
        val r = js("(function(){var el=null;var s=" + JSONObject.quote(sel) + ";var t=" + JSONObject.quote(txt.lowercase()) + ";if(s){el=document.querySelector(s)}if(!el&&t){var c=document.querySelectorAll('a,button,[role=button],input[type=submit],input[type=button]');for(var i=0;i<c.length;i++){var x=(c[i].innerText||c[i].value||'').trim().toLowerCase();if(x===t||x.indexOf(t)>=0){el=c[i];break}}}if(!el)return 'not found';el.scrollIntoView();el.click();return 'clicked'})()")
        if (r != "clicked") "Couldn't find that element." else { Thread.sleep(2000); snapshot() }
      }
      "type" -> {
        val r = js("(function(){var el=document.querySelector(" + JSONObject.quote(a.optString("selector")) + ");if(!el)return 'not found';el.focus();el.value=" + JSONObject.quote(a.optString("value")) + ";el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));" + (if (a.optBoolean("submit")) "if(el.form){el.form.requestSubmit?el.form.requestSubmit():el.form.submit()}" else "") + "return 'typed'})()")
        if (r != "typed") "Couldn't find that field." else { if (a.optBoolean("submit")) Thread.sleep(2500); snapshot() }
      }
      "screenshot" -> {
        val out = java.io.File(Work.root, "screenshots").also { it.mkdirs() }.resolve("page.jpg")
        val ok = onMain {
          val w = view(); val bmp = android.graphics.Bitmap.createBitmap(1080, 1920, android.graphics.Bitmap.Config.ARGB_8888)
          bmp.eraseColor(android.graphics.Color.WHITE); w.draw(android.graphics.Canvas(bmp))
          val small = android.graphics.Bitmap.createScaledBitmap(bmp, 720, 1280, true)
          out.outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }; true
        }
        if (ok) "Saved screenshots/page.jpg. Call view_image with that path to look at the page." else "Couldn't take a screenshot."
      }
      else -> "Unknown browser action: $act"
    }
  } catch (e: Exception) { "Browser error: ${e.message}" }
}
