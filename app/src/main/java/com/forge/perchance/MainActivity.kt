package com.forge.perchance

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val HOME = "file:///android_asset/home.html"

class MainActivity : ComponentActivity() {
  private lateinit var web: WebView
  private var fileCallback: ValueCallback<Array<Uri>>? = null
  private val fileLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
    fileCallback?.onReceiveValue(uris)
    fileCallback = null
  }

  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    ForgeDrive.handleResult(this, requestCode, data) { msg -> runOnUiThread { toast(msg) } }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    web = WebView(this).apply {
      layoutParams = ViewGroup.LayoutParams(-1, -1)
      settings.javaScriptEnabled = true
      addJavascriptInterface(object {
        @android.webkit.JavascriptInterface fun uploads(json: String) {
          try {
            val a = org.json.JSONArray(json); val out = org.json.JSONArray()
            for (i in 0 until minOf(a.length(), 10)) {
              val o = a.getJSONObject(i)
              if (o.optString("url").contains("uploads.dev/")) out.put(o)
            }
            getSharedPreferences("forge", MODE_PRIVATE).edit().putString("uploads_v1", out.toString()).apply()
            UploadsWidget.refreshAll(this@MainActivity)
          } catch (e: Exception) {}
        }
      }, "ForgeBridge")
      settings.domStorageEnabled = true
      settings.databaseEnabled = true
      settings.useWideViewPort = true
      settings.loadWithOverviewMode = true
      settings.allowFileAccess = true
      settings.allowContentAccess = true
      settings.mediaPlaybackRequiresUserGesture = false
      settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
      settings.setSupportMultipleWindows(true)
      settings.javaScriptCanOpenWindowsAutomatically = true
      settings.builtInZoomControls = true
      settings.displayZoomControls = false
      CookieManager.getInstance().setAcceptCookie(true)
      CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
      webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
          val uri = request?.url ?: return false
          return when (uri.scheme) {
            "http", "https", "file", "about", "data", "blob" -> false
            else -> {
              try { startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (e: Exception) {}
              true
            }
          }
        }
        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): android.webkit.WebResourceResponse? {
          val u = request?.url?.toString() ?: ""
          if (u.contains("uploads.dev/file/")) {
            runOnUiThread {
              val slug = Regex("perchance\\.org/([a-z0-9][a-z0-9-]*)").find(view?.url ?: "")?.groupValues?.get(1) ?: ""
              if (slug.isNotEmpty() && slug !in listOf("minimal", "plugins", "forum", "examples", "useful-generators")) {
                trackRow("uploads_v1", u.substringBefore("?"), slug); UploadsWidget.refreshAll(this@MainActivity)
              }
            }
          }
          return null
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            CookieManager.getInstance().flush()
            if (url != null && url.contains("uploads.dev/")) { trackRow("uploads_v1", url); UploadsWidget.refreshAll(this@MainActivity) }
            if (url != null && url.startsWith("file:///android_asset/home.html")) {
              fun pushMeta() {
                val pr = getSharedPreferences("forge", MODE_PRIVATE)
                listOf("forge-story" to "fs", "forge-image-lab" to "il").forEach { (slug, pre) ->
                  val t = pr.getString("meta_title_" + slug, "") ?: ""
                  val d = pr.getString("meta_desc_" + slug, "") ?: ""
                  val i = pr.getString("meta_image_" + slug, "") ?: ""
                  val js = "var t=" + org.json.JSONObject.quote(t) + ",d=" + org.json.JSONObject.quote(d) + ",i=" + org.json.JSONObject.quote(i) + ";" +
                    "if(t)document.getElementById('" + pre + "title').textContent=t;" +
                    "if(d)document.getElementById('" + pre + "desc').textContent=d;" +
                    "if(i){var e=document.getElementById('" + pre + "img');e.src=i;e.style.display='block';}"
                  runOnUiThread { view?.evaluateJavascript(js, null) }
                }
              }
              pushMeta()
              Thread { listOf("forge-story", "forge-image-lab").forEach { slug -> try {
                  val conn = java.net.URL("https://perchance.org/" + slug).openConnection() as java.net.HttpURLConnection
                  conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                  conn.connectTimeout = 8000; conn.readTimeout = 8000
                  val html = conn.inputStream.bufferedReader().readText().take(300000)
                  fun og(prop: String): String {
                    val a = Regex("<meta[^>]+(?:property|name)=\"" + prop + "\"[^>]+content=\"([^\"]*)\"").find(html)?.groupValues?.get(1)
                    val b = Regex("<meta[^>]+content=\"([^\"]*)\"[^>]+(?:property|name)=\"" + prop + "\"").find(html)?.groupValues?.get(1)
                    return (a ?: b ?: "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").trim()
                  }
                  val ed = getSharedPreferences("forge", MODE_PRIVATE).edit()
                  val t = og("og:title"); val d = og("og:description").ifBlank { og("description") }; val i = og("og:image")
                  if (t.isNotEmpty() && !t.contains("Just a moment")) ed.putString("meta_title_" + slug, t)
                  if (d.isNotBlank()) ed.putString("meta_desc_" + slug, d)
                  if (i.startsWith("http")) ed.putString("meta_image_" + slug, i)
                  ed.apply()
                  } catch (e: Exception) {} }; pushMeta()
              }.start()
            }
            if (url != null && url.matches(Regex("https://([a-z0-9-]+\\.)?perchance\\.org/.*"))) {
              val name = url.replace(Regex("^https://([a-z0-9-]+\\.)?perchance\\.org/"), "").substringBefore("/").substringBefore("#").substringBefore("?")
              if (name.isNotEmpty()) {
                getSharedPreferences("forge", MODE_PRIVATE).edit()
                  .putString("last_url", url).putString("last_name", name).apply()
                ForgeWidget.refresh(this@MainActivity)
                  Thread {
                    try {
                      val conn = java.net.URL("https://perchance.org/" + name).openConnection() as java.net.HttpURLConnection
                      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                      conn.connectTimeout = 8000; conn.readTimeout = 8000
                      val html = conn.inputStream.bufferedReader().readText().take(300000)
                      fun og(prop: String): String {
                        val a = Regex("<meta[^>]+(?:property|name)=\"" + prop + "\"[^>]+content=\"([^\"]*)\"").find(html)?.groupValues?.get(1)
                        val b = Regex("<meta[^>]+content=\"([^\"]*)\"[^>]+(?:property|name)=\"" + prop + "\"").find(html)?.groupValues?.get(1)
                        return (a ?: b ?: "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").trim()
                      }
                      val title = og("og:title").ifBlank {
                        Regex("<title>([^<]*)</title>").find(html)?.groupValues?.get(1)
                          ?.substringBefore(" ―")?.substringBefore(" - Perchance")?.trim() ?: ""
                      }
                      val desc = og("og:description").ifBlank { og("description") }
                      val img = og("og:image")
                      val ed = getSharedPreferences("forge", MODE_PRIVATE).edit()
                      if (title.isNotEmpty() && !title.contains("Just a moment")) ed.putString("meta_title_" + name, title)
                      if (desc.isNotBlank()) ed.putString("meta_desc_" + name, desc)
                      if (img.startsWith("http")) ed.putString("meta_image_" + name, img)
                      ed.apply()
                      runOnUiThread { ForgeGenWidget.refreshAll(this@MainActivity) }
                    } catch (e: Exception) {}
                  }.start()
              }
            }
        }
      }
      webChromeClient = object : WebChromeClient() {
        override fun onShowFileChooser(
          webView: WebView?,
          filePathCallback: ValueCallback<Array<Uri>>?,
          fileChooserParams: FileChooserParams?
        ): Boolean {
          fileCallback?.onReceiveValue(null)
          fileCallback = filePathCallback
          return try {
            fileLauncher.launch(fileChooserParams!!.createIntent())
            true
          } catch (e: Exception) {
            fileCallback = null
            false
          }
        }
        override fun onCreateWindow(
          view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?
        ): Boolean {
          val popup = WebView(this@MainActivity)
          popup.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?): Boolean {
              r?.url?.let { web.loadUrl(it.toString()) }
              return true
            }
          }
          val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
          transport.webView = popup
          resultMsg.sendToTarget()
          return true
        }
      }
      setDownloadListener { url, _, _, _, _ ->
              trackRow("downloads_v1", url); DownloadsWidget.refreshAll(this@MainActivity)
              try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {}
      }
      if (savedInstanceState == null) loadUrl(intent?.getStringExtra("url") ?: HOME)
      else if (restoreState(savedInstanceState) == null) loadUrl(HOME)
    }

    checkForUpdate()
    ForgeInstances.sync(this) { }
    setContent {
      MaterialTheme(colorScheme = darkColorScheme()) {
        var menu by remember { mutableStateOf(false) }
        var desktop by remember { mutableStateOf(false) }
                        var tick by remember { mutableStateOf(0) }
        BackHandler { if (web.canGoBack()) web.goBack() else finish() }
        Scaffold(topBar = {
              val prefs = getSharedPreferences("forge", MODE_PRIVATE)
              val nm = if (tick >= 0) prefs.getString("drive_name", "") ?: "" else ""
              val em = prefs.getString("drive_email", "") ?: ""
              Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().clickable { showProfile { tick++ } }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                  Box(Modifier.size(36.dp).background(Color(0xFFFF7A1A), CircleShape),
                      contentAlignment = Alignment.Center) {
                    Text(if (nm.isNotEmpty()) nm.take(1).uppercase() else "?",
                      color = Color.Black)
                  }
                  Spacer(Modifier.width(10.dp))
                  Column {
                    Text(if (em.isEmpty()) "Not signed in" else nm.ifEmpty { "Signed in" })
                    Text(if (em.isEmpty()) "Tap to sign in with Google" else em, maxLines = 1, overflow = TextOverflow.Ellipsis,
                      style = MaterialTheme.typography.bodySmall)
                  }
                }
              }
            }, bottomBar = {
          NavigationBar {
            listOf("‹" to "Back", "⌂" to "Home", "↻" to "Reload", "◉" to "Profile", "⋮" to "More").forEach { (icon, name) ->
              NavigationBarItem(
                selected = false,
                icon = { Text(icon) },
                label = { Text(name) },
                onClick = {
                  when (name) {
                    "Back" -> if (web.canGoBack()) web.goBack()
                    "Home" -> web.loadUrl(HOME)
                    "Reload" -> web.reload()
                          "Profile" -> showProfile { tick++ }
                    else -> menu = true
                  }
                })
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
              DropdownMenuItem(text = { Text(if (desktop) "Mobile view" else "Desktop view") }, onClick = {
                menu = false
                desktop = !desktop
                web.settings.userAgentString =
                  if (desktop) "Mozilla/5.0 (X11; Linux x86_64) Chrome/128.0 Safari/537.36" else null
                web.reload()
              })
              DropdownMenuItem(text = { Text("Donate") }, onClick = {
                menu = false
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/forgedonation"))) } catch (e: Exception) {}
              })
              DropdownMenuItem(text = { Text("Share page") }, onClick = {
                menu = false
                val u = web.url
                val text = if (u.isNullOrBlank() || u.startsWith("file:")) "Forge for Perchance: https://github.com/perchancestuff/forge-app/releases/latest" else u
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                  .putExtra(Intent.EXTRA_TEXT, text)
                startActivity(Intent.createChooser(send, "Share"))
              })
              DropdownMenuItem(text = { Text("Save instance") }, onClick = {
                menu = false; saveInstance()
              })
              DropdownMenuItem(text = { Text("My instances") }, onClick = {
                menu = false; showInstances(false)
              })
              DropdownMenuItem(text = { Text("All devices") }, onClick = {
                menu = false; showInstances(true)
              })
              DropdownMenuItem(text = { Text("Sync now") }, onClick = {
                menu = false
                ForgeDrive.sync(this@MainActivity, true) { msg ->
                  runOnUiThread { toast(msg) }
                }
              })
              DropdownMenuItem(text = { Text("Sync settings") }, onClick = {
                menu = false; syncSettings()
              })
            }
          }
        }) { pad ->
          AndroidView(factory = { web }, modifier = Modifier.fillMaxSize().padding(pad))
        }
      }
    }
  }


  private fun showProfile(refresh: () -> Unit = {}) {
    val prefs = getSharedPreferences("forge", MODE_PRIVATE)
    val em = prefs.getString("drive_email", "") ?: ""
    val nm = prefs.getString("drive_name", "") ?: ""
    val mine = ForgeInstances.list(this, false).size
    val all = ForgeInstances.list(this, true).size
    val msg = if (em.isEmpty())
      "Not signed in.\n\nSign in to sync instances to your own Google Drive.\n\nThis device: " +
        ForgeInstances.deviceName(this) + "\nInstances here: " + mine
    else nm + "\n" + em + "\n\nThis device: " + ForgeInstances.deviceName(this) +
      "\nInstances here: " + mine + "\nAll devices: " + all +
      "\n\nSynced to a hidden folder in your own Google Drive."
    val b = AlertDialog.Builder(this).setTitle("Profile").setMessage(msg)
      .setPositiveButton(if (em.isEmpty()) "Sign in" else "Sync now") { _, _ ->
        ForgeDrive.sync(this, true) { m -> runOnUiThread { toast(m); refresh() } }
      }
      .setNegativeButton("Close", null)
    if (em.isNotEmpty()) b.setNeutralButton("Sign out") { _, _ ->
      prefs.edit().putBoolean("drive_enabled", false)
        .remove("drive_email").remove("drive_name").remove("drive_photo").apply()
      toast("Signed out on this device"); refresh()
    }
    b.show()
  }

  private fun toast(msg: String) =
    android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()

  private fun saveInstance() {
    val url = web.url ?: return toast("No page to save")
    if (!url.startsWith("https://perchance.org/")) return toast("Open a generator first")
    val name = url.removePrefix("https://perchance.org/")
      .substringBefore("/").substringBefore("#").substringBefore("?")
    val prefs = getSharedPreferences("forge", MODE_PRIVATE)
    val title = prefs.getString("meta_title_" + name, null) ?: name
    ForgeInstances.upsert(this, title, url)
    toast("Saved to this device")
    ForgeInstances.sync(this) { }
  }

  private fun showInstances(allDevices: Boolean) {
    val items = ForgeInstances.list(this, allDevices)
    if (items.isEmpty()) return toast(
      if (allDevices) "No instances yet" else "No instances on this device yet")
    val labels = items.map {
      val dev = if (allDevices) "\n" + it.optString("deviceName") else ""
      it.optString("name") + dev
    }.toTypedArray()
    AlertDialog.Builder(this)
      .setTitle(if (allDevices) "All devices" else "My instances")
      .setItems(labels) { _, i -> web.loadUrl(items[i].optString("url")) }
      .setNeutralButton("Delete…") { _, _ -> deleteInstance(items) }
      .setNegativeButton("Close", null)
      .show()
  }

  private fun deleteInstance(items: List<org.json.JSONObject>) {
    val labels = items.map { it.optString("name") }.toTypedArray()
    AlertDialog.Builder(this).setTitle("Delete instance")
      .setItems(labels) { _, i ->
        ForgeInstances.delete(this, items[i].optString("id"))
        toast("Deleted"); ForgeInstances.sync(this) { }
      }
      .setNegativeButton("Cancel", null).show()
  }

  private fun syncSettings() {
    val code = android.widget.EditText(this).apply {
      hint = "Sync code"; setText(ForgeInstances.syncCode(this@MainActivity))
    }
    val url = android.widget.EditText(this).apply {
      hint = "Sync URL (Worker)"; setText(ForgeInstances.syncUrl(this@MainActivity))
    }
    val box = android.widget.LinearLayout(this).apply {
      orientation = android.widget.LinearLayout.VERTICAL
      setPadding(48, 24, 48, 0); addView(code); addView(url)
    }
    AlertDialog.Builder(this).setTitle("Sync settings")
      .setMessage("Same code on every device. Instances stay separated by device.")
      .setView(box)
      .setPositiveButton("Save") { _, _ ->
        ForgeInstances.setSyncCode(this, code.text.toString())
        ForgeInstances.setSyncUrl(this, url.text.toString())
        ForgeInstances.sync(this) { msg -> runOnUiThread { toast(msg) } }
      }
      .setNegativeButton("Cancel", null).show()
  }

  private fun checkForUpdate() {
    Thread {
      try {
        val conn = java.net.URL("https://api.github.com/repos/perchancestuff/forge-app/releases/tags/latest").openConnection() as java.net.HttpURLConnection
        conn.setRequestProperty("User-Agent", "Forge")
        conn.connectTimeout = 8000; conn.readTimeout = 8000
        val body = conn.inputStream.bufferedReader().readText()
        val latest = Regex(""""body"\s*:\s*"Build (\d+)""").find(body)?.groupValues?.get(1)?.toLongOrNull() ?: return@Thread
        val mine = packageManager.getPackageInfo(packageName, 0).longVersionCode
        if (latest > mine) runOnUiThread {
          if (!isFinishing) AlertDialog.Builder(this)
            .setTitle("Update available")
            .setMessage("Forge build $latest is ready. You are on build $mine.")
            .setPositiveButton("Download") { _, _ ->
              try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/perchancestuff/forge-app/releases/download/latest/app-debug.apk"))) } catch (e: Exception) {}
            }
            .setNegativeButton("Later", null)
            .show()
        }
      } catch (e: Exception) {}
    }.start()
  }

  
  private fun trackRow(key: String, url: String, src: String = "") {
    try {
      val pr = getSharedPreferences("forge", MODE_PRIVATE)
      val a = try { org.json.JSONArray(pr.getString(key, "[]")) } catch (e: Exception) { org.json.JSONArray() }
      for (i in 0 until a.length()) if (a.getJSONObject(i).optString("url") == url) {
        if (src.isNotEmpty() && a.getJSONObject(i).optString("src") != src) {
          a.getJSONObject(i).put("src", src); pr.edit().putString(key, a.toString()).apply()
        }
        return
      }
      val out = org.json.JSONArray().put(org.json.JSONObject()
        .put("name", url.substringAfterLast("/").substringBefore("?").ifBlank { url })
        .put("url", url).put("time", System.currentTimeMillis()).put("src", src))
      for (i in 0 until minOf(a.length(), 9)) out.put(a.getJSONObject(i))
      pr.edit().putString(key, out.toString()).apply()
    } catch (e: Exception) {}
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent); setIntent(intent)
    intent.getStringExtra("url")?.let { if (::web.isInitialized) web.loadUrl(it) }
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    if (::web.isInitialized) web.saveState(outState)
  }
  override fun onPause() { super.onPause(); if (::web.isInitialized) web.onPause() }
  override fun onResume() { super.onResume(); if (::web.isInitialized) web.onResume() }
  override fun onDestroy() { if (::web.isInitialized) web.destroy(); super.onDestroy() }
}
