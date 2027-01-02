package com.forge.perchance

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    ForgeWidget.refresh(ctx)
    ForgeGenWidget.refreshAll(ctx)
    CreateWidget.refreshAll(ctx); SyncWidget.refreshAll(ctx)
    InstancesWidget.refreshAll(ctx); UploadsWidget.refreshAll(ctx); DownloadsWidget.refreshAll(ctx)
  }
}
