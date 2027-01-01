package com.forge.perchance
import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ForgeInstances {
  private fun prefs(c: Context) =
    c.getSharedPreferences("forge", Context.MODE_PRIVATE)

  fun deviceId(c: Context): String {
    val p = prefs(c)
    return p.getString("device_id", null) ?: UUID.randomUUID().toString().also {
      p.edit().putString("device_id", it).apply()
    }
  }

  fun deviceName(c: Context): String =
    prefs(c).getString("device_name", null)
      ?: (Build.MANUFACTURER + " " + Build.MODEL).trim()

  fun all(c: Context): JSONArray =
    try { JSONArray(prefs(c).getString("instances_v1", "[]")) }
    catch (e: Exception) { JSONArray() }

  private fun save(c: Context, a: JSONArray) =
    prefs(c).edit().putString("instances_v1", a.toString()).apply()

  fun list(c: Context, allDevices: Boolean): List<JSONObject> {
    val me = deviceId(c); val out = mutableListOf<JSONObject>()
    val a = all(c)
    for (i in 0 until a.length()) {
      val o = a.getJSONObject(i)
      if (o.optBoolean("deleted")) continue
      if (!allDevices && o.optString("deviceId") != me) continue
      out.add(o)
    }
    return out.sortedByDescending { it.optLong("updatedAt") }
  }

  fun upsert(c: Context, name: String, url: String): JSONObject {
    val a = all(c); val me = deviceId(c)
    for (i in 0 until a.length()) {
      val o = a.getJSONObject(i)
      if (!o.optBoolean("deleted") && o.optString("deviceId") == me
          && o.optString("url") == url) {
        o.put("name", name); o.put("updatedAt", System.currentTimeMillis())
        o.put("deviceName", deviceName(c)); save(c, a); return o
      }
    }
    val o = JSONObject()
      .put("id", UUID.randomUUID().toString())
      .put("deviceId", me).put("deviceName", deviceName(c))
      .put("name", name).put("url", url)
      .put("updatedAt", System.currentTimeMillis())
      .put("deleted", false)
    a.put(o); save(c, a); return o
  }

  fun delete(c: Context, id: String) {
    val a = all(c)
    for (i in 0 until a.length()) {
      val o = a.getJSONObject(i)
      if (o.optString("id") == id) {
        o.put("deleted", true)
        o.put("updatedAt", System.currentTimeMillis())
      }
    }
    save(c, a)
  }

  fun merge(c: Context, remote: JSONArray) {
    val byId = mutableMapOf<String, JSONObject>()
    fun add(a: JSONArray) {
      for (i in 0 until a.length()) {
        val o = a.getJSONObject(i); val id = o.optString("id")
        if (id.isEmpty()) continue
        val old = byId[id]
        if (old == null || o.optLong("updatedAt") > old.optLong("updatedAt"))
          byId[id] = o
      }
    }
    add(all(c)); add(remote)
    val out = JSONArray(); byId.values.forEach { out.put(it) }
    save(c, out)
  }

  fun syncCode(c: Context): String {
    val p = prefs(c)
    return p.getString("sync_code", null) ?: run {
      val chars = "abcdefghjkmnpqrstuvwxyz23456789"
      val code = "forge-" + (1..12).map { chars.random() }
        .chunked(4).joinToString("-") { it.joinToString("") }
      p.edit().putString("sync_code", code).apply(); code
    }
  }

  fun setSyncCode(c: Context, code: String) =
    prefs(c).edit().putString("sync_code", code.trim()).apply()

  fun syncUrl(c: Context): String =
    prefs(c).getString("sync_url", "") ?: ""

  fun setSyncUrl(c: Context, url: String) =
    prefs(c).edit().putString("sync_url", url.trim().trimEnd('/')).apply()

  fun sync(c: Context, done: (String) -> Unit) {
    if (c is android.app.Activity && ForgeDrive.enabled(c)) { ForgeDrive.sync(c, false, done); return }
    val base = syncUrl(c)
    if (base.isEmpty()) { done("No sync URL set yet"); return }
    Thread {
      try {
        val conn = java.net.URL(base + "/sync").openConnection()
          as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("X-Sync-Code", syncCode(c))
        conn.connectTimeout = 10000; conn.readTimeout = 10000
        conn.doOutput = true
        val body = JSONObject().put("instances", all(c)).toString()
        conn.outputStream.use { it.write(body.toByteArray()) }
        val text = conn.inputStream.bufferedReader().readText()
        val remote = JSONObject(text).optJSONArray("instances")
        if (remote != null) merge(c, remote)
        done("Synced")
      } catch (e: Exception) { done("Sync failed: " + e.message) }
    }.start()
  }
}
