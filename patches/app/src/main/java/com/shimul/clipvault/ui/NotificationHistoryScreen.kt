package com.shimul.clipvault.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.shimul.clipvault.service.NotificationHistoryStore
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationHistoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var entries by remember { mutableStateOf(NotificationHistoryStore.read(context)) }
    var query by remember { mutableStateOf("") }
    var showClear by remember { mutableStateOf(false) }
    fun refresh() { entries = NotificationHistoryStore.read(context) }
    fun accessGranted(): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(":").any { it.contains(context.packageName, ignoreCase = true) }
    }
    var granted by remember { mutableStateOf(accessGranted()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { granted = accessGranted(); refresh() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val filtered = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter {
            listOf(it.optString("app"), it.optString("title"), it.optString("body"))
                .any { value -> value.contains(query, true) }
        }
    }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text("Notification History")
                    Text("${entries.size} saved notifications", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = { refresh(); granted = accessGranted() }) { Icon(Icons.Default.Refresh, "Refresh") }
                IconButton(onClick = { showClear = true }, enabled = entries.isNotEmpty()) {
                    Icon(Icons.Default.DeleteSweep, "Clear history")
                }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!granted) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Notifications, null); Spacer(Modifier.width(8.dp))
                            Text("Enable Notification Access", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("ClipVault saves notification text and any image attachment Android makes available. It cannot recover older notifications or content hidden by the sending app.",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }) { Text("Open Notification Access") }
                    }
                }
            } else {
                Text("Notification Access is enabled • WhatsApp, IMO & Messenger supported",
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                Text("Only content delivered to Android notifications can be saved.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                shape = RoundedCornerShape(26.dp), placeholder = { Text("Search app or message") },
                leadingIcon = { Icon(Icons.Default.Search, null) })
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(if (entries.isEmpty()) "No notifications saved yet" else "No matching notifications",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.optString("id") }) { item -> NotificationCard(item) }
                }
            }
        }
    }
    if (showClear) AlertDialog(
        onDismissRequest = { showClear = false },
        title = { Text("Clear notification history?") },
        text = { Text("This permanently deletes saved notification records and notification images from this device.") },
        confirmButton = {
            TextButton(onClick = { NotificationHistoryStore.clear(context); refresh(); showClear = false }) {
                Text("Clear", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { showClear = false }) { Text("Cancel") } }
    )
}

@Composable
private fun NotificationCard(item: JSONObject) {
    val app = item.optString("app", item.optString("package"))
    val title = item.optString("title")
    val body = item.optString("body")
    val time = item.optLong("time")
    val images = item.optJSONArray("images")
    Card(Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(app, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleSmall)
            if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodyMedium)
            if (images != null && images.length() > 0) {
                for (index in 0 until images.length()) {
                    val path = images.optString(index)
                    val bitmap = remember(path) {
                        runCatching { BitmapFactory.decodeFile(File(path).absolutePath)?.asImageBitmap() }.getOrNull()
                    }
                    bitmap?.let {
                        Image(bitmap = it, contentDescription = "Saved notification image",
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp))
                    }
                }
            }
        }
    }
}
