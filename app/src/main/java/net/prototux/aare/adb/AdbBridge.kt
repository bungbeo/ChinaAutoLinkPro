package net.prototux.aare.adb

import android.content.Context
import android.util.Log

/**
 * AARE's own link to the phone's adbd (Wireless debugging), so the privileged helper can run as the
 * shell user without the Shizuku app: pair once with the code from Developer options, connect, then
 * [spawn] the same app_process helper the root path uses. Nothing here takes a command line from
 * outside: callers pass the fixed command RootHandover builds for AARE's own classes.
 */
object AdbBridge {
    private const val TAG = "AareAdbBridge"
    private const val PREFS = "adb_bridge"
    private const val KEY_PAIRED = "paired"
    private const val DISCOVER_MS = 4_000L

    enum class State { NOT_PAIRED, PAIRED, CONNECTED }

    fun paired(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PAIRED, false)

    fun connected(context: Context): Boolean = runCatching { AdbKeys.get(context).isConnected }.getOrDefault(false)

    fun state(context: Context): State = when {
        connected(context) -> State.CONNECTED
        paired(context) -> State.PAIRED
        else -> State.NOT_PAIRED
    }

    /** Pairs with the "Pair device with pairing code" dialog's [host]:[port] and [code]. Blocks. */
    fun pair(context: Context, host: String, port: Int, code: String): Result<Unit> = runCatching {
        check(AdbKeys.get(context).pair(host, port, code.trim())) { "pairing was refused" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PAIRED, true).apply()
    }.onFailure { Log.w(TAG, "pair failed", it) }

    /** Connects to the connect port on the Wireless debugging screen; with no port, discovers it. Blocks. */
    fun connect(context: Context, host: String, port: Int?): Result<Unit> = runCatching {
        val keys = AdbKeys.get(context)
        val ok = if (port != null) keys.connect(host, port) else keys.autoConnect(context, DISCOVER_MS * 2)
        check(ok || keys.isConnected) { "could not connect" }
    }.onFailure { Log.w(TAG, "connect failed", it) }

    /** Already connected, or paired and found again by discovery within a few seconds. Blocks. */
    fun ensureConnected(context: Context): Boolean {
        if (connected(context)) return true
        if (!paired(context)) return false
        return runCatching { AdbKeys.get(context).autoConnect(context, DISCOVER_MS) }
            .onFailure { Log.w(TAG, "reconnect failed: ${it.message}") }
            .getOrDefault(false) || connected(context)
    }

    /** Runs [command] as the shell user; null if the bridge isn't connected. */
    fun spawn(context: Context, command: String): Process? = runCatching {
        val keys = AdbKeys.get(context)
        if (!keys.isConnected) return null
        AdbProcess(keys.openStream("shell:$command"))
    }.onFailure { Log.w(TAG, "spawn failed", it) }.getOrNull()
}
