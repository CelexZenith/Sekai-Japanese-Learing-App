package com.nihongosky.studio.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.*
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.screens.*
import kotlinx.coroutines.launch

@Composable
fun StudyStudioApp(
    repo: StudyRepository,
    store: ProgressStore,
    speech: SpeechManager,
    cloud: CloudClient,
    onRequestSignIn: () -> Unit = {},
) {
    val p = LocalStudioPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var updateInfo by remember { mutableStateOf(UpdateInfo(UpdateChecker.currentVersionName(context))) }
    var checkingUpdate by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(StudioTab.ROAD) }
    var writeChar by remember { mutableStateOf("本") }
    var writeOpenNonce by remember { mutableIntStateOf(0) }
    var codexSub by remember { mutableStateOf("reader") }
    var popup by remember { mutableStateOf<PopupData?>(null) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var inFullScreen by remember { mutableStateOf(false) }

    val selectedWord = popup?.surface

    val toast: (String) -> Unit = { msg ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    val openPopup: (String) -> Unit = { surface ->
        popup = repo.lookupPopup(surface)
        cloud.track("jtool_word_popup", mapOf("word" to surface.take(40)))
    }

    LaunchedEffect(Unit) {
        if (cloud.isOnline) {
            val res = UpdateChecker.check(context)
            updateInfo = res
            if (res.hasUpdate) toast("Update available: ${res.latestVersion} — open ⋯ to download")
        }
    }

    LaunchedEffect(activeTab) {
        val viewName = when (activeTab) {
            StudioTab.ROAD -> "roadmap"
            StudioTab.WRITE -> "writing"
            StudioTab.CARDS -> "flashcards"
            StudioTab.PLAY -> "practice"
            StudioTab.CODEX -> "codex"
        }
        cloud.track("workspace_workbench", mapOf("view" to viewName))
    }

    val openWrite: (String) -> Unit = { ch ->
        writeChar = ch
        writeOpenNonce++
        inFullScreen = false
        activeTab = StudioTab.WRITE
    }

    Box(modifier = Modifier.fillMaxSize().background(p.bgCanvas)) {
        Column(modifier = Modifier.fillMaxSize().then(if (!inFullScreen) Modifier.statusBarsPadding() else Modifier)) {
            // Hide main top header smoothly during pushed full-screen lessons/duels/quizzes!
            if (!inFullScreen) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HankoSeal(text = "世", size = 34.dp)
                    val title = when (activeTab) {
                        StudioTab.ROAD -> "Roadmap"
                        StudioTab.WRITE -> "Kanji Studio"
                        StudioTab.CARDS -> "Flashcards"
                        StudioTab.PLAY -> "Practice"
                        StudioTab.CODEX -> if (codexSub == "stats") "Progress" else if (codexSub == "trials") "Trials" else "Codex"
                    }
                    Text(title, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = p.textPrimary, modifier = Modifier.weight(1f))
                    StatusPill(label = "${store.streak}d", textColor = p.gold)
                    StatusPill(label = if (store.xp >= 1000) String.format("%.1fk", store.xp / 1000f) else "${store.xp}", textColor = p.jade)
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(p.bgElevated).border(1.dp, p.borderSubtle, CircleShape).clickable { showMoreMenu = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("⋯", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = p.textSecondary)
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tabFade",
                ) { tab ->
                    when (tab) {
                        StudioTab.ROAD -> RoadmapScreen(
                            repo = repo,
                            store = store,
                            onSpeak = { speech.speak(it, store.speechRate) },
                            onWriteChar = openWrite,
                            onToast = toast,
                            onOpenPopup = openPopup,
                            onFullScreenChanged = { inFullScreen = it },
                        )
                        StudioTab.WRITE -> KanjiLearningScreen(
                            repo = repo,
                            store = store,
                            speech = speech,
                            initialChar = writeChar,
                            openWriteNonce = writeOpenNonce,
                            onToast = toast,
                            onFullScreenChanged = { inFullScreen = it },
                        )
                        StudioTab.CARDS -> FlashcardsScreen(
                            repo = repo,
                            store = store,
                            onSpeak = { speech.speak(it, store.speechRate) },
                            onWriteChar = openWrite,
                            onToast = toast,
                        )
                        StudioTab.PLAY -> PracticeScreen(
                            repo = repo,
                            store = store,
                            onSpeak = { speech.speak(it, store.speechRate) },
                            onSpeakRate = { txt, rate -> speech.speak(txt, rate) },
                            onToast = toast,
                        )
                        StudioTab.CODEX -> CodexScreen(
                            repo = repo,
                            store = store,
                            cloud = cloud,
                            initialSub = codexSub,
                            selectedWord = selectedWord,
                            onSpeak = { speech.speak(it, store.speechRate) },
                            onOpenPopup = openPopup,
                            onToast = toast,
                            onFullScreenChanged = { inFullScreen = it },
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (inFullScreen) 24.dp else 86.dp, start = 16.dp, end = 16.dp),
        ) { data ->
            Snackbar(containerColor = p.bgElevated, contentColor = p.textPrimary, shape = MaterialTheme.shapes.medium) {
                Text(data.visuals.message, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
        }

        // Hide bottom navigation bar during full-screen pushed lessons, duels & timed quizzes!
        if (!inFullScreen) {
            FloatingBottomNav(
                activeTab = activeTab,
                onSelect = { tab ->
                    if (tab == StudioTab.CODEX && activeTab == StudioTab.CODEX) {
                        codexSub = if (codexSub == "stats") "reader" else "stats"
                    }
                    activeTab = tab
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    val curPopup = popup
    if (curPopup != null) {
        KanjiBottomSheet(
            popup = curPopup,
            isKnown = store.isKnown(curPopup.baseKey),
            isInCards = store.hasInCards(curPopup.surface, repo) || store.hasInCards(curPopup.baseKey, repo),
            hasStrokeFor = { repo.strokesMap.containsKey(it) },
            onDismiss = { popup = null },
            onSpeak = { speech.speak(it, store.speechRate) },
            onWriteChar = { ch -> popup = null; openWrite(ch) },
            onAddCard = {
                val added = store.addToMine(curPopup.surface, curPopup.reading, curPopup.gloss)
                toast(if (added) "Added ${curPopup.surface} to Mine deck!" else "Already in your cards.")
            },
            onToggleKnown = {
                val nowKnown = store.toggleKnown(curPopup.baseKey)
                toast(if (nowKnown) "Marked ${curPopup.baseKey} as known" else "Unmarked ${curPopup.baseKey}")
            },
        )
    }

    if (showMoreMenu) {
        MoreMenuSheet(
            currentThemeId = store.themeId,
            speechRate = store.speechRate,
            hasJapaneseVoice = speech.hasJapaneseVoice,
            cloudSummary = cloud.statusSummary(),
            cloudOnline = cloud.isOnline,
            cloudSignedIn = cloud.isSignedIn,
            updateStatus = if (checkingUpdate) "Checking for updates…" else updateInfo.statusText,
            hasUpdate = updateInfo.hasUpdate,
            onCheckUpdate = {
                if (updateInfo.hasUpdate) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.downloadUrl))) }
                } else if (!checkingUpdate) {
                    checkingUpdate = true
                    scope.launch {
                        val res = UpdateChecker.check(context)
                        updateInfo = res
                        checkingUpdate = false
                        if (res.statusText.isNotEmpty()) toast(res.statusText)
                    }
                }
            },
            onDownloadLatestApk = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.DRIVE_DOWNLOAD_URL))) }
                    .onFailure { toast("Could not open browser for download.") }
            },
            onOpenTtsSettings = { speech.openTtsSettings(context) },
            onSyncNow = {
                if (!cloud.isSignedIn) {
                    showMoreMenu = false
                    onRequestSignIn()
                } else {
                    cloud.syncNow()
                    toast(if (cloud.isOnline) "Syncing with CZs4DCache…" else "Offline — cached locally")
                }
            },
            onSelectTheme = { store.setTheme(it) },
            onCycleRate = {
                val r = store.cycleRate()
                speech.speak("こんにちは", r)
                toast("Voice speed: ${String.format("%.2g", r)}×")
            },
            onOpenTrials = { codexSub = "trials"; activeTab = StudioTab.CODEX },
            onOpenProgress = { codexSub = "stats"; activeTab = StudioTab.CODEX },
            onDismiss = { showMoreMenu = false },
        )
    }
}
