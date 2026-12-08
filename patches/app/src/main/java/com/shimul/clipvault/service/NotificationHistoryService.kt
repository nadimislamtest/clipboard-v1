package com.shimul.clipvault.service

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** Saves content Android actually exposes through posted notifications. */
class NotificationHistoryService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val extras = n.extras ?: Bundle.EMPTY
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bodyParts = linkedSetOf<String>()

        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
            line?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)
        }

        // WhatsApp, Messenger and IMO commonly use MessagingStyle.
        val savedImages = JSONArray()
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        messages?.forEachIndexed { index, item ->
            val message = item as? Bundle ?: return@forEachIndexed
            message.getCharSequence("text")?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)

            val uri = runCatching { message.getParcelable("dataUri") as? Uri }.getOrNull()
            val mime = message.getString("type").orEmpty()
            if (uri != null && mime.startsWith("image/")) {
                saveNotificationImage(uri, sbn, index)?.let(savedImages::put)
            }
        }

        val body = bodyParts.joinToString("\n").take(12000)
        if (title.isBlank() && body.isBlank() && savedImages.length() == 0) return
        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)

        NotificationHistoryStore.add(this, JSONObject().apply {
            put("id", sbn.key + ":" + sbn.postTime)
            put("package", sbn.packageName)
            put("app", appLabel)
            put("title", title)
            put("body", body)
            put("time", sbn.postTime)
            put("images", savedImages)
        })
    }

    private fun saveNotificationImage(uri: Uri, sbn: StatusBarNotification, index: Int): String? {
        return runCatching {
            val folder = File(filesDir, "notification_media").apply { mkdirs() }
            val target = File(folder, "${sbn.postTime}_${index}.img")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        total += count
                        if (total > 10L * 1024L * 1024L) {
                            target.delete()
                            return null
                        }
                        output.write(buffer, 0, count)
                    }
                }
            } ?: return null
            if (target.length() == 0L) { target.delete(); null } else target.absolutePath
        }.getOrNull()
    }
}

object NotificationHistoryStore {
    private const val PREFS = "clipvault_notification_history"
    private const val KEY = "items"
    private const val LIMIT = 2000

    @Synchronized fun add(context: Context, item: JSONObject) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        val next = JSONArray().put(item)
        for (i in 0 until minOf(old.length(), LIMIT - 1)) {
            val existing = old.optJSONObject(i) ?: continue
            if (existing.optString("id") != item.optString("id")) next.put(existing)
        }
        prefs.edit().putString(KEY, next.toString()).apply()
    }

    fun read(context: Context): List<JSONObject> {
        val array = runCatching {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        File(context.filesDir, "notification_media").deleteRecursively()
    }
}
