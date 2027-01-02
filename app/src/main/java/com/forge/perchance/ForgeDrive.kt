package com.forge.perchance

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object ForgeDrive {
  const val REQ = 4711
  private var pending: ((String) -> Unit)? = null

  fun enabled(c: Context) =
    c.getSharedPreferences("forge", Context.MODE_PRIVATE)
      .getBoolean("drive_enabled", false)

  fun sync(a: Activity, interactive: Boolean, done: (String) -> Unit) {
    val req = AuthorizationRequest.builder()
      .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
      .build()
    Identity.getAuthorizationClient(a).authorize(req)
      .addOnSuccessListener { r ->
        when {
          r.hasResolution() && interactive -> {
            pending = done
            try {
              a.startIntentSenderForResult(r.pendingIntent!!.intentSender, REQ, null, 0, 0, 0)
            } catch (e: Exception) { done("Sign-in failed: " + e.message) }
          }
          r.hasResolution() -> done("Google Drive not connected")
          else -> {
            val t = r.accessToken
            if (t.isNullOrEmpty()) done("No Google token")
            else Thread { done(run(a, t)) }.start()
          }
        }
      }
      .addOnFailureListener { done("Google sign-in failed: " + it.message) }
  }

  fun handleResult(a: Activity, code: Int, data: Intent?, onDone: (String) -> Unit): Boolean {
    if (code != REQ) return false
    val done = pending ?: onDone
    pending = null
    try {
      val r = Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data)
      val t = r.accessToken
      if (t.isNullOrEmpty()) done("Google sign-in cancelled")
      else Thread { done(run(a, t)) }.start()
    } catch (e: Exception) { done("Google sign-in cancelled") }
    return true
  }

  private fun http(method: String, url: String, token: String,
                   body: ByteArray? = null, type: String? = null): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.requestMethod = method
    c.setRequestProperty("Authorization", "Bearer " + token)
    if (type != null) c.setRequestProperty("Content-Type", type)
    c.connectTimeout = 15000; c.readTimeout = 15000
    if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
    val s = if (c.responseCode in 200..299) c.inputStream else c.errorStream
    val text = s?.bufferedReader()?.readText() ?: ""
    if (c.responseCode !in 200..299) throw Exception("Drive " + c.responseCode + " " + text.take(160))
    return text
  }

  private fun run(a: Activity, token: String): String {
    return try {
      val q = "name%3D%27forge-instances.json%27"
      val list = JSONObject(http("GET",
        "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=" + q + "&fields=files(id)",
        token))
      val files = list.optJSONArray("files")
      val id = if (files != null && files.length() > 0)
        files.getJSONObject(0).optString("id") else ""
      if (id.isNotEmpty()) {
        val remote = http("GET",
          "https://www.googleapis.com/drive/v3/files/" + id + "?alt=media", token)
        if (remote.isNotBlank()) ForgeInstances.merge(a, JSONArray(remote))
      }
      val data = ForgeInstances.all(a).toString().toByteArray()
      if (id.isNotEmpty()) {
        http("PATCH",
          "https://www.googleapis.com/upload/drive/v3/files/" + id + "?uploadType=media",
          token, data, "application/json")
      } else {
        val b = "forge-boundary-4711"
        val meta = JSONObject().put("name", "forge-instances.json")
          .put("parents", JSONArray().put("appDataFolder")).toString()
        val body = ("--" + b + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" +
          meta + "\r\n--" + b + "\r\nContent-Type: application/json\r\n\r\n")
          .toByteArray() + data + ("\r\n--" + b + "--").toByteArray()
        http("POST",
          "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart",
          token, body, "multipart/related; boundary=" + b)
      }
      val ed = a.getSharedPreferences("forge", Context.MODE_PRIVATE).edit()
        .putBoolean("drive_enabled", true).putLong("last_sync", System.currentTimeMillis())
      try {
        val u = JSONObject(http("GET",
          "https://www.googleapis.com/drive/v3/about?fields=user(displayName,emailAddress,photoLink)",
          token)).optJSONObject("user")
        if (u != null) ed.putString("drive_name", u.optString("displayName"))
          .putString("drive_email", u.optString("emailAddress"))
          .putString("drive_photo", u.optString("photoLink"))
      } catch (e: Exception) {}
      ed.apply()
      "Synced to your Google Drive"
    } catch (e: Exception) { "Drive sync failed: " + e.message }
  }
}
