package com.hosny.callrouter

import android.Manifest
import android.app.AppOpsManager
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    override fun onResume() { super.onResume(); refresh++ }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        refresh++
    }

    private fun hasBluetooth() =
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun hasCallControl() = runCatching {
        getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
            "android:manage_ongoing_calls", Process.myUid(), packageName
        ) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    private fun devices(): List<String> = if (!hasBluetooth()) emptyList() else
        getSystemService(BluetoothManager::class.java).adapter?.bondedDevices
            ?.mapNotNull { it.alias ?: it.name } ?: emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!hasBluetooth()) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize()) { key(refresh) { Screen() } }
                }
            }
        }
    }

    @Composable
    private fun Screen() {
        val p = prefs()
        var enabled by remember { mutableStateOf(p.getBoolean("enabled", true)) }
        var carOnly by remember { mutableStateOf(p.getBoolean("carOnly", true)) }
        var output by remember { mutableStateOf(p.getString("output", "buds")) }
        var device by remember { mutableStateOf(p.getString("device", "")) }
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("توجيه المكالمات", style = MaterialTheme.typography.headlineSmall)
            Toggle("التحويل التلقائي", enabled) { enabled = it; p.edit().putBoolean("enabled", it).apply() }
            Toggle("مع Android Auto فقط", carOnly) { carOnly = it; p.edit().putBoolean("carOnly", it).apply() }
            HorizontalDivider()
            Text("المكالمة تتحول على", style = MaterialTheme.typography.titleMedium)
            listOf("buds" to "سماعة البلوتوث", "earpiece" to "سماعة الموبايل", "speaker" to "سبيكر الموبايل")
                .forEach { (id, label) ->
                    Option(label, output == id) { output = id; p.edit().putString("output", id).apply() }
                }
            if (output == "buds") {
                HorizontalDivider()
                Text("اختار سماعتك (مش العربية)", style = MaterialTheme.typography.titleMedium)
                devices().forEach { name ->
                    Option(name, device == name) { device = name; p.edit().putString("device", name).apply() }
                }
            }
            HorizontalDivider()
            Text("صلاحية البلوتوث: " + if (hasBluetooth()) "✓" else "✗")
            Text("التحكم في المكالمات: " + if (hasCallControl()) "✓" else "✗ (محتاج أمر appops)")
            Text("آخر مكالمة: " + p.getString("last", "لسه مفيش"))
        }
    }

    @Composable
    private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(label)
            Switch(value, onChange)
        }

    @Composable
    private fun Option(label: String, selected: Boolean, onClick: () -> Unit) =
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected, onClick)
            TextButton(onClick) { Text(label) }
        }
}
