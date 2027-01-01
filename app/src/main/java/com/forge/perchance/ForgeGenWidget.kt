package com.forge.perchance
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ForgeGenWidget : AppWidgetProvider() {
  override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
    ids.forEach { update(ctx, mgr, it) }
  }
  override fun onDeleted(ctx: Context, ids: IntArray) {
    val e = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE).edit()
    ids.forEach { e.remove("gen_widget_" + it) }
    e.apply()
  }
  companion object {
    fun slugOf(raw: String): String? {
      var s = raw.trim()
      s = s.removePrefix("https://").removePrefix("http://")
      s = s.removePrefix("www.").removePrefix("perchance.org/")
      s = s.substringBefore("/").substringBefore("#").substringBefore("?").trim()
      return if (s.matches(Regex("[A-Za-z0-9_-]+"))) s else null
    }
    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
      val slug = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE)
        .getString("gen_widget_" + id, "forge-story")!!
      val v = RemoteViews(ctx.packageName, R.layout.widget_gen)
      v.setTextViewText(R.id.w_gen_name, slug)
      val i = Intent(ctx, MainActivity::class.java)
        .putExtra("url", "https://perchance.org/" + slug)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      v.setOnClickPendingIntent(R.id.w_gen_name, PendingIntent.getActivity(
        ctx, 1000 + id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
      mgr.updateAppWidget(id, v)
    }
  }
}
