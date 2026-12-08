package com.shimul.clipvault.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

/** Captures notification text visible to Android's notification listener API. */
class NotificationHistoryService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val extras = n.extras ?: Bundle.EMPTY
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bodyParts = linkedSetOf<String>()
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { it?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let(bodyParts::add) }
        // MessagingStyle notifications expose individual messages as Bundles.
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        messages?.forEach { item ->
            val b = item as? Bundle ?: return@forEach
            b.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(bodyParts::add)
        }
        val body = bodyParts.joinToString("\n").take(8000)
        if (title.isBlank() && body.isBlank()) return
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
        })
    }
}

object NotificationHistoryStore {
    private const val PREFS = "clipvault_notification_history"
    private const val KEY = "items"
    private const val LIMIT = 2000

    @Synchronized fun add(context: android.content.Context, item: JSONObject) {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        val old = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        val next = JSONArray().put(item)
        for (i in 0 until minOf(old.length(), LIMIT - 1)) {
            val existing = old.optJSONObject(i) ?: continue
            if (existing.optString("id") != item.optString("id")) next.put(existing)
        }
        prefs.edit().putString(KEY, next.toString()).apply()
    }

    fun read(context: android.content.Context): List<JSONObject> {
        val array = runCatching { JSONArray(context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString(KEY, "[]")) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    fun clear(context: android.content.Context) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
