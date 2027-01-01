package com.forge.perchance

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val HOME = "file:///android_asset/home.html"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val web = WebView(this).apply {
      layoutParams = ViewGroup.LayoutParams(-1, -1)
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.useWideViewPort = true
      settings.loadWithOverviewMode = true
      webViewClient = WebViewClient()
      webChromeClient = WebChromeClient()
      loadUrl(HOME)
    }
    setContent {
      MaterialTheme(colorScheme = darkColorScheme()) {
        var menu by remember { mutableStateOf(false) }
        var desktop by remember { mutableStateOf(false) }
        BackHandler { if (web.canGoBack()) web.goBack() else finish() }
        Scaffold(bottomBar = {
          NavigationBar {
            listOf("‹" to "Back", "⌂" to "Home", "↻" to "Reload", "⋮" to "More").forEach { (icon, name) ->
              NavigationBarItem(
                selected = false,
                icon = { Text(icon) },
                label = { Text(name) },
                onClick = {
                  when (name) {
                    "Back" -> if (web.canGoBack()) web.goBack()
                    "Home" -> web.loadUrl(HOME)
                    "Reload" -> web.reload()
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
              DropdownMenuItem(text = { Text("Share page") }, onClick = {
                menu = false
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                  .putExtra(Intent.EXTRA_TEXT, web.url)
                startActivity(Intent.createChooser(send, "Share"))
              })
            }
          }
        }) { pad ->
          AndroidView(factory = { web }, modifier = Modifier.fillMaxSize().padding(pad))
        }
      }
    }
  }
}
