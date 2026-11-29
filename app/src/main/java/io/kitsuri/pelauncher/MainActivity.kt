package io.kitsuri.pelauncher

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.kitsuri.pelauncher.Launcher.CrashLogger
import io.kitsuri.pelauncher.Launcher.GamePackageManager
import io.kitsuri.pelauncher.Launcher.MinecraftActivity
import io.kitsuri.pelauncher.hud.HudConfig
import io.kitsuri.pelauncher.hud.HudCorner
import io.kitsuri.pelauncher.mods.ModEntry
import io.kitsuri.pelauncher.mods.ModManager
import io.kitsuri.pelauncher.theme.Arcane
import io.kitsuri.pelauncher.theme.Danger
import io.kitsuri.pelauncher.theme.Ember
import io.kitsuri.pelauncher.theme.Hairline
import io.kitsuri.pelauncher.theme.Panel
import io.kitsuri.pelauncher.theme.PanelRaised
import io.kitsuri.pelauncher.theme.ShinTheme
import io.kitsuri.pelauncher.theme.TextMuted
import io.kitsuri.pelauncher.theme.Void
import kotlin.concurrent.thread

private enum class Tab(val label: String) { PLAY("Play"), HUD("HUD"), MODS("Mods") }

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ShinTheme { LauncherApp() } }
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

    // ---- shell -------------------------------------------------------------

    @Composable
    private fun LauncherApp() {
        var tab by remember { mutableStateOf(Tab.PLAY) }
        Scaffold(
            containerColor = Void,
            bottomBar = { ShinNavBar(tab) { tab = it } }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Void)
                    .padding(padding)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (tab) {
                    Tab.PLAY -> PlayTab()
                    Tab.HUD -> HudTab()
                    Tab.MODS -> ModsTab()
                }
            }
        }
    }

    /** Square icon tiles with a left accent bar on the active tab, instead of a pill-shaped nav. */
    @Composable
    private fun ShinNavBar(active: Tab, onSelect: (Tab) -> Unit) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Panel)
                .border(width = 1.dp, color = Hairline)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val icons = mapOf(
                Tab.PLAY to Icons.Filled.PlayArrow,
                Tab.HUD to Icons.Filled.Settings,
                Tab.MODS to Icons.Filled.Star,
            )
            Tab.entries.forEach { tab ->
                val selected = tab == active
                Column(
                    Modifier.clickable { onSelect(tab) }.padding(horizontal = 18.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .width(28.dp).height(3.dp)
                            .background(if (selected) Ember else Color.Transparent, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                    Icon(icons.getValue(tab), null, tint = if (selected) Ember else TextMuted)
                    Spacer(Modifier.height(2.dp))
                    Text(tab.label, style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Ember else TextMuted)
                }
            }
        }
    }

    /** A flat panel with a hairline border instead of a drop shadow. */
    @Composable
    private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
        Column(
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(Panel)
                .border(1.dp, Hairline, MaterialTheme.shapes.medium)
                .padding(16.dp),
            content = content
        )
    }

    // ---- Play ----------------------------------------------------------------

    @Composable
    private fun PlayTab() {
        var busy by remember { mutableStateOf(false) }
        val game = remember { GamePackageManager.detect(this) }

        Text("Shin", style = MaterialTheme.typography.displaySmall)
        Text("Bedrock launcher", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))

        // Hero: the one place boldness is spent — bigger radius, ember border.
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(PanelRaised)
                .border(1.dp, if (game != null) Ember else Hairline, MaterialTheme.shapes.extraLarge)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(10.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (game != null) Ember else Danger)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (game != null) "Minecraft detected" else "Minecraft not found",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (game != null) Ember else Danger
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (game != null) "${game.versionName}  ·  ${game.packageName}"
                else "Install Minecraft Bedrock from Google Play, then come back here.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(18.dp))
            Button(
                enabled = game != null && !busy,
                onClick = { launchGame { busy = it } },
                colors = ButtonDefaults.buttonColors(containerColor = Ember, contentColor = Void,
                    disabledContainerColor = Hairline, disabledContentColor = TextMuted),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(if (busy) "Preparing…" else "Launch", style = MaterialTheme.typography.titleMedium.copy(color = if (game != null && !busy) Void else TextMuted)) }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { CrashLogger.exportNow(applicationContext) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save debug log to Downloads") }

        Spacer(Modifier.height(16.dp))
        Text(
            "Runs the copy of Minecraft already installed on this device. Adds a HUD " +
                "(FPS, CPS and more) and loads optional native mods.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    // ---- HUD -------------------------------------------------------------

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

        Text("HUD", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(16.dp))

        Panel {
            ToggleRow("Show HUD", enabled, accent = Ember) { enabled = it; cfg.enabled = it }
        }
        Spacer(Modifier.height(10.dp))
        Panel {
            Text("Modules", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            ToggleRow("FPS", fps) { fps = it; cfg.showFps = it }
            ToggleRow("CPS (taps per second)", cps) { cps = it; cfg.showCps = it }
            ToggleRow("Clock", clock) { clock = it; cfg.showClock = it }
            ToggleRow("Battery", battery) { battery = it; cfg.showBattery = it }
            ToggleRow("RAM use", ram) { ram = it; cfg.showRam = it }
        }

        Spacer(Modifier.height(10.dp))
        Panel {
            Text("Position", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            // A 2x2 block that mirrors the four screen corners, rather than a row of chips.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    HudCorner.TOP_LEFT to HudCorner.TOP_RIGHT,
                    HudCorner.BOTTOM_LEFT to HudCorner.BOTTOM_RIGHT
                ).forEach { (left, right) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(left, right).forEach { c ->
                            val selected = corner == c
                            Box(
                                Modifier
                                    .weight(1f).aspectRatio(2.2f)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(if (selected) Ember.copy(alpha = 0.18f) else Void)
                                    .border(1.dp, if (selected) Ember else Hairline, MaterialTheme.shapes.small)
                                    .clickable { corner = c; cfg.corner = c },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(c.label, style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Ember else TextMuted)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Panel {
            Text("Size", style = MaterialTheme.typography.titleSmall)
            Slider(value = scale, onValueChange = { scale = it }, onValueChangeFinished = { cfg.scale = scale },
                valueRange = 0.6f..2f, colors = SliderDefaults.colors(thumbColor = Ember, activeTrackColor = Ember))
            Text("Opacity", style = MaterialTheme.typography.titleSmall)
            Slider(value = opacity, onValueChange = { opacity = it }, onValueChangeFinished = { cfg.opacity = opacity },
                valueRange = 0.2f..1f, colors = SliderDefaults.colors(thumbColor = Ember, activeTrackColor = Ember))
        }
    }

    @Composable
    private fun ToggleRow(label: String, checked: Boolean, accent: Color = Arcane, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = checked, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Void, checkedTrackColor = accent, checkedBorderColor = accent,
                    uncheckedThumbColor = TextMuted, uncheckedTrackColor = Void, uncheckedBorderColor = Hairline
                )
            )
        }
    }

    // ---- Mods --------------------------------------------------------------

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

        Text("Mods", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Native code that runs inside the game. Only import mods from people you trust.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { picker.launch(arrayOf("*/*")) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Import mod (.so)") }
        Spacer(Modifier.height(14.dp))

        if (mods.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .border(1.dp, Hairline, MaterialTheme.shapes.medium).padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No mods imported yet.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            mods.forEach { mod ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(Panel)
                        .border(1.dp, Hairline, MaterialTheme.shapes.small),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(4.dp).height(44.dp).background(if (mod.enabled) Ember else Hairline))
                    Text(
                        mod.name, Modifier.weight(1f).padding(horizontal = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (mod.enabled) MaterialTheme.colorScheme.onSurface else TextMuted
                    )
                    Switch(
                        checked = mod.enabled, onCheckedChange = { manager.setEnabled(mod.name, it); refresh() },
                        colors = SwitchDefaults.colors(checkedThumbColor = Void, checkedTrackColor = Ember, checkedBorderColor = Ember)
                    )
                    IconButton(onClick = { manager.delete(mod.name); refresh() }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete ${mod.name}", tint = Danger)
                    }
                }
            }
        }
    }
}
