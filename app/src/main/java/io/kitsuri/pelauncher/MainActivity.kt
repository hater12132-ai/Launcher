package io.kitsuri.pelauncher

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.kitsuri.pelauncher.Launcher.CrashLogger
import io.kitsuri.pelauncher.Launcher.GamePackageManager
import io.kitsuri.pelauncher.Launcher.MinecraftActivity
import io.kitsuri.pelauncher.hud.HudConfig
import io.kitsuri.pelauncher.hud.HudCorner
import io.kitsuri.pelauncher.mods.ModEntry
import io.kitsuri.pelauncher.mods.ModManager
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(LocalContext.current)
            } else {
                darkColorScheme()
            }
            MaterialTheme(colorScheme = scheme) { LauncherApp() }
        }
    }

    private fun launchGame(onBusy: (Boolean) -> Unit) {
        if (GamePackageManager.detect(this) == null) {
            Toast.makeText(this, "Install Minecraft from Google Play first", Toast.LENGTH_LONG).show()
            return
        }
        onBusy(true)
        // First launch after a game update extracts natives: keep that off the UI thread.
        thread(name = "game-prepare") {
            try {
                GamePackageManager.getInstance(applicationContext)
                runOnUiThread {
                    onBusy(false)
                    startActivity(Intent(this, MinecraftActivity::class.java))
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    onBusy(false)
                    Toast.makeText(this, "Cannot start: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    @Composable
    private fun LauncherApp() {
        var tab by remember { mutableStateOf(0) }
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.PlayArrow, null) }, label = { Text("Play") })
                    NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.Settings, null) }, label = { Text("HUD") })
                    NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.Star, null) }, label = { Text("Mods") })
                }
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (tab) {
                    0 -> PlayTab()
                    1 -> HudTab()
                    else -> ModsTab()
                }
            }
        }
    }

    @Composable
    private fun PlayTab() {
        var busy by remember { mutableStateOf(false) }
        val game = remember { GamePackageManager.detect(this) }

        Text("Launcher", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            if (game != null) "Minecraft ${game.versionName} detected (${game.packageName})"
            else "Minecraft Bedrock isn't installed. Install it from Google Play, then come back.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(24.dp))
        Button(
            enabled = game != null && !busy,
            onClick = { launchGame { busy = it } },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Preparing…" else "Launch Minecraft") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { CrashLogger.exportNow(applicationContext) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save debug log to Downloads") }
        Spacer(Modifier.height(12.dp))
        Text(
            "This launcher runs the copy of Minecraft already installed on your device. " +
                "It adds a HUD (FPS, CPS and more) and loads optional native mods.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    @Composable
    private fun HudTab() {
        val cfg = remember { HudConfig(this) }
        var enabled by remember { mutableStateOf(cfg.enabled) }
        var fps by remember { mutableStateOf(cfg.showFps) }
        var cps by remember { mutableStateOf(cfg.showCps) }
        var clock by remember { mutableStateOf(cfg.showClock) }
        var battery by remember { mutableStateOf(cfg.showBattery) }
        var ram by remember { mutableStateOf(cfg.showRam) }
        var corner by remember { mutableStateOf(cfg.corner) }
        var scale by remember { mutableStateOf(cfg.scale) }
        var opacity by remember { mutableStateOf(cfg.opacity) }

        Text("HUD", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        ToggleRow("Show HUD", enabled) { enabled = it; cfg.enabled = it }
        ToggleRow("FPS", fps) { fps = it; cfg.showFps = it }
        ToggleRow("CPS (taps per second)", cps) { cps = it; cfg.showCps = it }
        ToggleRow("Clock", clock) { clock = it; cfg.showClock = it }
        ToggleRow("Battery", battery) { battery = it; cfg.showBattery = it }
        ToggleRow("RAM use", ram) { ram = it; cfg.showRam = it }

        Spacer(Modifier.height(12.dp))
        Text("Position", style = MaterialTheme.typography.titleSmall)
        Column {
            HudCorner.values().toList().chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { c ->
                        FilterChip(
                            selected = corner == c,
                            onClick = { corner = c; cfg.corner = c },
                            label = { Text(c.label) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Size", style = MaterialTheme.typography.titleSmall)
        Slider(value = scale, onValueChange = { scale = it }, onValueChangeFinished = { cfg.scale = scale },
            valueRange = 0.6f..2f)
        Text("Opacity", style = MaterialTheme.typography.titleSmall)
        Slider(value = opacity, onValueChange = { opacity = it }, onValueChangeFinished = { cfg.opacity = opacity },
            valueRange = 0.2f..1f)
    }

    @Composable
    private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label)
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    @Composable
    private fun ModsTab() {
        val manager = remember { ModManager(this) }
        val mods = remember { mutableStateListOf<ModEntry>().also { it.addAll(manager.list()) } }
        fun refresh() { mods.clear(); mods.addAll(manager.list()) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                manager.import(uri)
                    .onSuccess { Toast.makeText(this, "Imported $it", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(this, it.message ?: "Import failed", Toast.LENGTH_LONG).show() }
                refresh()
            }
        }

        Text("Mods", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Mods are native code that runs inside the game. Only import mods from people you trust.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Import mod (.so)")
        }
        Spacer(Modifier.height(12.dp))
        if (mods.isEmpty()) {
            Text("No mods imported.", style = MaterialTheme.typography.bodyMedium)
        }
        mods.forEach { mod ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(mod.name, Modifier.weight(1f))
                Switch(checked = mod.enabled, onCheckedChange = { manager.setEnabled(mod.name, it); refresh() })
                IconButton(onClick = { manager.delete(mod.name); refresh() }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${mod.name}")
                }
            }
        }
    }
}
