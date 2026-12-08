from pathlib import Path

def edit(path, old, new):
    p = Path(path)
    s = p.read_text()
    if old not in s:
        raise SystemExit(f"Patch anchor not found in {path}: {old[:80]!r}")
    p.write_text(s.replace(old, new, 1))

# Version bump keeps the same applicationId so Android treats this as an update.
p = Path("app/build.gradle.kts")
s = p.read_text().replace("versionCode = 1", "versionCode = 2").replace('versionName = "1.0.0"', 'versionName = "1.1.0"')
p.write_text(s)

# Add the NotificationListenerService declaration.
p = Path("app/src/main/AndroidManifest.xml")
s = p.read_text()
anchor = '        <receiver\n            android:name=".service.BootReceiver"'
service = '''        <service
            android:name=".service.NotificationHistoryService"
            android:label="ClipVault Notification History"
            android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.service.notification.NotificationListenerService" />
            </intent-filter>
        </service>

'''
if anchor not in s:
    raise SystemExit("Manifest service insertion point not found")
p.write_text(s.replace(anchor, service + anchor, 1))

# Add navigation entry without replacing the existing clipboard screen.
p = Path("app/src/main/java/com/shimul/clipvault/MainActivity.kt")
s = p.read_text()
s = s.replace("import com.shimul.clipvault.ui.MainViewModel", "import com.shimul.clipvault.ui.MainViewModel\nimport com.shimul.clipvault.ui.NotificationHistoryScreen", 1)
s = s.replace('''                        "settings" -> SettingsScreen(vm, onBack = { screen = "home" })
                        else -> HomeScreen(vm, onOpenSettings = { screen = "settings" })''', '''                        "settings" -> SettingsScreen(vm, onBack = { screen = "home" })
                        "notifications" -> NotificationHistoryScreen(onBack = { screen = "home" })
                        else -> HomeScreen(vm, onOpenSettings = { screen = "settings" }, onOpenNotifications = { screen = "notifications" })''', 1)
p.write_text(s)

p = Path("app/src/main/java/com/shimul/clipvault/ui/HomeScreen.kt")
s = p.read_text()
s = s.replace("import androidx.compose.material.icons.filled.Settings", "import androidx.compose.material.icons.filled.Settings\nimport androidx.compose.material.icons.filled.Notifications", 1)
s = s.replace("fun HomeScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {", "fun HomeScreen(vm: MainViewModel, onOpenSettings: () -> Unit, onOpenNotifications: () -> Unit) {", 1)
s = s.replace('''                        IconButton(onClick = { confirmClear = true }, enabled = total > 0)''', '''                        IconButton(onClick = onOpenNotifications) { Icon(Icons.Default.Notifications, "Notification history") }
                        IconButton(onClick = { confirmClear = true }, enabled = total > 0)''', 1)
p.write_text(s)
