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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import io.kitsuri.pelauncher.Launcher.CrashLogger
import io.kitsuri.pelauncher.auth.MsftAccountStore
import io.kitsuri.pelauncher.auth.MsftAuthManager
import io.kitsuri.pelauncher.auth.SignInActivity
import io.kitsuri.pelauncher.Launcher.GamePackageManager
import io.kitsuri.pelauncher.Launcher.MinecraftActivity
import io.kitsuri.pelauncher.hud.HudConfig
import io.kitsuri.pelauncher.hud.HudCorner
import io.kitsuri.pelauncher.mods.ModEntry
import io.kitsuri.pelauncher.mods.ModManager
import io.kitsuri.pelauncher.theme.Danger
import io.kitsuri.pelauncher.theme.Ember
import io.kitsuri.pelauncher.theme.Hairline
import io.kitsuri.pelauncher.theme.ShinTheme
import io.kitsuri.pelauncher.theme.TextMuted
import io.kitsuri.pelauncher.theme.Void
import io.kitsuri.pelauncher.ui.glass.GlassColors
import io.kitsuri.pelauncher.ui.glass.GlassContainer
import io.kitsuri.pelauncher.ui.glass.GlassRoot
import io.kitsuri.pelauncher.ui.glass.LocalBackdrop
import io.kitsuri.pelauncher.ui.glass.WarpIntro
import io.kitsuri.pelauncher.ui.glass.liquid.LiquidButton
import io.kitsuri.pelauncher.ui.glass.liquid.LiquidSlider
import io.kitsuri.pelauncher.ui.glass.liquid.LiquidToggle
import kotlin.concurrent.thread

private enum class Tab(val label: String) { PLAY("Play"), HUD("HUD"), MODS("Mods") }

// Every surface in the client is liquid glass now (device is confirmed API 36, this
// relies on RuntimeShader which needs API 33+ — do not strip that requirement later
// without re-adding a fallback for any device below Android 13).
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ShinTheme { WarpIntro { LauncherApp() } } }
    }

    private fun launchGame(onBusy: (Boolean) -> Unit) {
        if (GamePackageManager.detect(this) == null) {
            Toast.makeText(this, "Install Minecraft from Google Play first", Toast.LENGTH_LONG).show()
            return
        }
        onBusy(true)
        // First launch after a game update extracts natives: keep that off the UI thread.
        // Also refresh/export XAL tokens (Levi-style) so in-game Connecting can complete.
        thread(name = "game-prepare") {
            try {
                GamePackageManager.getInstance(applicationContext)

                var authMsg = "No Microsoft account"
                try {
                    val active = MsftAccountStore.getActive(applicationContext)
                    if (active == null) {
                        authMsg = "Not signed in — online will show Sign In / Connecting"
                    } else {
                        try {
                            val state = MsftAuthManager.prepareAccountForLaunch(applicationContext)
                            authMsg = "XAL prepare: $state (${active.xboxGamertag ?: active.msUserId})"
                        } catch (prepErr: Throwable) {
                            android.util.Log.w("MainActivity", "XAL prepare failed, forcing cache export", prepErr)
                            // Still try to write whatever tokens we already have
                            try {
                                io.kitsuri.pelauncher.auth.storage.XalExporter.exportActiveAccount(applicationContext)
                                authMsg = "XAL cache export (refresh failed: ${prepErr.message})"
                            } catch (expErr: Throwable) {
                                authMsg = "XAL export FAILED: ${expErr.message}"
                                android.util.Log.e("MainActivity", "XAL export failed", expErr)
                            }
                        }
                        // Verify files exist for native XAL
                        val xalRoot = java.io.File(applicationContext.filesDir, "xal")
                        val n = xalRoot.walkTopDown().count { it.isFile && it.name.endsWith(".json") }
                        authMsg += " | xal json files=$n"
                        android.util.Log.i("MainActivity", authMsg)
                    }
                } catch (authErr: Throwable) {
                    authMsg = "Auth error: ${authErr.message}"
                    android.util.Log.e("MainActivity", authMsg, authErr)
                }

                runOnUiThread {
                    onBusy(false)
                    Toast.makeText(this, authMsg, Toast.LENGTH_LONG).show()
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
        GlassRoot {
            Scaffold(containerColor = Color.Transparent, bottomBar = { ShinNavBar(tab) { tab = it } }) { padding ->
                Column(
                    Modifier
                        .fillMaxSize()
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
    }

    /** Square icon tiles with a left accent bar on the active tab, on a glass bar. */
    @Composable
    private fun ShinNavBar(active: Tab, onSelect: (Tab) -> Unit) {
        val icons = mapOf(
            Tab.PLAY to Icons.Filled.PlayArrow,
            Tab.HUD to Icons.Filled.Settings,
            Tab.MODS to Icons.Filled.Star,
        )
        GlassContainer(
            shape = MaterialTheme.shapes.medium,
            tint = { GlassColors.SurfaceRaised },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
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
    }

    /** A black/grey liquid-glass panel used for every grouping on every tab. */
    @Composable
    private fun GlassPanel(
        modifier: Modifier = Modifier,
        shape: Shape = MaterialTheme.shapes.medium,
        tint: Color = GlassColors.Surface,
        content: @Composable ColumnScope.() -> Unit
    ) {
        GlassContainer(shape = shape, tint = { tint }, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }

    /** A secondary (neutral, no accent) glass button for less important actions. */
    @Composable
    private fun GlassSecondaryButton(
        text: String,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
        enabled: Boolean = true
    ) {
        LiquidButton(
            onClick = onClick,
            backdrop = LocalBackdrop.current,
            surfaceColor = GlassColors.SurfaceRaised,
            enabled = enabled,
            height = 48.dp,
            modifier = modifier.fillMaxWidth()
        ) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = GlassColors.TextPrimary)
        }
    }

    // ---- Play ----------------------------------------------------------------

    @Composable
    private fun PlayTab() {
        var busy by remember { mutableStateOf(false) }
        val game = remember { GamePackageManager.detect(this) }
        var accountTick by remember { mutableStateOf(0) }
        val activeAccount = remember(accountTick) { MsftAccountStore.getActive(this) }

        Text("Shin", style = MaterialTheme.typography.displaySmall)
        Text("Bedrock launcher", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))

        GlassPanel(shape = MaterialTheme.shapes.medium, tint = GlassColors.SurfaceRaised) {
            Text("Microsoft account", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                activeAccount?.xboxGamertag?.takeIf { it.isNotBlank() }
                    ?: activeAccount?.msUserId
                    ?: "Not signed in (needed for online / Connecting)",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(Modifier.height(10.dp))
            GlassSecondaryButton(
                if (activeAccount != null) "Switch / re-sign in" else "Sign in with Microsoft",
                onClick = {
                    startActivity(Intent(this@MainActivity, SignInActivity::class.java))
                    // refresh label when user returns is best-effort
                    accountTick++
                }
            )
        }
        Spacer(Modifier.height(12.dp))

        GlassPanel(shape = MaterialTheme.shapes.extraLarge, tint = GlassColors.SurfaceRaised) {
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

            LiquidButton(
                onClick = { launchGame { busy = it } },
                backdrop = LocalBackdrop.current,
                tint = if (game != null && !busy) GlassColors.Ember else GlassColors.TextMuted.copy(alpha = 0.3f),
                enabled = game != null && !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (busy) "Preparing…" else "Launch",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (game != null && !busy) Color.Black else GlassColors.TextMuted
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassSecondaryButton("Save debug log to Downloads", { CrashLogger.exportNow(applicationContext) })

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

        GlassPanel { ToggleRow("Show HUD", enabled) { enabled = it; cfg.enabled = it } }
        Spacer(Modifier.height(10.dp))
        GlassPanel {
            Text("Modules", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            ToggleRow("FPS", fps) { fps = it; cfg.showFps = it }
            ToggleRow("CPS (taps per second)", cps) { cps = it; cfg.showCps = it }
            ToggleRow("Clock", clock) { clock = it; cfg.showClock = it }
            ToggleRow("Battery", battery) { battery = it; cfg.showBattery = it }
            ToggleRow("RAM use", ram) { ram = it; cfg.showRam = it }
        }

        Spacer(Modifier.height(10.dp))
        GlassPanel {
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
        GlassPanel {
            Text("Size", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            LiquidSlider(
                value = scale, onValueChange = { scale = it }, onValueChangeFinished = { cfg.scale = scale },
                valueRange = 0.6f..2f, backdrop = LocalBackdrop.current, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Text("Opacity", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            LiquidSlider(
                value = opacity, onValueChange = { opacity = it }, onValueChangeFinished = { cfg.opacity = opacity },
                valueRange = 0.2f..1f, backdrop = LocalBackdrop.current, modifier = Modifier.fillMaxWidth()
            )
        }
    }

    @Composable
    private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            LiquidToggle(selected = checked, onSelect = onChange, backdrop = LocalBackdrop.current)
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
        GlassSecondaryButton("Import mod (.so)", { picker.launch(arrayOf("*/*")) })
        Spacer(Modifier.height(14.dp))

        if (mods.isEmpty()) {
            GlassPanel {
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text("No mods imported yet.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            mods.forEach { mod ->
                GlassPanel(shape = MaterialTheme.shapes.small) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(32.dp).background(if (mod.enabled) Ember else Hairline))
                        Text(
                            mod.name, Modifier.weight(1f).padding(horizontal = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (mod.enabled) MaterialTheme.colorScheme.onSurface else TextMuted
                        )
                        LiquidToggle(
                            selected = mod.enabled,
                            onSelect = { manager.setEnabled(mod.name, it); refresh() },
                            backdrop = LocalBackdrop.current
                        )
                        IconButton(onClick = { manager.delete(mod.name); refresh() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${mod.name}", tint = Danger)
                        }
                    }
                }
            }
        }
    }
}
