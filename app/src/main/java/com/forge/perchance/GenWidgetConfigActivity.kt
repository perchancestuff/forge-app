package com.forge.perchance
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.*

class GenWidgetConfigActivity : Activity() {
  private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setResult(RESULT_CANCELED)
    widgetId = intent?.extras?.getInt(
      AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
      ?: AppWidgetManager.INVALID_APPWIDGET_ID
    if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

    val pad = (24 * resources.displayMetrics.density).toInt()
    val root = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad)
      setBackgroundColor(Color.parseColor("#121212"))
    }
    root.addView(TextView(this).apply {
      text = "Your generator"; textSize = 24f; setTextColor(Color.WHITE)
    })
    root.addView(TextView(this).apply {
      text = "Type a slug like forge-story, or paste a perchance.org link."
      textSize = 15f; setTextColor(Color.parseColor("#A8A8AD"))
      setPadding(0, pad / 2, 0, pad)
    })
    val input = EditText(this).apply {
      hint = "forge-story  or  https://perchance.org/forge-story"
      setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#66666A"))
      isSingleLine = true
    }
    root.addView(input)
    val error = TextView(this).apply {
      setTextColor(Color.parseColor("#FF8A3D")); setPadding(0, pad / 2, 0, 0)
    }
    root.addView(error)
    root.addView(Button(this).apply {
      text = "Add widget"; gravity = Gravity.CENTER
      setOnClickListener {
        val slug = ForgeGenWidget.slugOf(input.text.toString())
        if (slug == null) {
          error.text = "That does not look like a slug or perchance.org link."
          return@setOnClickListener
        }
        getSharedPreferences("forge", MODE_PRIVATE).edit()
          .putString("gen_widget_" + widgetId, slug).apply()
        ForgeGenWidget.update(this@GenWidgetConfigActivity,
          AppWidgetManager.getInstance(this@GenWidgetConfigActivity), widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
      }
    })
    setContentView(root)
  }
}
