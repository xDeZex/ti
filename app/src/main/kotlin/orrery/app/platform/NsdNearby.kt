package orrery.app.platform

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresApi
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.logging.Level
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.Closeable
import orrery.app.Nearby
import orrery.app.NearbyHost
import orrery.app.Sighting
import orrery.app.logger
import orrery.app.visible

private const val TYPE = "_orrery._tcp"

/** Followed by random characters: it says nothing, and two hosts do not collide. */
private const val NAME = "orrery-"
private const val NAME_BYTES = 4
private const val TAG = "t"

private const val ATTEMPTS = 3
private val RESOLVE_TIMEOUT = 10.seconds
private val BEFORE_RETRY = 1.seconds

/** The first extension of Android 13 with which a lookup can be ended. */
private const val ENDS_LOOKUPS = 7

/**
 * DNS-SD by [NsdManager] (docs/SYNC.md, "What Android asks for"). No network is named, so all are searched and announced
 * on, also the hotspot this device makes, which is no `Network` to Android.
 */
class NsdNearby(context: Context, private val secret: (bytes: Int) -> ByteString) : Nearby {
    private val nsd: NsdManager? = context.getSystemService(NsdManager::class.java)
    private val wifi: WifiManager? = context.getSystemService(WifiManager::class.java)
    private val lookups = Lookups(context)

    /** The names this device has announced, which it does not find. */
    private val own: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun announce(port: Int, tag: String): Closeable {
        val manager = nsd ?: return Closeable {}
        val lock = multicast()
        val name = NAME + secret(NAME_BYTES).hex()
        own += name
        val info = NsdServiceInfo().apply {
            serviceName = name
            serviceType = TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            // The system renames what collides.
            override fun onServiceRegistered(registered: NsdServiceInfo) {
                own += registered.serviceName
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) = failed("announcing", error)

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = failed("withdrawing", error)
        }
        attempt("announcing") {
            info.setAttribute(TAG, tag)
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
        return Closeable {
            attempt("withdrawing") { manager.unregisterService(listener) }
            release(lock)
        }
    }

    override fun find(): Flow<List<NearbyHost>> = sightings().visible()

    private fun sightings(): Flow<Sighting> = channelFlow {
        val manager = nsd ?: return@channelFlow
        val lock = multicast()
        val seen: (Sighting) -> Unit = { trySend(it) }
        val resolver = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Following(manager, seen)
        } else {
            InTurn(lookups, this, seen)
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                val name = info.serviceName
                if (!name.startsWith(NAME) || name in own) return
                seen(Sighting.Found(name, info.on()))
                resolver.add(info)
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                resolver.remove(info)
                seen(Sighting.Lost(info.serviceName, info.on()))
            }

            override fun onDiscoveryStarted(type: String) = Unit

            override fun onDiscoveryStopped(type: String) = Unit

            override fun onStartDiscoveryFailed(type: String, error: Int) = failed("searching", error)

            override fun onStopDiscoveryFailed(type: String, error: Int) = failed("ending the search", error)
        }
        try {
            attempt("searching") { manager.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            awaitClose()
        } finally {
            attempt("ending the search") { manager.stopServiceDiscovery(listener) }
            resolver.close()
            release(lock)
        }
    }.buffer(Channel.UNLIMITED) // Or an answer could be dropped.

    /** Held on every Android: newer ones take it themselves, but not for an app that only its service keeps running. */
    private fun multicast(): WifiManager.MulticastLock? {
        var lock: WifiManager.MulticastLock? = null
        attempt("the multicast lock") {
            lock = wifi?.createMulticastLock("orrery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        return lock
    }

    private fun release(lock: WifiManager.MulticastLock?) = attempt("releasing the multicast lock") { lock?.release() }
}

/** Asks where a found service is. */
private interface Resolver {
    fun add(info: NsdServiceInfo)

    fun remove(info: NsdServiceInfo)

    fun close()
}

/** From Android 14: each service is listened to, so a new address is heard of. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class Following(private val manager: NsdManager, private val seen: (Sighting) -> Unit) : Resolver {
    private val callbacks = mutableMapOf<Pair<String, String>, NsdManager.ServiceInfoCallback>()
    private var closed = false

    @Synchronized
    override fun add(info: NsdServiceInfo) {
        val name = info.serviceName
        val key = name to info.on()
        if (closed || key in callbacks) return
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceUpdated(updated: NsdServiceInfo) = seen(updated.resolved(name, updated.hostAddresses))

            override fun onServiceLost() = Unit

            override fun onServiceInfoCallbackRegistrationFailed(error: Int) = failed("resolving", error)

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        attempt("resolving") {
            manager.registerServiceInfoCallback(info, Executor(Runnable::run), callback)
            callbacks[key] = callback
        }
    }

    @Synchronized
    override fun remove(info: NsdServiceInfo) {
        callbacks.remove(info.serviceName to info.on())?.let(::unregister)
    }

    @Synchronized
    override fun close() {
        closed = true
        callbacks.values.forEach(::unregister)
        callbacks.clear()
    }

    private fun unregister(callback: NsdManager.ServiceInfoCallback) =
        attempt("ending a resolution") { manager.unregisterServiceInfoCallback(callback) }
}

/**
 * The client that lookups are asked through before Android 14. Android 12, and 13 before its seventh extension, cannot
 * end a lookup and take no second one from the same client, so one that is never answered ends the use of its client.
 * The system keeps one client for each context; what is left behind costs an idle thread until the process ends.
 */
internal class Lookups(private val context: Context) {
    var client: NsdManager? = context.getSystemService(NsdManager::class.java)
        private set

    fun abandon() = attempt("a new client for lookups") {
        client = context.createAttributionContext(null).getSystemService(NsdManager::class.java)
    }
}

/** Before Android 14 the system resolves one service at a time, and refuses a second one meanwhile. */
private class InTurn(private val lookups: Lookups, scope: CoroutineScope, private val seen: (Sighting) -> Unit) :
    Resolver {
    private val waiting = Channel<NsdServiceInfo>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (info in waiting) {
                var attempts = 1
                val client = lookups.client
                // One that cost its client is not asked for again.
                while (!resolve(info) && lookups.client === client && attempts++ < ATTEMPTS) delay(BEFORE_RETRY)
            }
        }
    }

    override fun add(info: NsdServiceInfo) {
        waiting.trySend(info)
    }

    override fun remove(info: NsdServiceInfo) = Unit

    override fun close() {
        waiting.close()
    }

    private suspend fun resolve(info: NsdServiceInfo): Boolean {
        val manager = lookups.client ?: return false
        var asked: NsdManager.ResolveListener? = null
        var answered = false
        try {
            val answer = withTimeoutOrNull(RESOLVE_TIMEOUT) {
                suspendCancellableCoroutine { continuation ->
                    val listener = object : NsdManager.ResolveListener {
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            answered = true
                            if (continuation.isActive) continuation.resume(resolved)
                        }

                        override fun onResolveFailed(failed: NsdServiceInfo, error: Int) {
                            answered = true
                            failed("resolving", error)
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                    asked = listener
                    var started = false
                    attempt("resolving") {
                        @Suppress("DEPRECATION") // What replaces it is new in Android 14.
                        manager.resolveService(info, listener)
                        started = true
                    }
                    if (!started) {
                        answered = true
                        continuation.resume(null)
                    }
                }
            }
            @Suppress("DEPRECATION") // The list of addresses is new in Android 14.
            answer?.let { seen(it.resolved(info.serviceName, listOfNotNull(it.host))) }
            return answer != null
        } finally {
            // Or the next one is refused.
            val listener = asked
            if (!answered && listener != null) {
                if (SdkExtensions.getExtensionVersion(Build.VERSION_CODES.TIRAMISU) >= ENDS_LOOKUPS) {
                    attempt("ending a resolution") { manager.stopServiceResolution(listener) }
                } else {
                    lookups.abandon()
                }
            }
        }
    }
}

/** The network a service was seen on, as far as Android says: a hotspot's own has none. */
private fun NsdServiceInfo.on(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) network?.toString().orEmpty() else ""

private fun NsdServiceInfo.resolved(name: String, addresses: List<InetAddress>) =
    Sighting.Resolved(name, addresses, port, attributes[TAG]?.decodeToString())

private fun failed(what: String, error: Int) = logger.warning("Nearby: $what failed with error $error")

private inline fun attempt(what: String, act: () -> Unit) {
    try {
        act()
    } catch (e: RuntimeException) { // Whatever the system's service refuses: discovery is only a convenience.
        logger.log(Level.WARNING, "Nearby: $what failed", e)
    }
}
