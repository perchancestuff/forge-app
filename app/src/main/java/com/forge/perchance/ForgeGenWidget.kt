package com.forge.perchance
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import java.net.URL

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
    fun refreshAll(ctx: Context) {
      val mgr = AppWidgetManager.getInstance(ctx)
      mgr.getAppWidgetIds(ComponentName(ctx, ForgeGenWidget::class.java))
        .forEach { update(ctx, mgr, it) }
    }
    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
      val prefs = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE)
      val slug = prefs.getString("gen_widget_" + id, "forge-story")!!
      val title = prefs.getString("meta_title_" + slug, slug)!!
      val desc = prefs.getString("meta_desc_" + slug, "tap to open")!!
      val image = prefs.getString("meta_image_" + slug, "")!!
      val v = RemoteViews(ctx.packageName, R.layout.widget_gen)
      v.setTextViewText(R.id.w_gen_name, title)
      v.setTextViewText(R.id.w_gen_desc, desc)
      val i = Intent(ctx, MainActivity::class.java)
        .putExtra("url", "https://perchance.org/" + slug)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      val pi = PendingIntent.getActivity(ctx, 1000 + id, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      v.setOnClickPendingIntent(R.id.w_gen_root, pi)
      v.setOnClickPendingIntent(R.id.w_gen_name, pi)
      mgr.updateAppWidget(id, v)
      if (image.startsWith("http")) Thread {
        try {
          val raw = URL(image).openStream().use { BitmapFactory.decodeStream(it) }
          val bmp = if (raw != null && raw.width > 800)
            【entity-android¦canonical_name=Android】.graphics.Bitmap.createScaledBitmap(raw, 800, raw.height * 800 / raw.width, true) else raw
          if (bmp != null) {
            v.setViewVisibility(R.id.w_gen_image, View.VISIBLE)
            v.setImageViewBitmap(R.id.w_gen_image, bmp)
            mgr.updateAppWidget(id, v)
          }
        } catch (e: Exception) {}
      }.start()
    }
  }
}
