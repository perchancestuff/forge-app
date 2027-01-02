package com.forge.perchance
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import java.io.File
import java.net.HttpURLConnection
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
      var s = raw.trim().lowercase()
      s = s.removePrefix("https://").removePrefix("http://")
      if (s.matches(Regex("([a-z0-9-]+\\.)*perchance\\.org/?"))) return null
      s = s.replace(Regex("^([a-z0-9-]+\\.)*perchance\\.org/"), "")
      s = s.substringBefore("/").substringBefore("#").substringBefore("?").trim()
      s = try { java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") } catch (e: Exception) { s }
      s = s.replace(Regex("[^a-z0-9_]+"), "-").trim('-')
      return if (s.matches(Regex("[a-z0-9_-]+"))) s else null
    }
    fun refreshAll(ctx: Context) {
      val mgr = AppWidgetManager.getInstance(ctx)
      mgr.getAppWidgetIds(ComponentName(ctx, ForgeGenWidget::class.java))
        .forEach { update(ctx, mgr, it) }
    }
    private fun cacheFile(ctx: Context, slug: String): File {
      return File(ctx.filesDir, "widget_cover_" + slug + ".jpg")
    }
    private fun isStale(prefs: SharedPreferences, slug: String): Boolean {
      val fetched = prefs.getLong("meta_fetched_" + slug, 0)
      return System.currentTimeMillis() - fetched > 6 * 60 * 60 * 1000
    }
    private fun decodeDownscaled(file: File): Bitmap? {
      val bounds = BitmapFactory.Options()
      bounds.inJustDecodeBounds = true
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      var sample = 1
      while (bounds.outWidth / (sample * 2) >= 800) sample *= 2
      val opts = BitmapFactory.Options()
      opts.inSampleSize = sample
      val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
      if (bmp.width > 800) {
        return Bitmap.createScaledBitmap(bmp, 800, bmp.height * 800 / bmp.width, true)
      }
      return bmp
    }
    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
      updateInternal(ctx, mgr, id, true)
    }
    private fun updateInternal(ctx: Context, mgr: AppWidgetManager, id: Int, allowFetch: Boolean) {
      val prefs = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE)
      val slug = prefs.getString("gen_widget_" + id, "forge-story")!!
      val title = prefs.getString("meta_title_" + slug, slug)!!
      val desc = prefs.getString("meta_desc_" + slug, "tap to open")!!
      val image = prefs.getString("meta_image_" + slug, "")!!
      val v = RemoteViews(ctx.packageName, R.layout.widget_gen)
      v.setTextViewText(R.id.w_gen_name, title)
      v.setTextViewText(R.id.w_gen_desc, desc)
      val cache = cacheFile(ctx, slug)
      if (cache.exists()) {
        val bmp = decodeDownscaled(cache)
        if (bmp != null) {
          v.setViewVisibility(R.id.w_gen_image, View.VISIBLE)
          v.setImageViewBitmap(R.id.w_gen_image, bmp)
        }
      }
      val i = Intent(ctx, MainActivity::class.java)
        .putExtra("url", "https://perchance.org/" + slug)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      val pi = PendingIntent.getActivity(ctx, 1000 + id, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      v.setOnClickPendingIntent(R.id.w_gen_root, pi)
      v.setOnClickPendingIntent(R.id.w_gen_name, pi)
      mgr.updateAppWidget(id, v)
      if (!allowFetch) return
      val cachedUrl = prefs.getString("meta_image_cached_" + slug, "")!!
      if (image.isEmpty() || cachedUrl != image || !cache.exists() || isStale(prefs, slug)) {
        Thread { refreshMetaAndCover(ctx, mgr, id, slug) }.start()
      }
    }
    private fun harvest(ctx: Context, slug: String) {
      val conn = URL("https://perchance.org/" + slug).openConnection() as HttpURLConnection
      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
      conn.connectTimeout = 8000
      conn.readTimeout = 8000
      val html = conn.inputStream.bufferedReader().readText().take(300000)
      fun og(prop: String): String {
        val a = Regex("<meta[^>]+(?:property|name)=\"" + prop + "\"[^>]+content=\"([^\"]*)\"").find(html)?.groupValues?.get(1)
        val b = Regex("<meta[^>]+content=\"([^\"]*)\"[^>]+(?:property|name)=\"" + prop + "\"").find(html)?.groupValues?.get(1)
        return (a ?: b ?: "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").trim()
      }
      val title = og("og:title")
      val desc = og("og:description").ifBlank { og("description") }
      val img = og("og:image")
      if (title.contains("Just a moment")) return
      if (title.isEmpty() && img.isEmpty()) return
      val ed = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE).edit()
      if (title.isNotEmpty()) ed.putString("meta_title_" + slug, title)
      if (desc.isNotBlank()) ed.putString("meta_desc_" + slug, desc)
      if (img.startsWith("http")) ed.putString("meta_image_" + slug, img)
      ed.putLong("meta_fetched_" + slug, System.currentTimeMillis())
      ed.apply()
    }
    private fun refreshMetaAndCover(ctx: Context, mgr: AppWidgetManager, id: Int, slug: String) {
      try {
        val prefs = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE)
        var image = prefs.getString("meta_image_" + slug, "")!!
        if (image.isEmpty() || isStale(prefs, slug)) {
          harvest(ctx, slug)
          image = prefs.getString("meta_image_" + slug, "")!!
        }
        val cache = cacheFile(ctx, slug)
        val cachedUrl = prefs.getString("meta_image_cached_" + slug, "")!!
        if (image.startsWith("http") && (cachedUrl != image || !cache.exists())) {
          val bytes = URL(image).openStream().use { it.readBytes() }
          val tmp = File(ctx.filesDir, "widget_cover_" + slug + ".tmp")
          tmp.writeBytes(bytes)
          if (cache.exists()) cache.delete()
          tmp.renameTo(cache)
          prefs.edit().putString("meta_image_cached_" + slug, image).apply()
        }
        updateInternal(ctx, mgr, id, false)
      } catch (e: Exception) {}
    }
  }
}
