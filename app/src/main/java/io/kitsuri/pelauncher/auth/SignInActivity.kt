package io.kitsuri.pelauncher.auth

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Device-code Microsoft sign-in (Levi-style external auth).
 * After success, XAL token files are written so Minecraft can skip the broken in-game Connecting flow.
 */
class SignInActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SignInScreen(onDone = { finish() })
            }
        }
    }
}

@Composable
private fun SignInScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Tap Start to sign in with Microsoft") }
    var userCode by remember { mutableStateOf<String?>(null) }
    var verifyUrl by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val cancelled = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose { cancelled.set(true) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Microsoft account", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text(status, textAlign = TextAlign.Center)
        if (userCode != null) {
            Spacer(Modifier.height(16.dp))
            Text("Code: $userCode", style = MaterialTheme.typography.headlineMedium)
            Text(
                verifyUrl ?: "https://www.microsoft.com/link",
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                "Open that page on any device, enter the code, then approve.",
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                cancelled.set(false)
                status = "Requesting device code…"
                userCode = null
                scope.launch {
                    try {
                        val auth = withContext(Dispatchers.IO) {
                            MsftAuthManager.loginWithDeviceCode(
                                { code ->
                                    // post to main for Compose state
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        userCode = code.userCode
                                        verifyUrl = code.verificationUri
                                        status = "Waiting for you to approve in the browser…"
                                    }
                                },
                                { cancelled.get() },
                                null
                            )
                        }
                        status = "Saving account…"
                        withContext(Dispatchers.IO) {
                            MsftAuthManager.saveAccountAndActivate(context, auth)
                            // Force native XAL JSON files for the game process
                            try {
                                io.kitsuri.pelauncher.auth.storage.XalExporter.exportActiveAccountOrThrow(context)
                            } catch (e: Exception) {
                                android.util.Log.e("SignIn", "XAL export after sign-in failed", e)
                                throw e
                            }
                            val xalRoot = java.io.File(context.filesDir, "xal")
                            val n = xalRoot.walkTopDown().count { it.isFile && it.extension == "json" }
                            android.util.Log.i("SignIn", "XAL export ok, json files=$n")
                            if (n < 2) throw IllegalStateException("XAL files missing after export (count=$n)")
                        }
                        status = "Signed in + XAL tokens written. Launch Minecraft."
                        Toast.makeText(context, "Signed in", Toast.LENGTH_SHORT).show()
                        onDone()
                    } catch (e: Exception) {
                        status = MsftAuthManager.describeError(e)
                        busy = false
                    }
                }
            }
        ) {
            Text(if (busy) "Signing in…" else "Start Microsoft sign-in")
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onDone) { Text("Close") }
    }
}
