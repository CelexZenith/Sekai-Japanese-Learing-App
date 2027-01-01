package com.nihongosky.studio

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nihongosky.studio.data.CloudClient
import com.nihongosky.studio.data.ProgressStore
import com.nihongosky.studio.data.SpeechManager
import com.nihongosky.studio.data.StudyRepository
import com.nihongosky.studio.theme.NihongoStudioTheme
import com.nihongosky.studio.theme.paletteById
import com.nihongosky.studio.ui.SekaiSplash
import com.nihongosky.studio.ui.StudyStudioApp
import com.nihongosky.studio.ui.screens.SignInGateScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var speechManager: SpeechManager
    private lateinit var cloudClient: CloudClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speechManager = SpeechManager(this)
        val repo = StudyRepository(applicationContext)
        val store = ProgressStore(applicationContext)
        cloudClient = CloudClient(applicationContext, store)
        store.onCloudDirty = { keys -> cloudClient.markKeysDirty(keys) }
        store.onCloudTrack = { feat, meta -> cloudClient.track(feat, meta) }
        cloudClient.startMonitoring()
        cloudClient.handleAuthRedirect(intent?.data)

        setContent {
            val palette = paletteById(store.themeId)
            var ready by remember { mutableStateOf(repo.loaded) }
            var showSplash by remember { mutableStateOf(true) }
            var enteredOffline by remember { mutableStateOf(false) }
            var loggedBookOpen by remember { mutableStateOf(false) }
            var wasSignedIn by remember { mutableStateOf(cloudClient.isSignedIn) }

            val needsSignIn = !cloudClient.isSignedIn && !store.preferLocalMode && !enteredOffline

            // If the user explicitly signs out, bring them back to the welcome choice screen.
            LaunchedEffect(cloudClient.isSignedIn) {
                if (wasSignedIn && !cloudClient.isSignedIn) {
                    store.savePreferLocalMode(false)
                    enteredOffline = false
                    loggedBookOpen = false
                }
                if (cloudClient.isSignedIn) {
                    store.savePreferLocalMode(false)
                    enteredOffline = false
                }
                wasSignedIn = cloudClient.isSignedIn
            }

            // Fire book_open only once the user enters Sekai (so signed-in users log under auth.uid()!).
            LaunchedEffect(ready, needsSignIn, cloudClient.isSignedIn) {
                if (ready && !needsSignIn && !loggedBookOpen) {
                    loggedBookOpen = true
                    cloudClient.track("book_open", mapOf("client" to "sekai"), onceKey = "app_launch")
                    if (cloudClient.isSignedIn) cloudClient.syncNow()
                }
            }

            LaunchedEffect(palette.isDark, palette.bgCanvas, showSplash) {
                val barColor = if (showSplash) Color(0xFF0F0E14).toArgb() else palette.bgCanvas.toArgb()
                val darkBar = showSplash || palette.isDark
                enableEdgeToEdge(
                    statusBarStyle = if (darkBar) SystemBarStyle.dark(barColor) else SystemBarStyle.light(barColor, barColor),
                    navigationBarStyle = if (darkBar) SystemBarStyle.dark(barColor) else SystemBarStyle.light(barColor, barColor),
                )
            }

            LaunchedEffect(Unit) {
                if (!repo.loaded) {
                    withContext(Dispatchers.IO) { repo.loadAll() }
                    ready = true
                }
            }

            NihongoStudioTheme(palette = palette) {
                Box(Modifier.fillMaxSize().background(if (ready) palette.bgCanvas else Color(0xFF0F0E14))) {
                    // Render home or Sign-In Gate UNDERNEATH so Sekai's iris opens cleanly onto it!
                    if (ready) {
                        Crossfade(targetState = needsSignIn, label = "authGate") { showLogin ->
                            if (showLogin) {
                                SignInGateScreen(
                                    cloud = cloudClient,
                                    onContinueOffline = {
                                        store.savePreferLocalMode(true)
                                        enteredOffline = true
                                    },
                                    onToast = { msg -> Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() },
                                )
                            } else {
                                StudyStudioApp(
                                    repo = repo,
                                    store = store,
                                    speech = speechManager,
                                    cloud = cloudClient,
                                    onRequestSignIn = {
                                        store.savePreferLocalMode(false)
                                        enteredOffline = false
                                    },
                                )
                            }
                        }
                    }
                    // Opener animation sits ON TOP and waits for BOTH animation + data load!
                    if (showSplash) {
                        SekaiSplash(
                            isReady = ready,
                            quick = false,
                            onFinished = { showSplash = false },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::cloudClient.isInitialized) cloudClient.handleAuthRedirect(intent.data)
    }

    override fun onStart() {
        super.onStart()
        if (::cloudClient.isInitialized) cloudClient.onForeground()
        if (::speechManager.isInitialized) speechManager.refresh()
    }

    override fun onStop() {
        super.onStop()
        if (::cloudClient.isInitialized) cloudClient.onBackground()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::cloudClient.isInitialized) cloudClient.shutdown()
        if (::speechManager.isInitialized) speechManager.shutdown()
    }
}
