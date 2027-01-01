package com.forge.perchance

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var tab by remember { mutableStateOf("Home") }
                Scaffold(bottomBar = {
                    NavigationBar {
                        listOf("Back", "Home", "Reload", "More").forEach {
                            NavigationBarItem(
                                selected = tab == it,
                                onClick = { tab = it },
                                icon = {},
                                label = { Text(it) }
                            )
                        }
                    }
                }) { pad ->
                    AndroidView(
                        modifier = Modifier.fillMaxSize().padding(pad),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                loadUrl("https://perchance.org/")
                            }
                        }
                    )
                }
            }
        }
    }
}
