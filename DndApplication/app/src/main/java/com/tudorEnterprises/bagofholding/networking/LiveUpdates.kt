package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.microsoft.signalr.Action1
import com.microsoft.signalr.HubConnection
import com.microsoft.signalr.HubConnectionBuilder
import com.microsoft.signalr.OnClosedCallback
import com.tudorEnterprises.bagofholding.constants.baseUrl
import com.tudorEnterprises.bagofholding.objects.CampaignSubscriptions
import com.tudorEnterprises.bagofholding.objects.LiveChange
import com.tudorEnterprises.bagofholding.objects.LiveUpdatesLogic
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.objects.fakeServerForTests
import io.reactivex.rxjava3.core.Single
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Real-time updates (#138): one SignalR connection to the API's `/hubs/live`, shared by every screen, open only while
 * a screen is listening. The server sends "changed" with a campaign id when something in that campaign changes, and
 * the screen fetches again with the endpoint it already uses. The message carries no game data, so what each person may
 * see is still decided by those endpoints.
 *
 * Screens use [keepFresh]. If the connection can't be made (no network, an older API without the hub, an expired
 * sign-in), it keeps retrying in the background and screens simply poll every [com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS]
 * as they always have. While it's connected they poll only every [com.tudorEnterprises.bagofholding.constants.LIVE_SLOW_POLL_MS],
 * as a safety net for anything missed.
 *
 * The sign-in token is sent in the Authorization header (the Java client never puts it in the URL).
 */
object LiveUpdates {
    private const val TAG = "LiveUpdates"
    /** An event for every campaign: sent after (re)connecting, since changes may have been missed meanwhile. */
    private const val ALL_CAMPAIGNS = -1
    /** Keep the connection this long after the last screen stops listening, so moving between live screens doesn't reconnect. */
    private const val STOP_GRACE_MS = 5_000L
    private const val INVOKE_TIMEOUT_S = 10L
    private const val CHANGED = "changed"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    // Guarded by lock.
    private val subscriptions = CampaignSubscriptions()
    private var connection: HubConnection? = null
    private var connectJob: Job? = null
    private var stopJob: Job? = null
    private var appContext: Context? = null

    private val events = MutableSharedFlow<Int>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _connected = MutableStateFlow(false)

    /** Whether notifications are connected right now. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** Screenshot tests answer requests with a fake server and must not open a real connection. */
    private val enabled get() = fakeServerForTests == null

    /**
     * Calls [refresh] now, then again whenever the server says [campaignId] changed, when notifications (re)connect or
     * drop, and otherwise at the poll interval. Runs until the caller is cancelled, for example in a LaunchedEffect.
     */
    suspend fun keepFresh(context: Context, campaignId: Int, refresh: suspend () -> Unit) {
        coroutineScope {
            val wake = Channel<Unit>(Channel.CONFLATED)
            launch { changes(context, campaignId).collect { wake.trySend(Unit) } }
            // Losing the connection: go back to fast polling at once rather than after the slow interval.
            launch { connected.drop(1).filter { !it }.collect { wake.trySend(Unit) } }
            while (true) {
                refresh()
                withTimeoutOrNull(LiveUpdatesLogic.pollDelayMs(connected.value)) { wake.receive() }
            }
        }
    }

    /** Emits whenever the server says [campaignId] changed, and once after each (re)connect. Listening opens the connection. */
    fun changes(context: Context, campaignId: Int): Flow<Unit> {
        if (!enabled) return emptyFlow()
        return flow {
            // Joining and leaving wait on the network, so never on the caller's (often the main) thread.
            withContext(Dispatchers.IO) { subscribe(context.applicationContext, campaignId) }
            try {
                events.filter { it == campaignId || it == ALL_CAMPAIGNS }.collect { emit(Unit) }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { unsubscribe(campaignId) }
            }
        }
    }

    private suspend fun subscribe(context: Context, campaignId: Int) = lock.withLock {
        appContext = context
        stopJob?.cancel()
        stopJob = null
        val first = subscriptions.add(campaignId)
        val conn = connection
        if (conn != null) {
            if (first) join(conn, campaignId)
        } else if (connectJob?.isActive != true) {
            connectJob = scope.launch { connectLoop() }
        }
    }

    private suspend fun unsubscribe(campaignId: Int) = lock.withLock {
        val last = subscriptions.remove(campaignId)
        connection?.let { if (last) leave(it, campaignId) }
        if (subscriptions.isEmpty()) {
            stopJob?.cancel()
            stopJob = scope.launch {
                delay(STOP_GRACE_MS)
                stopIfUnused()
            }
        }
    }

    private suspend fun stopIfUnused() {
        val conn = lock.withLock {
            if (!subscriptions.isEmpty()) return
            connectJob?.cancel()
            connectJob = null
            val c = connection
            connection = null // before stopping, so onClosed knows it was on purpose
            _connected.value = false
            c
        } ?: return
        runCatching { conn.stop().blockingAwait() }
    }

    /** Connects, retrying with a back-off, until it succeeds or nobody is listening any more. */
    private suspend fun connectLoop() {
        var failures = 0
        while (true) {
            val context = lock.withLock { if (subscriptions.isEmpty()) null else appContext } ?: return
            val conn = build(context)
            val started = try {
                conn.start().blockingAwait()
                true
            } catch (ex: Exception) {
                Log.d(TAG, "Couldn't connect for live updates: $ex")
                false
            }
            if (started) {
                val kept = lock.withLock {
                    if (subscriptions.isEmpty()) {
                        false
                    } else {
                        connection = conn
                        subscriptions.campaigns().forEach { join(conn, it) }
                        _connected.value = true
                        true
                    }
                }
                if (!kept) {
                    runCatching { conn.stop().blockingAwait() }
                    return
                }
                events.tryEmit(ALL_CAMPAIGNS)
                return
            }
            delay(LiveUpdatesLogic.reconnectDelayMs(failures++))
        }
    }

    private fun build(context: Context): HubConnection {
        val conn = HubConnectionBuilder.create(LiveUpdatesLogic.hubUrl(baseUrl))
            .withAccessTokenProvider(Single.defer { Single.just(SecureStorage.getToken(context).orEmpty()) })
            .build()
        conn.on(CHANGED, Action1<LiveChange> { change -> events.tryEmit(change.campaignId) }, LiveChange::class.java)
        conn.onClosed(OnClosedCallback { error ->
            Log.d(TAG, "Live updates connection closed: $error")
            scope.launch {
                lock.withLock {
                    if (connection !== conn) return@withLock // stopped on purpose, or already replaced
                    connection = null
                    _connected.value = false
                    if (!subscriptions.isEmpty() && connectJob?.isActive != true) {
                        connectJob = scope.launch {
                            delay(LiveUpdatesLogic.reconnectDelayMs(0))
                            connectLoop()
                        }
                    }
                }
            }
        })
        return conn
    }

    private fun join(conn: HubConnection, campaignId: Int) {
        try {
            val allowed = conn.invoke(Boolean::class.javaObjectType, "JoinCampaign", campaignId)
                .timeout(INVOKE_TIMEOUT_S, TimeUnit.SECONDS).blockingGet()
            if (allowed != true) Log.d(TAG, "Not allowed live updates for campaign $campaignId")
        } catch (ex: Exception) {
            Log.d(TAG, "JoinCampaign $campaignId failed: $ex")
        }
    }

    private fun leave(conn: HubConnection, campaignId: Int) {
        try {
            conn.invoke("LeaveCampaign", campaignId).timeout(INVOKE_TIMEOUT_S, TimeUnit.SECONDS).blockingAwait()
        } catch (ex: Exception) {
            Log.d(TAG, "LeaveCampaign $campaignId failed: $ex")
        }
    }
}
