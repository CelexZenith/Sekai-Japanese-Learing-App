package com.nihongosky.studio.data

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Offline-first Supabase cloud cache & sync client matching CZs4DCache's Japanese book (`bajap101`).
 *
 * - Zero extra Gradle dependencies (pure HttpURLConnection + org.json, offline-build safe).
 * - Public publishable key only (`apikey` header; `Authorization: Bearer` only with a signed-in JWT).
 * - Queues `feature_events` and dirty `user_data` keys persistently in SharedPreferences so Sekai
 *   works completely offline and automatically syncs when back online or when reopened.
 */
class CloudClient(
    private val context: Context,
    private val store: ProgressStore,
) {
    companion object {
        const val SUPABASE_URL = "https://coyhlkyezbrtwzacgvlq.supabase.co"
        const val PUBLISHABLE_KEY = "sb_publishable_hD6TeLuPlw8hHLQRYHjrXA_-tdDNtR-"
        const val BOOK_ID = "bajap101"
        const val REDIRECT_URI = "sekai://auth/callback"
        private const val PREFS_NAME = "sekai_cloud_cache_v1"
        private const val MAX_EVENT_QUEUE = 500
        private const val EVENT_BATCH_SIZE = 25
        private const val LAST_SEEN_INTERVAL_MS = 2L * 60_000L
        private const val DEBOUNCE_MS = 4_000L

        val SYNCED_KEYS = listOf(
            "czb.jroad.v1",
            "czb.jwrite.v1",
            "czb.jcards.v1",
            "czb.jcloze.v1",
            "czb.jplay.v1",
            "czb.jtype.v1",
            "czb.jweak.v1",
            "czb.jtools.v1",
            "czb.jtools.known.v1",
            "codex_progress_v1",
        )
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val queueLock = Any()
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)

    private var debounceJob: Job? = null
    private var lastSeenPingAt = 0L
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val seenOnce = mutableSetOf<String>()

    // Volatile backing state prevents races right after OTP / OAuth / refresh saves
    @Volatile private var storedAccessToken: String = prefs.getString("auth_access_token", "") ?: ""
    @Volatile private var storedRefreshToken: String = prefs.getString("auth_refresh_token", "") ?: ""
    @Volatile private var storedExpiresAt: Long = prefs.getLong("auth_expires_at", 0L)
    @Volatile private var storedUserId: String = prefs.getString("auth_user_id", "") ?: ""
    @Volatile private var storedEmail: String = prefs.getString("auth_email", "") ?: ""

    // Observable UI state
    var isOnline by mutableStateOf(checkOnline())
        private set
    var isSyncing by mutableStateOf(false)
        private set
    var signedInEmail by mutableStateOf(storedEmail)
        private set
    var signedInUserId by mutableStateOf(storedUserId)
        private set
    var hasAccessToken by mutableStateOf(storedAccessToken.isNotEmpty())
        private set
    var pendingEventCount by mutableIntStateOf(readQueue().length())
        private set
    var pendingKeyCount by mutableIntStateOf(readDirtyMap().length())
        private set
    var lastSyncMs by mutableLongStateOf(prefs.getLong("last_sync_at", 0L))
        private set
    var authBusy by mutableStateOf(false)
        private set
    var otpSentTo by mutableStateOf("")
        private set
    var statusMessage by mutableStateOf("")
        private set
    var errorMessage by mutableStateOf("")
        private set

    val isSignedIn: Boolean get() = signedInUserId.isNotEmpty() && hasAccessToken
    private val isSignedInSync: Boolean get() = storedUserId.isNotEmpty() && storedAccessToken.isNotEmpty()

    private val sessionId: String = run {
        val existing = prefs.getString("session_id", null)
        if (!existing.isNullOrEmpty() && existing.length in 8..64) existing
        else UUID.randomUUID().toString().also { prefs.edit().putString("session_id", it).apply() }
    }

    fun formattedLastSync(): String = if (lastSyncMs > 0L) timeFmt.format(Date(lastSyncMs)) else ""

    fun statusSummary(): String = when {
        isSyncing -> "Syncing…"
        !isOnline && (pendingEventCount + pendingKeyCount) > 0 -> "Offline · ${pendingEventCount + pendingKeyCount} cached"
        !isOnline -> "Offline · saved locally"
        isSignedIn && lastSyncMs > 0L -> "Synced ${formattedLastSync()}"
        isSignedIn -> "Signed in · ready"
        pendingEventCount > 0 -> "Cached $pendingEventCount event(s)"
        else -> "Logging bajap101 (anon)"
    }

    fun startMonitoring() {
        registerNetworkCallback()
        if (isOnline && isSignedInSync) {
            scope.launch { flushAndSync(forcePull = true) }
        }
    }

    fun onForeground() {
        isOnline = checkOnline()
        if (isOnline && isSignedInSync) {
            scope.launch { flushAndSync(forcePull = true) }
        }
    }

    fun onBackground() {
        debounceJob?.cancel()
        if (checkOnline() && (isSignedInSync || pendingEventCount > 0)) {
            scope.launch { flushAndSync(forcePull = false) }
        }
    }

    fun shutdown() {
        debounceJob?.cancel()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = networkCallback ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
        networkCallback = null
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasOffline = !isOnline
                scope.launch(Dispatchers.Main) { isOnline = true }
                if (wasOffline || pendingEventCount > 0 || pendingKeyCount > 0) {
                    scope.launch { flushAndSync(forcePull = isSignedIn) }
                }
            }

            override fun onLost(network: Network) {
                val stillOnline = checkOnline()
                scope.launch(Dispatchers.Main) { isOnline = stillOnline }
            }
        }
        networkCallback = cb
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, cb)
        }
    }

    private fun checkOnline(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    // ------------------------------------------------------------------ Event Tracking (Offline Queue)

    fun track(feature: String, meta: Map<String, Any?> = emptyMap(), onceKey: String? = null) {
        val feat = feature.trim().take(80)
        if (feat.isEmpty()) return
        if (!onceKey.isNullOrEmpty()) {
            val k = "$feat:$BOOK_ID:$onceKey"
            synchronized(seenOnce) {
                if (!seenOnce.add(k)) return
            }
        }
        val cleanMeta = JSONObject()
        cleanMeta.put("source", "sekai_android")
        meta.forEach { (k, v) ->
            if (k == "bookId" || k == "book_id" || k == "_once" || k == "__proto__" || k == "constructor" || k == "prototype") return@forEach
            when (v) {
                null -> Unit
                is String -> cleanMeta.put(k, v.take(200))
                is Number, is Boolean -> cleanMeta.put(k, v)
                else -> cleanMeta.put(k, v.toString().take(200))
            }
        }
        val finalMeta = if (cleanMeta.toString().toByteArray(Charsets.UTF_8).size > 1600) {
            JSONObject().put("source", "sekai_android")
        } else cleanMeta

        val row = JSONObject()
            .put("session_id", sessionId)
            .put("feature", feat)
            .put("book_id", BOOK_ID)
            .put("meta", finalMeta)

        val sizeNow: Int
        synchronized(queueLock) {
            val q = readQueue()
            q.put(row)
            val trimmed = if (q.length() > MAX_EVENT_QUEUE) {
                JSONArray().also { out ->
                    for (i in (q.length() - MAX_EVENT_QUEUE) until q.length()) out.put(q.get(i))
                }
            } else q
            saveQueue(trimmed)
            sizeNow = trimmed.length()
        }
        scope.launch(Dispatchers.Main) { pendingEventCount = sizeNow }

        if (sizeNow >= 15 && checkOnline()) {
            scope.launch { flushAndSync(forcePull = false) }
        } else {
            scheduleDebouncedSync()
        }
    }

    fun markKeysDirty(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val now = System.currentTimeMillis()
        val count: Int
        synchronized(queueLock) {
            val dirty = readDirtyMap()
            keys.forEach { if (it in SYNCED_KEYS) dirty.put(it, now) }
            saveDirtyMap(dirty)
            count = dirty.length()
        }
        scope.launch(Dispatchers.Main) { pendingKeyCount = count }
        scheduleDebouncedSync()
    }

    private fun scheduleDebouncedSync() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            if (checkOnline()) flushAndSync(forcePull = false)
        }
    }

    // ------------------------------------------------------------------ Public Sync Entry

    fun syncNow() {
        scope.launch {
            val online = checkOnline()
            withContext(Dispatchers.Main) {
                isOnline = online
                errorMessage = if (!online) "You're offline — changes are cached and will sync automatically." else ""
            }
            if (online) flushAndSync(forcePull = isSignedIn)
        }
    }

    private suspend fun flushAndSync(forcePull: Boolean) = syncMutex.withLock {
        if (!checkOnline()) {
            withContext(Dispatchers.Main) { isOnline = false }
            return@withLock
        }
        withContext(Dispatchers.Main) {
            isOnline = true
            isSyncing = true
            errorMessage = ""
        }
        try {
            // Keep token fresh before authenticated operations
            if (hasStoredRefreshToken() && isTokenExpiringSoon()) {
                refreshAccessToken()
            }
            flushEvents()
            if (isSignedInSync) {
                pingLastSeen()
                if (forcePull) {
                    twoWaySyncUserData()
                } else {
                    pushDirtyUserData()
                }
            }
            val now = System.currentTimeMillis()
            prefs.edit().putLong("last_sync_at", now).apply()
            withContext(Dispatchers.Main) { lastSyncMs = now }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                errorMessage = e.message?.take(140) ?: "Could not reach cloud."
            }
        } finally {
            withContext(Dispatchers.Main) {
                isSyncing = false
                pendingEventCount = readQueue().length()
                pendingKeyCount = readDirtyMap().length()
            }
        }
    }

    private suspend fun flushEvents() {
        var guard = 0
        while (guard < 20) {
            guard++
            val batch = synchronized(queueLock) {
                val q = readQueue()
                if (q.length() == 0) return@synchronized null
                val take = minOf(EVENT_BATCH_SIZE, q.length())
                val arr = JSONArray()
                for (i in 0 until take) arr.put(q.getJSONObject(i))
                Pair(take, arr)
            } ?: return

            val (takeCount, payload) = batch
            val authToken = validAccessTokenOrNull()
            val resp = httpRequest(
                method = "POST",
                urlStr = "$SUPABASE_URL/rest/v1/feature_events",
                body = payload.toString(),
                bearerToken = authToken,
                extraHeaders = mapOf("Prefer" to "return=minimal"),
            )
            when {
                resp.code in 200..299 -> {
                    synchronized(queueLock) {
                        val q = readQueue()
                        val remaining = JSONArray()
                        for (i in takeCount until q.length()) remaining.put(q.get(i))
                        saveQueue(remaining)
                    }
                }
                resp.code == 401 && authToken != null -> {
                    if (refreshAccessToken()) continue else return
                }
                resp.code in 400..499 -> {
                    // Drop malformed batch so one bad event never permanently blocks the queue
                    synchronized(queueLock) {
                        val q = readQueue()
                        val remaining = JSONArray()
                        for (i in takeCount until q.length()) remaining.put(q.get(i))
                        saveQueue(remaining)
                    }
                }
                else -> return // 5xx or network issue: keep queued for retry
            }
        }
    }

    private fun pingLastSeen() {
        val tok = validAccessTokenOrNull() ?: return
        val now = System.currentTimeMillis()
        if (now - lastSeenPingAt < LAST_SEEN_INTERVAL_MS) return
        lastSeenPingAt = now
        val resp = httpRequest(
            method = "POST",
            urlStr = "$SUPABASE_URL/rest/v1/rpc/update_last_seen",
            body = "{}",
            bearerToken = tok,
        )
        if (resp.code !in 200..299) lastSeenPingAt = 0L
    }

    // ------------------------------------------------------------------ Two-Way user_data Sync

    private suspend fun twoWaySyncUserData() {
        var tok = validAccessTokenOrNull() ?: return
        val uid = storedUserId
        if (uid.isEmpty()) return

        // Reset sync timestamps if user switched accounts on this device
        val prevUid = prefs.getString("remote_uid", "") ?: ""
        if (prevUid.isNotEmpty() && prevUid != uid) {
            prefs.edit().remove("last_pull_ts").remove("raw_remote_cache").apply()
        }
        prefs.edit().putString("remote_uid", uid).apply()

        var resp = httpRequest(
            method = "GET",
            urlStr = "$SUPABASE_URL/rest/v1/user_data?select=key,value,ts",
            bearerToken = tok,
        )
        if (resp.code == 401 && refreshAccessToken()) {
            tok = validAccessTokenOrNull() ?: return
            resp = httpRequest(
                method = "GET",
                urlStr = "$SUPABASE_URL/rest/v1/user_data?select=key,value,ts",
                bearerToken = tok,
            )
        }
        if (resp.code !in 200..299) {
            throw IllegalStateException("Sync pull failed (HTTP ${resp.code})")
        }

        val remoteArr = runCatching { JSONArray(resp.body) }.getOrDefault(JSONArray())
        val remoteMap = mutableMapOf<String, Pair<JSONObject, Long>>()
        for (i in 0 until remoteArr.length()) {
            val row = remoteArr.optJSONObject(i) ?: continue
            val k = row.optString("key")
            if (k !in SYNCED_KEYS) continue
            val vStr = row.optString("value", "{}")
            val ts = row.optLong("ts", 0L)
            val parsed = runCatching { JSONObject(vStr) }.getOrNull() ?: continue
            remoteMap[k] = Pair(parsed, ts)
        }

        val rawCache = readRawCache()
        val lastPull = readLastPullTs()
        val dirtyMap = synchronized(queueLock) { readDirtyMap() }
        val toUpload = JSONArray()
        val now = System.currentTimeMillis()
        val uploadedKeys = mutableListOf<String>()

        // Merge each key safely on Main thread snapshot so Compose state updates cleanly
        val mergedSnapshots = mutableMapOf<String, Pair<JSONObject, Long>>()
        SYNCED_KEYS.forEach { key ->
            val rem = remoteMap[key]
            val remObj = rem?.first
            val remTs = rem?.second ?: 0L
            val localDirtyTs = dirtyMap.optLong(key, 0L)
            val prevPullTs = lastPull.optLong(key, 0L)
            val baseObj = remObj ?: rawCache.optJSONObject(key) ?: JSONObject()

            val merged = withContext(Dispatchers.Main) {
                store.mergeAndBuildCloudPayload(
                    key = key,
                    baseJson = baseObj,
                    remoteJson = remObj,
                    remoteNewer = remTs > maxOf(localDirtyTs, prevPullTs),
                    isFirstSync = prevPullTs == 0L,
                )
            }
            rawCache.put(key, merged)
            val targetTs = maxOf(now, remTs + 1L)
            mergedSnapshots[key] = Pair(merged, targetTs)

            val remRawStr = remObj?.toString()
            val mergedStr = merged.toString()
            val shouldPush = (remObj == null && store.hasMeaningfulDataForKey(key)) ||
                (localDirtyTs > 0L) ||
                (remRawStr != null && remRawStr != mergedStr && store.hasMeaningfulDataForKey(key))

            if (shouldPush) {
                toUpload.put(
                    JSONObject()
                        .put("user_id", uid)
                        .put("key", key)
                        .put("value", mergedStr)
                        .put("ts", targetTs)
                )
                uploadedKeys.add(key)
            }
            lastPull.put(key, maxOf(remTs, if (shouldPush) targetTs else remTs))
        }

        saveRawCache(rawCache)
        saveLastPullTs(lastPull)

        if (toUpload.length() > 0) {
            val upResp = httpRequest(
                method = "POST",
                urlStr = "$SUPABASE_URL/rest/v1/user_data?on_conflict=user_id,key",
                body = toUpload.toString(),
                bearerToken = tok,
                extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
            )
            if (upResp.code !in 200..299) {
                throw IllegalStateException("Sync upload failed (HTTP ${upResp.code})")
            }
            synchronized(queueLock) {
                val dirty = readDirtyMap()
                uploadedKeys.forEach { k ->
                    if (dirty.optLong(k, 0L) <= (mergedSnapshots[k]?.second ?: now)) {
                        dirty.remove(k)
                    }
                }
                saveDirtyMap(dirty)
            }
        }
    }

    private suspend fun pushDirtyUserData() {
        val keys = synchronized(queueLock) {
            val d = readDirtyMap()
            buildList { d.keys().forEach { add(it) } }
        }
        if (keys.isEmpty()) return
        // Always pull-merge first when pushing so we never clobber newer web progress!
        twoWaySyncUserData()
    }

    // ------------------------------------------------------------------ Supabase Auth (OTP + PKCE Google/Magic Link)

    fun sendEmailOtp(email: String) {
        val clean = email.trim()
        if (clean.isEmpty() || !clean.contains("@")) {
            errorMessage = "Enter a valid email address."
            return
        }
        scope.launch {
            withContext(Dispatchers.Main) { authBusy = true; errorMessage = ""; statusMessage = "Sending sign-in email…" }
            val body = JSONObject()
                .put("email", clean)
                .put("create_user", true)
                .toString()
            val resp = httpRequest(
                method = "POST",
                urlStr = "$SUPABASE_URL/auth/v1/otp?redirect_to=${URLEncoder.encode(REDIRECT_URI, "UTF-8")}",
                body = body,
                bearerToken = null,
            )
            withContext(Dispatchers.Main) {
                authBusy = false
                if (resp.code in 200..299) {
                    otpSentTo = clean
                    statusMessage = "Sent to $clean — enter the 6-digit code or tap the email link."
                } else {
                    errorMessage = parseAuthError(resp.body, "Could not send code (HTTP ${resp.code}).")
                }
            }
        }
    }

    fun verifyEmailOtp(email: String, code: String) {
        val cleanEmail = email.trim()
        val cleanCode = code.trim()
        if (cleanEmail.isEmpty() || cleanCode.length < 6) {
            errorMessage = "Enter the 6-digit code from your email."
            return
        }
        scope.launch {
            withContext(Dispatchers.Main) { authBusy = true; errorMessage = ""; statusMessage = "Verifying…" }
            val body = JSONObject()
                .put("email", cleanEmail)
                .put("token", cleanCode)
                .put("type", "email")
                .toString()
            val resp = httpRequest(
                method = "POST",
                urlStr = "$SUPABASE_URL/auth/v1/verify",
                body = body,
                bearerToken = null,
            )
            if (resp.code in 200..299) {
                val ok = saveSessionFromJson(resp.body)
                withContext(Dispatchers.Main) {
                    authBusy = false
                    if (ok) {
                        otpSentTo = ""
                        statusMessage = "Signed in as $signedInEmail!"
                    } else {
                        errorMessage = "Signed in, but session response was incomplete."
                    }
                }
                if (ok) flushAndSync(forcePull = true)
            } else {
                withContext(Dispatchers.Main) {
                    authBusy = false
                    errorMessage = parseAuthError(resp.body, "Invalid or expired code.")
                }
            }
        }
    }

    fun buildGoogleSignInIntent(): Intent {
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        prefs.edit().putString("pkce_verifier", verifier).apply()

        val uri = Uri.parse("$SUPABASE_URL/auth/v1/authorize").buildUpon()
            .appendQueryParameter("provider", "google")
            .appendQueryParameter("redirect_to", REDIRECT_URI)
            .appendQueryParameter("prompt", "select_account")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
        return Intent(Intent.ACTION_VIEW, uri)
    }

    fun handleAuthRedirect(uri: Uri?) {
        if (uri == null || uri.scheme != "sekai" || uri.host != "auth") return
        val err = uri.getQueryParameter("error_description")
        if (!err.isNullOrEmpty()) {
            errorMessage = err
            return
        }
        val code = uri.getQueryParameter("code")
        val tokenHash = uri.getQueryParameter("token_hash")
        val verifyType = uri.getQueryParameter("type") ?: "email"
        val fragment = uri.fragment.orEmpty()
        when {
            !code.isNullOrEmpty() -> {
                val verifier = prefs.getString("pkce_verifier", "") ?: ""
                scope.launch {
                    withContext(Dispatchers.Main) { authBusy = true; errorMessage = ""; statusMessage = "Finishing sign-in…" }
                    val resp = httpRequest(
                        method = "POST",
                        urlStr = "$SUPABASE_URL/auth/v1/token?grant_type=pkce",
                        body = JSONObject().put("auth_code", code).put("code_verifier", verifier).toString(),
                        bearerToken = null,
                    )
                    prefs.edit().remove("pkce_verifier").apply()
                    val ok = resp.code in 200..299 && saveSessionFromJson(resp.body)
                    withContext(Dispatchers.Main) {
                        authBusy = false
                        if (ok) {
                            otpSentTo = ""
                            statusMessage = "Signed in as $signedInEmail!"
                        } else {
                            errorMessage = parseAuthError(resp.body, "Could not complete sign-in.")
                        }
                    }
                    if (ok) flushAndSync(forcePull = true)
                }
            }
            !tokenHash.isNullOrEmpty() -> {
                scope.launch {
                    withContext(Dispatchers.Main) { authBusy = true; errorMessage = ""; statusMessage = "Verifying email link…" }
                    val resp = httpRequest(
                        method = "POST",
                        urlStr = "$SUPABASE_URL/auth/v1/verify",
                        body = JSONObject().put("token_hash", tokenHash).put("type", verifyType).toString(),
                        bearerToken = null,
                    )
                    val ok = resp.code in 200..299 && saveSessionFromJson(resp.body)
                    withContext(Dispatchers.Main) {
                        authBusy = false
                        if (ok) {
                            otpSentTo = ""
                            statusMessage = "Signed in as $signedInEmail!"
                        } else {
                            errorMessage = parseAuthError(resp.body, "Email link expired or invalid.")
                        }
                    }
                    if (ok) flushAndSync(forcePull = true)
                }
            }
            fragment.contains("access_token=") -> {
                val params = fragment.split("&").mapNotNull { kv ->
                    val idx = kv.indexOf('=')
                    if (idx <= 0) null else kv.substring(0, idx) to Uri.decode(kv.substring(idx + 1))
                }.toMap()
                val at = params["access_token"] ?: return
                val rt = params["refresh_token"].orEmpty()
                val expIn = params["expires_in"]?.toLongOrNull() ?: 3600L
                scope.launch {
                    val userResp = httpRequest("GET", "$SUPABASE_URL/auth/v1/user", bearerToken = at)
                    if (userResp.code in 200..299) {
                        val uObj = runCatching { JSONObject(userResp.body) }.getOrNull()
                        val uid = uObj?.optString("id").orEmpty()
                        val email = uObj?.optString("email").orEmpty()
                        saveSession(at, rt, System.currentTimeMillis() + expIn * 1000L, uid, email)
                        withContext(Dispatchers.Main) {
                            otpSentTo = ""
                            statusMessage = "Signed in as $email!"
                        }
                        flushAndSync(forcePull = true)
                    }
                }
            }
        }
    }

    fun signOut() {
        val tok = storedAccessToken.ifEmpty { null }
        scope.launch {
            if (!tok.isNullOrEmpty() && checkOnline()) {
                runCatching { httpRequest("POST", "$SUPABASE_URL/auth/v1/logout", body = "{}", bearerToken = tok) }
            }
            storedAccessToken = ""
            storedRefreshToken = ""
            storedExpiresAt = 0L
            storedUserId = ""
            storedEmail = ""
            prefs.edit()
                .remove("auth_access_token")
                .remove("auth_refresh_token")
                .remove("auth_expires_at")
                .remove("auth_user_id")
                .remove("auth_email")
                .commit()
            lastSeenPingAt = 0L
            withContext(Dispatchers.Main) {
                signedInEmail = ""
                signedInUserId = ""
                hasAccessToken = false
                otpSentTo = ""
                statusMessage = ""
                errorMessage = ""
            }
        }
    }

    private fun saveSessionFromJson(raw: String): Boolean {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        val at = o.optString("access_token")
        val rt = o.optString("refresh_token")
        val expIn = o.optLong("expires_in", 3600L)
        val user = o.optJSONObject("user")
        val uid = user?.optString("id").orEmpty()
        val email = user?.optString("email").orEmpty()
        if (at.isEmpty() || uid.isEmpty()) return false
        saveSession(at, rt, System.currentTimeMillis() + expIn * 1000L, uid, email)
        return true
    }

    private fun saveSession(accessToken: String, refreshToken: String, expiresAtMs: Long, uid: String, email: String) {
        storedAccessToken = accessToken
        storedRefreshToken = refreshToken
        storedExpiresAt = expiresAtMs
        storedUserId = uid
        storedEmail = email
        prefs.edit()
            .putString("auth_access_token", accessToken)
            .putString("auth_refresh_token", refreshToken)
            .putLong("auth_expires_at", expiresAtMs)
            .putString("auth_user_id", uid)
            .putString("auth_email", email)
            .commit()
        scope.launch(Dispatchers.Main) {
            signedInUserId = uid
            signedInEmail = email
            hasAccessToken = accessToken.isNotEmpty()
        }
    }

    private fun hasStoredRefreshToken(): Boolean = storedRefreshToken.isNotEmpty()
    private fun isTokenExpiringSoon(): Boolean = System.currentTimeMillis() >= (storedExpiresAt - 60_000L)
    private fun validAccessTokenOrNull(): String? =
        if (storedAccessToken.isNotEmpty() && !isTokenExpiringSoon()) storedAccessToken else null

    private fun refreshAccessToken(): Boolean {
        val rt = storedRefreshToken.ifEmpty { return false }
        val resp = httpRequest(
            method = "POST",
            urlStr = "$SUPABASE_URL/auth/v1/token?grant_type=refresh_token",
            body = JSONObject().put("refresh_token", rt).toString(),
            bearerToken = null,
        )
        return if (resp.code in 200..299) saveSessionFromJson(resp.body) else false
    }

    private fun parseAuthError(raw: String, fallback: String): String = runCatching {
        val o = JSONObject(raw)
        o.optString("msg").ifEmpty { o.optString("error_description").ifEmpty { o.optString("message").ifEmpty { fallback } } }
    }.getOrDefault(fallback)

    // ------------------------------------------------------------------ SharedPreferences JSON Helpers

    private fun readQueue(): JSONArray = runCatching {
        JSONArray(prefs.getString("event_queue", "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    private fun saveQueue(arr: JSONArray) {
        prefs.edit().putString("event_queue", arr.toString()).apply()
    }

    private fun readDirtyMap(): JSONObject = runCatching {
        JSONObject(prefs.getString("dirty_keys", "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun saveDirtyMap(obj: JSONObject) {
        prefs.edit().putString("dirty_keys", obj.toString()).apply()
    }

    private fun readLastPullTs(): JSONObject = runCatching {
        JSONObject(prefs.getString("last_pull_ts", "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun saveLastPullTs(obj: JSONObject) {
        prefs.edit().putString("last_pull_ts", obj.toString()).apply()
    }

    private fun readRawCache(): JSONObject = runCatching {
        JSONObject(prefs.getString("raw_remote_cache", "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun saveRawCache(obj: JSONObject) {
        prefs.edit().putString("raw_remote_cache", obj.toString()).apply()
    }

    // ------------------------------------------------------------------ HTTP Helper

    private data class HttpResp(val code: Int, val body: String)

    private fun httpRequest(
        method: String,
        urlStr: String,
        body: String? = null,
        bearerToken: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): HttpResp {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection)
        return try {
            conn.requestMethod = method
            conn.connectTimeout = 8_000
            conn.readTimeout = 12_000
            conn.setRequestProperty("apikey", PUBLISHABLE_KEY)
            conn.setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { s -> BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() } }.orEmpty()
            HttpResp(code, text)
        } finally {
            conn.disconnect()
        }
    }
}
