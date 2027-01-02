package com.forge.perchance

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import org.json.JSONArray

object WidgetTap {
  fun open(ctx: Context, v: RemoteViews, viewId: Int, url: String, code: Int) {
    val i = Intent(ctx, MainActivity::class.java).putExtra("url", url)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    v.setOnClickPendingIntent(viewId, PendingIntent.getActivity(
      ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
  }
  fun copy(ctx: Context, v: RemoteViews, viewId: Int, text: String, code: Int) {
    val i = Intent(ctx, CopyReceiver::class.java).putExtra("text", text)
    v.setOnClickPendingIntent(viewId, PendingIntent.getBroadcast(
      ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
  }
  fun download(ctx: Context, v: RemoteViews, viewId: Int, url: String, name: String, code: Int) {
    val i = Intent(ctx, DownloadReceiver::class.java).putExtra("url", url).putExtra("name", name)
    v.setOnClickPendingIntent(viewId, PendingIntent.getBroadcast(
      ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
  }

  fun rows(ctx: Context, key: String): JSONArray =
    try { JSONArray(ctx.getSharedPreferences("forge", Context.MODE_PRIVATE).getString(key, "[]")) }
    catch (e: Exception) { JSONArray() }
  fun ago(t: Long): String {
    if (t <= 0) return "Never synced yet"
    val m = (System.currentTimeMillis() - t) / 60000
    return when {
      m < 1 -> "Synced just now"
      m < 60 -> "Synced " + m + "m ago"
      m < 1440 -> "Synced " + (m / 60) + "h ago"
      else -> "Synced " + (m / 1440) + "d ago"
    }
  }
}

class CopyReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    val text = intent.getStringExtra("text") ?: return
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Forge", text))
    Toast.makeText(ctx, "Link copied", Toast.LENGTH_SHORT).show()
  }
}

abstract class BaseWidget : AppWidgetProvider() {
  override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
    ids.forEach { mgr.updateAppWidget(it, build(ctx)) }
  }
  abstract fun build(ctx: Context): RemoteViews
  fun refresh(ctx: Context, cls: Class<*>) {
    val mgr = AppWidgetManager.getInstance(ctx)
    mgr.getAppWidgetIds(ComponentName(ctx, cls)).forEach { mgr.updateAppWidget(it, build(ctx)) }
  }
}

class CreateWidget : BaseWidget() {
  override fun build(ctx: Context): RemoteViews {
    val v = RemoteViews(ctx.packageName, R.layout.widget_create)
    WidgetTap.open(ctx, v, R.id.w_c_blank, "https://perchance.org/minimal#edit", 101)
    WidgetTap.open(ctx, v, R.id.w_c_story, "https://perchance.org/forge-story", 102)
    WidgetTap.open(ctx, v, R.id.w_c_images, "https://perchance.org/forge-image-lab", 103)
    return v
  }
  companion object { fun refreshAll(ctx: Context) = CreateWidget().refresh(ctx, CreateWidget::class.java) }
}

class SyncWidget : BaseWidget() {
  override fun build(ctx: Context): RemoteViews {
    val p = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE)
    val v = RemoteViews(ctx.packageName, R.layout.widget_sync)
    val em = p.getString("drive_email", "") ?: ""
    v.setTextViewText(R.id.w_s_who, if (em.isEmpty()) "Not signed in" else em)
    v.setTextViewText(R.id.w_s_when, WidgetTap.ago(p.getLong("last_sync", 0)) + "  >  Sync")
    WidgetTap.open(ctx, v, R.id.w_s_who, "file:///android_asset/home.html", 111)
    WidgetTap.open(ctx, v, R.id.w_s_when, "file:///android_asset/home.html", 112)
    return v
  }
  companion object { fun refreshAll(ctx: Context) = SyncWidget().refresh(ctx, SyncWidget::class.java) }
}

class InstancesWidget : BaseWidget() {
  override fun build(ctx: Context): RemoteViews {
    val v = RemoteViews(ctx.packageName, R.layout.widget_instances)
    val list = ForgeInstances.list(ctx, false)
    val ids = listOf(R.id.w_i_0, R.id.w_i_1, R.id.w_i_2, R.id.w_i_3)
    ids.forEachIndexed { n, id ->
      if (n < list.size) {
        v.setTextViewText(id, list[n].optString("name").ifBlank { list[n].optString("url") })
        WidgetTap.open(ctx, v, id, list[n].optString("url"), 120 + n)
      } else {
        v.setTextViewText(id, if (n == 0) "No saved instances yet" else "")
        WidgetTap.open(ctx, v, id, "file:///android_asset/home.html", 120 + n)
      }
    }
    return v
  }
  companion object { fun refreshAll(ctx: Context) = InstancesWidget().refresh(ctx, InstancesWidget::class.java) }
}

class UploadsWidget : BaseWidget() {
  override fun build(ctx: Context): RemoteViews {
    val v = RemoteViews(ctx.packageName, R.layout.widget_uploads)
    val a = WidgetTap.rows(ctx, "uploads_v1")
    val rowIds = listOf(R.id.w_u_row0, R.id.w_u_row1, R.id.w_u_row2)
    val imgIds = listOf(R.id.w_u_img0, R.id.w_u_img1, R.id.w_u_img2)
    val nameIds = listOf(R.id.w_u_name0, R.id.w_u_name1, R.id.w_u_name2)
    val srcIds = listOf(R.id.w_u_src0, R.id.w_u_src1, R.id.w_u_src2)
    val dlIds = listOf(R.id.w_u_dl0, R.id.w_u_dl1, R.id.w_u_dl2)
    val cpIds = listOf(R.id.w_u_cp0, R.id.w_u_cp1, R.id.w_u_cp2)
    v.setViewVisibility(R.id.w_u_empty, if (a.length() == 0) android.view.View.VISIBLE else android.view.View.GONE)
    rowIds.forEachIndexed { n, rowId ->
      if (n < a.length()) {
        val o = a.getJSONObject(n)
        val url = o.optString("url"); val name = o.optString("name").ifBlank { url.substringAfterLast("/") }
        v.setViewVisibility(rowId, android.view.View.VISIBLE)
        v.setTextViewText(nameIds[n], name)
        val whenStr = if (o.optLong("time") > 0) " · " + java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US).format(java.util.Date(o.optLong("time"))) else ""
        v.setTextViewText(srcIds[n], "from " + o.optString("src", "forge-uploads") + whenStr + " · no expiry")
        WidgetTap.download(ctx, v, dlIds[n], url, name, 150 + n)
        WidgetTap.copy(ctx, v, cpIds[n], url, 160 + n)
        val f = java.io.File(ctx.cacheDir, "thumb_" + url.hashCode() + ".img")
        val fail = java.io.File(ctx.cacheDir, "thumb_" + url.hashCode() + ".fail")
        if (f.exists()) {
          try {
            val bm = android.graphics.BitmapFactory.decodeFile(f.absolutePath)
            if (bm != null) v.setImageViewBitmap(imgIds[n], android.graphics.Bitmap.createScaledBitmap(bm, 144, 144, true))
          } catch (e: Exception) {}
        } else if (!fail.exists() && Regex("(?i)\\.(png|jpe?g|webp|gif)").containsMatchIn(url)) {
          Thread {
            try {
              val bytes = java.net.URL(url).openStream().readBytes()
              f.writeBytes(bytes); refreshAll(ctx)
            } catch (e: Exception) { try { fail.createNewFile() } catch (e2: Exception) {} }
          }.start()
        }
      } else {
        v.setViewVisibility(rowId, android.view.View.GONE)
      }
    }
    WidgetTap.open(ctx, v, R.id.w_u_new, "https://perchance.org/forge-uploads", 139)
    return v
  }
  companion object { fun refreshAll(ctx: Context) = UploadsWidget().refresh(ctx, UploadsWidget::class.java) }
}

class DownloadReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    val url = intent.getStringExtra("url") ?: return
    val name = (intent.getStringExtra("name") ?: url.substringAfterLast("/"))
      .replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "forge-download" }
    try {
      val req = android.app.DownloadManager.Request(android.net.Uri.parse(url))
        .setTitle(name).setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "Forge/" + name)
      (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager).enqueue(req)
      Toast.makeText(ctx, "Downloading " + name, Toast.LENGTH_SHORT).show()
    } catch (e: Exception) { Toast.makeText(ctx, "Download failed", Toast.LENGTH_SHORT).show() }
  }
}

class DownloadsWidget : BaseWidget() {
  override fun build(ctx: Context): RemoteViews {
    val v = RemoteViews(ctx.packageName, R.layout.widget_downloads)
    val a = WidgetTap.rows(ctx, "downloads_v1")
    val ids = listOf(R.id.w_d_0, R.id.w_d_1, R.id.w_d_2)
    ids.forEachIndexed { n, id ->
      if (n < a.length()) {
        val o = a.getJSONObject(n)
        v.setTextViewText(id, o.optString("name").ifBlank { o.optString("url") })
        WidgetTap.open(ctx, v, id, o.optString("url"), 140 + n)
      } else {
        v.setTextViewText(id, if (n == 0) "No downloads yet" else "")
      }
    }
    return v
  }
  companion object { fun refreshAll(ctx: Context) = DownloadsWidget().refresh(ctx, DownloadsWidget::class.java) }
}
