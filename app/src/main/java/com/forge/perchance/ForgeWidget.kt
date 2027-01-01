package com.forge.perchance
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

class ForgeWidget : AppWidgetProvider() {
  override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
    ids.forEach { update(ctx, mgr, it) }
  }
  companion object {
    val gens = listOf(
      "forge-image-lab","forge-mcp-agent","forge-mcp-client","forge-assistant","forge-kit",
      "forge-bridge","forge-forum","forge-wiki","forge-template","forge-tasks","forge-sudoku",
      "forge-solitaire","forge-chess","forge-contacts","forge-checkers","forge-calendar",
      "forge-backgammon","forge-crm","cloud-kv-plugin","cloud-kv-demo","forge-story")
    fun refresh(ctx: Context) {
      val mgr = AppWidgetManager.getInstance(ctx)
      mgr.getAppWidgetIds(ComponentName(ctx, ForgeWidget::class.java)).forEach { update(ctx, mgr, it) }
    }
    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
      val prefs = ctx.getSharedPreferences("forge", Context.MODE_PRIVATE)
      val lastUrl = prefs.getString("last_url", "https://perchance.org/forge-story")!!
      val lastName = prefs.getString("last_name", "forge-story")!!
      val daily = gens[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % gens.size]
      val v = RemoteViews(ctx.packageName, R.layout.widget_forge)
      v.setTextViewText(R.id.w_continue, "Continue  >  " + lastName)
      v.setTextViewText(R.id.w_daily, "Daily  >  " + daily)
      fun tap(viewId: Int, url: String, code: Int) {
        val i = Intent(ctx, MainActivity::class.java)
          .putExtra("url", url)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        v.setOnClickPendingIntent(viewId, PendingIntent.getActivity(
          ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
      }
      tap(R.id.w_continue, lastUrl, 1)
      tap(R.id.w_images, "https://perchance.org/forge-image-lab", 2)
      tap(R.id.w_story, "https://perchance.org/forge-story", 3)
      tap(R.id.w_chat, "https://perchance.org/forge-assistant", 4)
      tap(R.id.w_home, "file:///android_asset/home.html", 5)
      tap(R.id.w_daily, "https://perchance.org/" + daily, 6)
      mgr.updateAppWidget(id, v)
    }
  }
}
